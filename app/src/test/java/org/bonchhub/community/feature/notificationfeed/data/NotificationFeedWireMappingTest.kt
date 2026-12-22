package org.bonchhub.community.feature.notificationfeed.data

import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.testing.FakeCachedDocumentDao
import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

class NotificationFeedWireMappingTest {
    private val page = wirePayload(FeedPageDto.serializer(), "notification_feed_page.json")

    @Test
    fun `a row whose date does not read is dropped rather than stamped now`() {
        val events = FeedDocumentDto(page.items, page.unreadCount, page.hasMore).toDomain().events

        assertEquals(listOf(128305L, 128289L, 127990L, 127500L), events.map { it.id })
    }

    @Test
    fun `the server's offset is believed — 13 42 in Moscow is 10 42 UTC`() {
        val first = page.items.first().toDomain()!!

        assertEquals(Instant.parse("2026-11-23T10:42:07Z"), first.createdAt)
        assertTrue(first.isUnread)
    }

    @Test
    fun `a naive stamp from an older server is a Moscow wall clock`() {
        val naive = page.items.first().copy(createdAt = "2026-11-23 13:42:07").toDomain()!!

        assertEquals(Instant.parse("2026-11-23T10:42:07Z"), naive.createdAt)
    }

    @Test
    fun `fields are trimmed, repeats kept and a read stamp makes a row read`() {
        val grades = page.items[1].toDomain()!!
        assertEquals("Появились новые оценки", grades.title)
        assertEquals(3, grades.occurrences)

        val comment = page.items[2].toDomain()!!
        assertFalse(comment.isUnread)
        assertEquals("", comment.body)
    }

    @Test
    fun `an unknown kind is still a row`() {
        val unknown = page.items[3].toDomain()

        assertEquals("something_newer_than_this_build", unknown?.kind)
    }

    @Test
    fun `both fields of a write are on the wire, defaults off or not`() {
        val body = wireJson.encodeToString(FeedActionRequest.serializer(), FeedActionRequest(listOf(7L), all = false))

        assertEquals("""{"ids":[7],"all":false}""", body)
    }

    @Test
    fun `a pull that reaches known rows keeps what was paged in below them`() {
        val cached = FeedDocumentDto(listOf(item(10), item(9), item(8), item(7), item(6)), unreadCount = 5, hasMore = false)
        val first = FeedPageDto(listOf(item(11), item(10), item(9)), hasMore = true, unreadCount = 6)

        val merged = mergeFirstPage(cached, first)

        assertEquals(listOf(11L, 10L, 9L, 8L, 7L, 6L), merged.items.map { it.id })
        assertEquals(6, merged.unreadCount)
        assertFalse("the cached tail was the whole history", merged.hasMore)
    }

    @Test
    fun `a pull that does not reach known rows starts paging over`() {
        val cached = FeedDocumentDto(listOf(item(5), item(4)), unreadCount = 2, hasMore = false)
        val first = FeedPageDto(listOf(item(40), item(39)), hasMore = true, unreadCount = 9)

        val merged = mergeFirstPage(cached, first)

        assertEquals(listOf(40L, 39L), merged.items.map { it.id })
        assertTrue(merged.hasMore)
    }

    @Test
    fun `a first page that is the whole feed replaces the cache — rows cleared elsewhere go`() {
        val cached = FeedDocumentDto(listOf(item(3), item(2), item(1)), unreadCount = 3, hasMore = false)

        val merged = mergeFirstPage(cached, FeedPageDto(listOf(item(3)), hasMore = false, unreadCount = 1))

        assertEquals(listOf(3L), merged.items.map { it.id })
    }

    @Test
    fun `a next page that arrives shifted adds no row twice`() {
        val cached = FeedDocumentDto(listOf(item(10), item(9)), unreadCount = 4, hasMore = true)

        val appended = appendPage(cached, FeedPageDto(listOf(item(9), item(8)), hasMore = false, unreadCount = 3), keepCount = false)

        assertEquals(listOf(10L, 9L, 8L), appended.items.map { it.id })
        assertEquals(3, appended.unreadCount)
        assertFalse(appended.hasMore)
    }

    @Test
    fun `reading a row lowers the count by one, and reading it again by nothing`() {
        val document = FeedDocumentDto(listOf(item(2), item(1)), unreadCount = 12, hasMore = true)

        val once = FeedOp.Read(setOf(1)).applyTo(document, NOW)
        val twice = FeedOp.Read(setOf(1)).applyTo(once, NOW)

        assertEquals(11, once.unreadCount)
        assertEquals(once, twice)
    }

    @Test
    fun `read all reaches only as far as what was on screen when it was asked`() {
        val document = FeedDocumentDto(listOf(item(12), item(11), item(10)), unreadCount = 3, hasMore = false)

        val read = FeedOp.ReadAll(throughId = 11).applyTo(document, NOW)

        assertEquals(listOf(true, false, false), read.items.map { it.readAt == null })
        assertEquals(1, read.unreadCount)
    }

    @Test
    fun `read all with nothing newer empties the count, unloaded pages included`() {
        val document = FeedDocumentDto(listOf(item(2), item(1)), unreadCount = 40, hasMore = true)

        assertEquals(0, FeedOp.ReadAll(throughId = 2).applyTo(document, NOW).unreadCount)
    }

    @Test
    fun `swiping an unread row away takes it off the count, a read one does not`() {
        val document = FeedDocumentDto(listOf(item(2), item(1, read = true)), unreadCount = 5, hasMore = false)

        assertEquals(4, FeedOp.Dismiss(setOf(2)).applyTo(document, NOW).unreadCount)
        assertEquals(5, FeedOp.Dismiss(setOf(1)).applyTo(document, NOW).unreadCount)
    }

    @Test
    fun `clearing empties the feed and ends the paging`() {
        val document = FeedDocumentDto(listOf(item(2), item(1)), unreadCount = 30, hasMore = true)

        val cleared = FeedOp.Clear(throughId = 2).applyTo(document, NOW)

        assertEquals(emptyList<Long>(), cleared.items.map { it.id })
        assertEquals(0, cleared.unreadCount)
        assertFalse(cleared.hasMore)
    }

    @Test
    fun `a read row does not light up again under a refresh that left before the read`() = runTest {
        val remote = FakeRemote(listOf(item(2), item(1)))
        val repository = repository(remote)
        repository.refresh(USER)

        val gate = CompletableDeferred<Unit>()
        remote.pageGate = gate
        launch { repository.refresh(USER) }
        advanceUntilIdle()
        remote.answerFromSnapshot()
        repository.markRead(USER, 1)
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()

        val snapshot = repository.observe(USER).first()!!
        assertFalse(snapshot.events.first { it.id == 1L }.isUnread)
        assertEquals(1, snapshot.unreadCount)
    }

    @Test
    fun `a read the server refused is undone by the next refresh`() = runTest {
        val remote = FakeRemote(listOf(item(2), item(1)))
        val repository = repository(remote)
        repository.refresh(USER)

        remote.failWrites = true
        repository.markRead(USER, 1)
        advanceUntilIdle()
        assertFalse(repository.observe(USER).first()!!.events.first { it.id == 1L }.isUnread)

        remote.failWrites = false
        repository.refresh(USER)

        assertTrue(repository.observe(USER).first()!!.events.first { it.id == 1L }.isUnread)
        assertEquals(2, repository.observe(USER).first()!!.unreadCount)
    }

    @Test
    fun `the server's count is taken once nothing else is on its way`() = runTest {
        val remote = FakeRemote(listOf(item(3), item(2), item(1)))
        remote.extraReadElsewhere = 1
        val repository = repository(remote)
        repository.refresh(USER)
        assertEquals(3, repository.observe(USER).first()!!.unreadCount)

        repository.markRead(USER, 3)
        advanceUntilIdle()

        assertEquals(1, repository.observe(USER).first()!!.unreadCount)
        assertEquals(listOf(listOf(3L)), remote.readRequests)
    }

    @Test
    fun `a page and the bell asking at once send one request`() = runTest {
        val remote = FakeRemote(listOf(item(1)))
        val repository = repository(remote)
        val gate = CompletableDeferred<Unit>()
        remote.pageGate = gate

        launch { repository.refresh(USER) }
        launch { repository.refresh(USER) }
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, remote.pageRequests)
    }

    @Test
    fun `a fresh feed is not asked again, a push makes it stale`() = runTest {
        val remote = FakeRemote(listOf(item(1)))
        val repository = repository(remote)

        repository.refreshIfStale(USER)
        repository.refreshIfStale(USER)
        assertEquals(1, remote.pageRequests)

        repository.invalidate()
        advanceUntilIdle()
        repository.refreshIfStale(USER)
        assertEquals(2, remote.pageRequests)
    }

    @Test
    fun `the next page is asked from the oldest row held`() = runTest {
        val remote = FakeRemote((1L..40L).reversed().map { item(it) })
        val repository = repository(remote)
        repository.refresh(USER)

        assertTrue(repository.loadMore(USER))

        assertEquals(listOf(null, 11L), remote.cursors)
        assertEquals(40, repository.observe(USER).first()!!.events.size)
        assertFalse(repository.loadMore(USER))
    }

    @Test
    fun `reading a row that is already read sends nothing`() = runTest {
        val remote = FakeRemote(listOf(item(1, read = true)))
        val repository = repository(remote)
        repository.refresh(USER)

        repository.markRead(USER, 1)
        advanceUntilIdle()

        assertEquals(emptyList<List<Long>>(), remote.readRequests)
    }

    @Test
    fun `nothing cached reads as not loaded yet, never as an empty feed`() = runTest {
        val repository = repository(FakeRemote(emptyList()))

        assertNull(repository.observe(USER).first())
        assertFalse(repository.hasCached(USER))
    }

    private fun TestScope.repository(remote: FakeRemote): NotificationFeedRepository {
        val cache = DocumentCache(FakeCachedDocumentDao(), clock, StandardTestDispatcher(testScheduler))
        return NotificationFeedRepository(remote, cache, clock, this)
    }

    private val clock = object : AppClock {
        override fun instant(): Instant = NOW
    }

    private class FakeRemote(initial: List<FeedItemDto>) : NotificationFeedRemoteDataSource {
        val rows = initial.toMutableList()
        var pageGate: CompletableDeferred<Unit>? = null
        var failWrites = false
        var extraReadElsewhere = 0
        var pageRequests = 0
        val cursors = mutableListOf<Long?>()
        val readRequests = mutableListOf<List<Long>>()
        private var snapshot: List<FeedItemDto>? = null

        fun answerFromSnapshot() {
            snapshot = rows.toList()
        }

        override suspend fun page(limit: Int, beforeId: Long?): FeedPageDto {
            pageRequests++
            cursors += beforeId
            pageGate?.let {
                it.await()
                pageGate = null
            }
            val source = snapshot?.also { snapshot = null } ?: rows
            val page = source.filter { beforeId == null || it.id < beforeId }
            return FeedPageDto(page.take(limit), hasMore = page.size > limit, unreadCount = unread(source))
        }

        override suspend fun markRead(ids: List<Long>, all: Boolean): Int {
            readRequests += ids
            if (failWrites) throw IOException("offline")
            rows.replaceAll { if (all || it.id in ids) it.copy(readAt = "2026-11-23T10:00:00Z") else it }
            return unread(rows) - extraReadElsewhere
        }

        override suspend fun dismiss(ids: List<Long>, all: Boolean): Int {
            if (failWrites) throw IOException("offline")
            rows.removeAll { all || it.id in ids }
            return unread(rows)
        }

        private fun unread(source: List<FeedItemDto>) = source.count { it.readAt == null }
    }

    private companion object {
        const val USER = "u1"
        val NOW: Instant = Instant.parse("2026-11-23T11:00:00Z")

        fun item(id: Long, read: Boolean = false) = FeedItemDto(
            id = id,
            kind = "award",
            title = "Событие $id",
            createdAt = "2026-11-23T09:00:00Z",
            readAt = if (read) "2026-11-23T09:30:00Z" else null,
        )
    }
}
