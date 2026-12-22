package org.bonchhub.community.feature.awards.data

import org.bonchhub.community.core.database.cache.CachedDocumentDao
import org.bonchhub.community.core.database.cache.CachedDocumentEntity
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.awards.domain.AwardCardPlacement
import org.bonchhub.community.feature.awards.domain.AwardsError
import org.bonchhub.community.feature.awards.domain.cardStickers
import org.bonchhub.community.testing.wirePayload
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.Instant

class AwardsRepositoryTest {
    private val owner = "u1"
    private val fixture = wirePayload(AwardsProfileDto.serializer(), "awards_owner_profile.json")

    @Test
    fun `pinning shows at once and then takes the server's copy`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val remote = FakeRemote(fixture) { gate.await() }
        val repository = repository(remote, StandardTestDispatcher(testScheduler))
        repository.refreshOwn(owner, force = true)

        val write = async { repository.setPinned(owner, 102, pinned = true) }
        runCurrent()
        val optimistic = repository.observeOwn(owner).first()!!.awards.first { it.id == 102 }
        assertTrue(optimistic.isPinned)

        gate.complete(Unit)
        write.await()
        val confirmed = repository.observeOwn(owner).first()!!.awards.first { it.id == 102 }
        assertEquals(Instant.ofEpochSecond(SERVER_PIN_TIME), confirmed.pinnedAt)
    }

    @Test
    fun `a refused write puts the previous document back and says why`() = runTest {
        val remote = FakeRemote(fixture) { throw ApiException(statusCode = 404, code = "award_not_owned") }
        val repository = repository(remote, StandardTestDispatcher(testScheduler))
        repository.refreshOwn(owner, force = true)

        try {
            repository.setHidden(owner, 101, hidden = true)
            fail("expected a refusal")
        } catch (error: AwardsError) {
            assertEquals(AwardsError.NotFound, error)
        }
        val legend = repository.observeOwn(owner).first()!!.awards.first { it.id == 101 }
        assertFalse(legend.isHidden)
        assertTrue(legend.isPinned)
    }

    @Test
    fun `pinning past the limit is refused before anything moves`() = runTest {
        val full = fixture.copy(pinLimit = 2)
        val remote = FakeRemote(full) { fail("the server should not be asked") }
        val repository = repository(remote, StandardTestDispatcher(testScheduler))
        repository.refreshOwn(owner, force = true)

        try {
            repository.setPinned(owner, 105, pinned = true)
            fail("expected the limit")
        } catch (error: AwardsError) {
            assertEquals(AwardsError.PinLimitReached(2), error)
        }
        assertFalse(repository.observeOwn(owner).first()!!.awards.first { it.id == 105 }.isPinned)
    }

    @Test
    fun `hiding a pinned copy unpins it`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val remote = FakeRemote(fixture) { gate.await() }
        val repository = repository(remote, StandardTestDispatcher(testScheduler))
        repository.refreshOwn(owner, force = true)

        val write = async { repository.setHidden(owner, 101, hidden = true) }
        runCurrent()
        val legend = repository.observeOwn(owner).first()!!.awards.first { it.id == 101 }
        assertTrue(legend.isHidden)
        assertNull(legend.pinnedAt)
        gate.complete(Unit)
        write.await()
    }

    @Test
    fun `a layout is on the card at once, bottom to top, and then the server's copy of it`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val remote = FakeRemote(fixture) { gate.await() }
        val repository = repository(remote, StandardTestDispatcher(testScheduler))
        repository.refreshOwn(owner, force = true)

        val write = async { repository.setCardStickers(owner, listOf(102 to place(0.3), 101 to place(0.7).copy(z = 9))) }
        runCurrent()
        val optimistic = repository.observeOwn(owner).first()!!.awards.cardStickers()
        assertEquals(listOf(102, 101), optimistic.map { it.id })
        assertEquals(listOf(0, 1), optimistic.map { it.cardSticker!!.z })

        gate.complete(Unit)
        write.await()
        assertEquals(listOf(102 to 0.3, 101 to 0.7), remote.layout)
        val confirmed = repository.observeOwn(owner).first()!!.awards.cardStickers()
        assertEquals(listOf(0.3, 0.7), confirmed.map { it.cardSticker!!.x })
    }

    @Test
    fun `a refused layout puts the card back as it was`() = runTest {
        val before = fixture.copy(awards = fixture.awards.map { if (it.id == 101) it.copy(cardSticker = place(0.5).toDto()) else it })
        val remote = FakeRemote(before) { throw ApiException(409, "card_sticker_hidden", "Скрытую награду нельзя наклеить на карточку") }
        val repository = repository(remote, StandardTestDispatcher(testScheduler))
        repository.refreshOwn(owner, force = true)

        try {
            repository.setCardStickers(owner, listOf(102 to place(0.2)))
            fail("expected a refusal")
        } catch (error: AwardsError) {
            assertEquals(AwardsError.Refused("Скрытую награду нельзя наклеить на карточку"), error)
        }
        assertEquals(listOf(101), repository.observeOwn(owner).first()!!.awards.cardStickers().map { it.id })
    }

    @Test
    fun `a layout past the limit is refused before the card changes`() = runTest {
        val remote = FakeRemote(fixture.copy(cardStickerLimit = 1)) { fail("the server should not be asked") }
        val repository = repository(remote, StandardTestDispatcher(testScheduler))
        repository.refreshOwn(owner, force = true)

        try {
            repository.setCardStickers(owner, listOf(101 to place(0.3), 102 to place(0.6)))
            fail("expected the limit")
        } catch (error: AwardsError) {
            assertEquals(AwardsError.CardStickerLimitReached(1), error)
        }
        assertTrue(repository.observeOwn(owner).first()!!.awards.cardStickers().isEmpty())
    }

    @Test
    fun `hiding a copy takes it off the card`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val onCard = fixture.copy(awards = fixture.awards.map { if (it.id == 102) it.copy(cardSticker = place(0.5).toDto()) else it })
        val remote = FakeRemote(onCard) { gate.await() }
        val repository = repository(remote, StandardTestDispatcher(testScheduler))
        repository.refreshOwn(owner, force = true)

        val write = async { repository.setHidden(owner, 102, hidden = true) }
        runCurrent()
        assertNull(repository.observeOwn(owner).first()!!.awards.first { it.id == 102 }.cardSticker)
        gate.complete(Unit)
        write.await()
    }

    @Test
    fun `a closed profile shows no awards, even ones remembered from before`() = runTest {
        val remote = FakeRemote(fixture) {}
        val repository = repository(remote, StandardTestDispatcher(testScheduler))
        repository.refreshVisitor("u2")
        assertEquals(5, repository.observeVisitor("u2").first()!!.awards.size)

        remote.visitorAnswer = null
        repository.refreshVisitor("u2")
        assertTrue(repository.observeVisitor("u2").first()!!.awards.isEmpty())
    }

    @Test
    fun `an unknown refusal is shown in the server's words, a server fault is not`() = runTest {
        val remote = FakeRemote(fixture) { throw ApiException(409, "new_rule", "Сначала подтвердите почту") }
        val repository = repository(remote, StandardTestDispatcher(testScheduler))
        repository.refreshOwn(owner, force = true)
        try {
            repository.setPinned(owner, 102, true)
        } catch (error: AwardsError) {
            assertEquals(AwardsError.Refused("Сначала подтвердите почту"), error)
        }

        remote.onWrite = { throw ApiException(502, null, "Bad gateway") }
        try {
            repository.setPinned(owner, 102, true)
        } catch (error: AwardsError) {
            assertEquals(AwardsError.Unavailable, error)
        }
    }

    private fun repository(remote: AwardsRemoteDataSource, dispatcher: kotlinx.coroutines.CoroutineDispatcher): AwardsRepository {
        val clock = object : AppClock {
            override fun instant(): Instant = Instant.ofEpochSecond(1_800_000_000)
        }
        return AwardsRepository(
            remote = remote,
            cache = DocumentCache(FakeDao(), clock, dispatcher),
            stickers = AwardStickerPrefetcher { },
            clock = clock,
        )
    }

    private fun place(x: Double) = AwardCardPlacement(x = x, y = 0.5, size = 0.24, rotation = 0.0)

    private class FakeRemote(
        private val document: AwardsProfileDto,
        var onWrite: suspend () -> Unit,
    ) : AwardsRemoteDataSource {
        var visitorAnswer: AwardsProfileDto? = document

        var layout: List<Pair<Int, Double>>? = null

        override suspend fun fetchOwn() = document
        override suspend fun fetchUser(userId: String) = visitorAnswer

        override suspend fun setPinned(userAwardId: Int, pinned: Boolean): AwardOwnerChangeDto {
            onWrite()
            val copy = document.awards.first { it.id == userAwardId }
            return AwardOwnerChangeDto(document.pinLimit, copy.copy(pinnedAt = if (pinned) SERVER_PIN_TIME.toDouble() else null))
        }

        override suspend fun setHidden(userAwardId: Int, hidden: Boolean): AwardOwnerChangeDto {
            onWrite()
            val copy = document.awards.first { it.id == userAwardId }
            return AwardOwnerChangeDto(document.pinLimit, copy.copy(isHidden = hidden, pinnedAt = if (hidden) null else copy.pinnedAt))
        }

        override suspend fun setCardStickers(request: AwardCardStickersRequest): AwardsProfileDto {
            onWrite()
            layout = request.stickers.map { it.userAwardId to it.x }
            val places = request.stickers.withIndex().associate { (z, item) ->
                item.userAwardId to AwardCardPlacementDto(item.x, item.y, item.size, item.rotation, z)
            }
            return document.copy(awards = document.awards.map { it.copy(cardSticker = places[it.id]) })
        }
    }

    private class FakeDao : CachedDocumentDao {
        private val rows = MutableStateFlow<Map<String, CachedDocumentEntity>>(emptyMap())
        override fun observe(key: String): Flow<CachedDocumentEntity?> = rows.map { it[key] }
        override suspend fun get(key: String) = rows.value[key]
        override suspend fun fetchedAt(key: String) = rows.value[key]?.fetchedAt
        override suspend fun upsert(document: CachedDocumentEntity) {
            rows.value = rows.value + (document.key to document)
        }
        override suspend fun delete(key: String) {
            rows.value = rows.value - key
        }
        override suspend fun deleteByPrefix(prefix: String) {
            rows.value = rows.value.filterKeys { !it.startsWith(prefix) }
        }
    }

    private companion object {
        const val SERVER_PIN_TIME = 1_800_000_123L
    }
}
