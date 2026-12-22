package org.bonchhub.community.feature.announcements.data

import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.testing.FakeCachedDocumentDao
import org.bonchhub.community.testing.wireFixture
import org.bonchhub.community.testing.wireJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

class AnnouncementsWireMappingTest {
    private val captured = wireJson.decodeFromString(
        ListSerializer(AnnouncementDto.serializer()),
        wireFixture("announcements_list.json"),
    )

    @Test
    fun `the server's order is kept and an announcement without a title is dropped`() {
        val announcements = AnnouncementsDocumentDto(unread = captured).toDomain().unread

        assertEquals(listOf(14, 11), announcements.map { it.id })

        val plain = announcements[0]
        assertEquals("Столовая в пятницу", plain.title)
        assertTrue("a null body is no body", plain.details.isEmpty)
        assertNull(plain.link)

        val release = announcements[1]
        assertEquals("Вышла версия 1.0.30", release.title)
        assertEquals("https://www.sut.ru/news", release.link)
        assertTrue(release.hasDetails)
        assertEquals(4, release.details.blocks.size)
    }

    @Test
    fun `a closed announcement is gone from the banner before the server knows`() {
        val document = AnnouncementsDocumentDto(unread = captured, dismissed = listOf(14))

        assertEquals(listOf(11), document.toDomain().unread.map { it.id })
    }

    @Test
    fun `only closes the server still sends are kept`() {
        assertEquals(listOf(11), pendingDismissals(listOf(14, 11, 3), captured.filter { it.id != 14 }))
        assertEquals(emptyList<Int>(), pendingDismissals(listOf(5), captured))
    }

    @Test
    fun `the cross closes every unread announcement, the unseen ones behind it too`() = runTest {
        val remote = FakeRemote(captured)
        val repository = repository(remote, this)

        repository.section.refresh(USER)
        repository.dismissAll(USER)
        advanceUntilIdle()

        assertEquals(listOf(listOf(14, 11, 9)), remote.marked)
        assertEquals(emptyList<Int>(), repository.section.observe(USER).first()?.unread?.map { it.id })
    }

    @Test
    fun `a close that failed to reach the server is asked again and stays closed meanwhile`() = runTest {
        val remote = FakeRemote(captured)
        val repository = repository(remote, this)

        repository.section.refresh(USER)
        remote.failMarking = true
        repository.dismissAll(USER)
        advanceUntilIdle()

        assertEquals(emptyList<Int>(), repository.section.observe(USER).first()?.unread?.map { it.id })

        remote.failMarking = false
        repository.section.refresh(USER)

        assertEquals(listOf(listOf(14, 11, 9), listOf(14, 11, 9)), remote.marked)
        assertEquals(emptyList<Int>(), repository.section.observe(USER).first()?.unread?.map { it.id })
    }

    @Test
    fun `one published after the close shows on its own`() = runTest {
        val remote = FakeRemote(captured)
        val repository = repository(remote, this)

        repository.section.refresh(USER)
        repository.dismissAll(USER)
        advanceUntilIdle()
        remote.publish(AnnouncementDto(id = 20, title = "Новое"))
        repository.section.refresh(USER)

        assertEquals(listOf(20), repository.section.observe(USER).first()?.unread?.map { it.id })
    }

    @Test
    fun `once the server stops sending it, the close is forgotten`() = runTest {
        val remote = FakeRemote(captured)
        val repository = repository(remote, this)

        repository.section.refresh(USER)
        repository.dismissAll(USER)
        advanceUntilIdle()
        repository.section.refresh(USER)

        assertEquals(listOf(listOf(14, 11, 9)), remote.marked)
        val stored = cache.read("announcements:$USER", AnnouncementsDocumentDto.serializer()) { it }
        assertEquals(emptyList<Int>(), stored?.dismissed)
    }

    @Test
    fun `the stamp is read as the Moscow wall clock the table writes`() {
        val canteen = AnnouncementsDocumentDto(unread = captured).toDomain().unread.first()

        assertEquals(Instant.parse("2026-10-30T09:15:00Z"), canteen.createdAt)
    }

    @Test
    fun `a closed announcement moves to the read history the feed draws`() = runTest {
        val remote = FakeRemote(captured)
        val repository = repository(remote, this)

        repository.section.refresh(USER)
        repository.dismissAll(USER)
        advanceUntilIdle()

        val snapshot = repository.section.observe(USER).first()!!
        assertEquals(emptyList<Int>(), snapshot.unread.map { it.id })
        assertEquals(listOf(14, 11), snapshot.read.map { it.id })
    }

    @Test
    fun `reading one from the feed leaves the others unread and the banner moves on`() = runTest {
        val remote = FakeRemote(captured)
        val repository = repository(remote, this)

        repository.section.refresh(USER)
        repository.markRead(USER, 14)
        advanceUntilIdle()

        val snapshot = repository.section.observe(USER).first()!!
        assertEquals(listOf(11), snapshot.unread.map { it.id })
        assertEquals(listOf(14), snapshot.read.map { it.id })
        assertEquals(listOf(listOf(14)), remote.marked)
    }

    @Test
    fun `the history survives a refresh, and one the server sends again is unread again`() = runTest {
        val remote = FakeRemote(captured)
        val repository = repository(remote, this)

        repository.section.refresh(USER)
        repository.markRead(USER, 14)
        advanceUntilIdle()
        repository.section.refresh(USER)
        assertEquals(listOf(14), repository.section.observe(USER).first()!!.read.map { it.id })

        remote.read -= 14
        repository.section.refresh(USER)

        val snapshot = repository.section.observe(USER).first()!!
        assertEquals(listOf(14, 11), snapshot.unread.map { it.id })
        assertEquals(emptyList<Int>(), snapshot.read.map { it.id })
    }

    @Test
    fun `a read the server has not heard of yet stays read through a refresh`() = runTest {
        val remote = FakeRemote(captured)
        val repository = repository(remote, this)

        repository.section.refresh(USER)
        remote.failMarking = true
        repository.markRead(USER, 14)
        advanceUntilIdle()
        repository.section.refresh(USER)

        val snapshot = repository.section.observe(USER).first()!!
        assertEquals(listOf(11), snapshot.unread.map { it.id })
        assertEquals(listOf(14), snapshot.read.map { it.id })
    }

    @Test
    fun `forgetting and clearing touch only the history`() = runTest {
        val remote = FakeRemote(captured)
        val repository = repository(remote, this)

        repository.section.refresh(USER)
        repository.markRead(USER, 14)
        repository.markRead(USER, 11)
        advanceUntilIdle()
        repository.forget(USER, 14)
        advanceUntilIdle()
        assertEquals(listOf(11), repository.section.observe(USER).first()!!.read.map { it.id })

        remote.publish(AnnouncementDto(id = 20, title = "Новое"))
        repository.section.refresh(USER)
        repository.clearReadHistory(USER)
        advanceUntilIdle()

        val snapshot = repository.section.observe(USER).first()!!
        assertEquals(emptyList<Int>(), snapshot.read.map { it.id })
        assertEquals("clearing the feed is not reading what was never seen", listOf(20), snapshot.unread.map { it.id })
    }

    @Test
    fun `the history keeps twenty, and nothing older than a month`() {
        val now = Instant.parse("2026-11-23T12:00:00Z")
        val old = AnnouncementDto(id = 1, title = "Старое", createdAt = "2026-10-01T10:00:00")
        val undated = AnnouncementDto(id = 2, title = "Без даты", createdAt = "когда-то")
        val recent = (3..30).map { AnnouncementDto(id = it, title = "№$it", createdAt = "2026-11-20T10:00:00") }

        val kept = rememberRead(listOf(old, undated), recent, now)

        assertEquals(20, kept.size)
        assertEquals(3, kept.first().id)
        assertTrue(kept.none { it.id == 1 })
        assertEquals(listOf(2), rememberRead(listOf(old, undated), emptyList(), now).map { it.id })
    }

    private lateinit var cache: DocumentCache

    private fun TestScope.repository(remote: FakeRemote, scope: CoroutineScope): AnnouncementsRepository {
        val clock = object : AppClock {
            override fun instant(): Instant = Instant.parse("2026-11-02T09:00:00Z")
        }
        cache = DocumentCache(FakeCachedDocumentDao(), clock, StandardTestDispatcher(testScheduler))
        return AnnouncementsRepository(remote, cache, scope, clock)
    }

    private class FakeRemote(initial: List<AnnouncementDto>) : AnnouncementsRemoteDataSource {
        val read = mutableSetOf<Int>()
        val marked = mutableListOf<List<Int>>()
        var failMarking = false
        private val all = initial.toMutableList()

        fun publish(announcement: AnnouncementDto) {
            all.add(0, announcement)
        }

        override suspend fun unread(): List<AnnouncementDto> = all.filter { it.id !in read }

        override suspend fun markRead(ids: List<Int>) {
            marked += ids
            if (failMarking) throw IOException("offline")
            read += ids
        }
    }

    private companion object {
        const val USER = "u1"
    }
}
