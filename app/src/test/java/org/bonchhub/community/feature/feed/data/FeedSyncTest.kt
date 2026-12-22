package org.bonchhub.community.feature.feed.data

import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.feature.feed.domain.FEED_EMPTY_PAGE_RUN_LIMIT
import org.bonchhub.community.feature.feed.domain.FeedRefresh
import org.bonchhub.community.feature.feed.domain.FeedReplySort
import org.bonchhub.community.feature.feed.domain.FeedScope
import org.bonchhub.community.feature.wall.domain.WallException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class FeedSyncTest {
    private val scope = FeedScope.FOR_YOU
    private val clock = FakeClock()

    private fun TestScope.rig(viewer: String? = VIEWER_A): FeedRig =
        FeedRig(backgroundScope, viewer, clock).also { runCurrent() }

    private fun FeedRig.ids(of: FeedScope = scope) = store.state.value.scope(of).postIds

    private fun FeedRig.pages() = remote.requests("page")

    @Test
    fun `the throttle is set only after a success`() = runTest {
        val rig = rig()
        rig.remote.onPage = { _, _, _ -> pageDto(listOf(1)) }

        rig.sync.refresh(scope, FeedRefresh.SOFT)
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        assertEquals(1, rig.pages().size)

        clock.advanceSeconds(9)
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        assertEquals(1, rig.pages().size)

        clock.advanceSeconds(1)
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        assertEquals(2, rig.pages().size)
    }

    @Test
    fun `«Повторить» right after a failure requests`() = runTest {
        val rig = rig()
        rig.remote.onPage = { _, _, _ -> throw IOException() }

        rig.sync.refresh(scope, FeedRefresh.SOFT)
        assertNotNull(rig.store.state.value.scope(scope).failure)

        rig.remote.onPage = { _, _, _ -> pageDto(listOf(1)) }
        rig.sync.refresh(scope, FeedRefresh.HARD)

        assertEquals(2, rig.pages().size)
        assertNull(rig.store.state.value.scope(scope).failure)
        assertEquals(listOf(1L), rig.ids())
    }

    @Test
    fun `a cancelled first page leaves no throttle and no marker`() = runTest {
        val rig = rig()
        rig.remote.onPage = { _, _, _ -> pageDto(listOf(1)) }
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        clock.advanceSeconds(11)

        val gate = CompletableDeferred<FeedPageDto>()
        rig.remote.onPage = { _, _, _ -> gate.await() }
        val leaving = launch { rig.sync.refresh(scope, FeedRefresh.SOFT) }
        runCurrent()
        leaving.cancelAndJoin()

        rig.remote.onPage = { _, _, _ -> pageDto(listOf(1, 2)) }
        rig.sync.refresh(scope, FeedRefresh.SOFT)

        assertEquals("the next entry asks again", 3, rig.pages().size)
        assertEquals(listOf(1L, 2L), rig.ids())
    }

    @Test
    fun `a cancelled first page is no failure`() = runTest {
        val rig = rig()
        val gate = CompletableDeferred<FeedPageDto>()
        rig.remote.onPage = { _, _, _ -> gate.await() }
        val leaving = launch { rig.sync.refresh(scope, FeedRefresh.SOFT) }
        runCurrent()

        leaving.cancelAndJoin()

        assertNull(rig.store.state.value.scope(scope).failure)
    }

    @Test
    fun `a throttled answer's refreshAfterSeconds extends the throttle`() = runTest {
        val rig = rig()
        rig.remote.onPage = { _, _, _ -> pageDto(listOf(1), throttled = true, refreshAfterSeconds = 60) }

        rig.sync.refresh(scope, FeedRefresh.HARD)
        assertEquals("throttled is a success: the data is applied", listOf(1L), rig.ids())

        clock.advanceSeconds(59)
        rig.sync.refresh(scope, FeedRefresh.HARD)
        assertEquals(1, rig.pages().size)

        clock.advanceSeconds(1)
        rig.sync.refresh(scope, FeedRefresh.HARD)
        assertEquals(2, rig.pages().size)
    }

    @Test
    fun `refreshAfterSeconds on an answer that is not throttled changes nothing`() = runTest {
        val rig = rig()
        rig.remote.onPage = { _, _, _ -> pageDto(listOf(1), refreshAfterSeconds = 60) }

        rig.sync.refresh(scope, FeedRefresh.SOFT)
        clock.advanceSeconds(10)
        rig.sync.refresh(scope, FeedRefresh.SOFT)

        assertEquals(2, rig.pages().size)
    }

    @Test
    fun `clearThrottle lets the next first page go at once, per scope and for all`() = runTest {
        val rig = rig()
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        rig.sync.refresh(FeedScope.FOLLOWING, FeedRefresh.SOFT)
        assertEquals(2, rig.pages().size)

        rig.sync.clearThrottle(scope)
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        rig.sync.refresh(FeedScope.FOLLOWING, FeedRefresh.SOFT)
        assertEquals(3, rig.pages().size)

        rig.sync.clearThrottle()
        rig.sync.refresh(FeedScope.FOLLOWING, FeedRefresh.SOFT)
        assertEquals(4, rig.pages().size)
    }

    @Test
    fun `following is never requested signed out`() = runTest {
        val rig = rig(viewer = null)

        rig.sync.refresh(FeedScope.FOLLOWING, FeedRefresh.SOFT)
        assertFalse(rig.sync.pull(FeedScope.FOLLOWING))

        assertTrue(rig.remote.log.isEmpty())
        assertTrue(rig.store.state.value.scope(FeedScope.FOLLOWING).signedOut)
    }

    @Test
    fun `the walls are read signed out, as every visible wall`() = runTest {
        val rig = rig(viewer = null)
        rig.remote.onWalls = { _, _ -> wallPageDto(listOf(100)) }

        rig.sync.refreshWalls()

        assertEquals(listOf("walls forYou null"), rig.remote.requests("walls"))
        assertEquals(listOf(100L), rig.store.state.value.walls.postIds)
    }

    @Test
    fun `for you is read signed out`() = runTest {
        val rig = rig(viewer = null)
        rig.remote.onPage = { _, _, _ -> pageDto(listOf(1)) }

        rig.sync.refresh(scope, FeedRefresh.SOFT)

        assertEquals(listOf(1L), rig.ids())
    }

    @Test
    fun `nothing is asked before the viewer is known`() = runTest {
        val rig = FeedRig(backgroundScope, VIEWER_A, clock)

        rig.sync.refresh(scope, FeedRefresh.SOFT)
        assertFalse(rig.sync.pull(scope))

        assertTrue(rig.remote.log.isEmpty())
        assertFalse(rig.store.state.value.scope(scope).signedOut)
    }

    @Test
    fun `one first page per scope at a time`() = runTest {
        val rig = rig()
        val gate = CompletableDeferred<FeedPageDto>()
        rig.remote.onPage = { _, _, _ -> gate.await() }
        launch { rig.sync.refresh(scope, FeedRefresh.SOFT) }
        runCurrent()

        rig.sync.refresh(scope, FeedRefresh.HARD)
        assertFalse(rig.sync.pull(scope))

        assertEquals(1, rig.pages().size)
        gate.complete(pageDto(listOf(1)))
    }

    @Test
    fun `rows the first page did not carry are asked about, and those gone leave`() = runTest {
        val rig = rig()
        rig.remote.onPage = { _, _, _ -> pageDto(listOf(1, 2, 3), session = "s") }
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        clock.advanceSeconds(10)

        rig.remote.onPage = { _, _, _ -> pageDto(listOf(1), session = "s") }
        rig.remote.onPosts = { FeedPostsDto(listOf(postDto(2))) }
        rig.sync.refresh(scope, FeedRefresh.SOFT)

        assertEquals(listOf("posts 2,3"), rig.remote.requests("posts"))
        assertEquals(listOf(1L, 2L), rig.ids())
        assertNotNull(rig.store.state.value.posts[3])
    }

    @Test
    fun `a failed counters read removes nothing and the page still counts as read`() = runTest {
        val rig = rig()
        rig.remote.onPage = { _, _, _ -> pageDto(listOf(1, 2), session = "s") }
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        clock.advanceSeconds(10)

        rig.remote.onPage = { _, _, _ -> pageDto(listOf(1), session = "s") }
        rig.remote.onPosts = { throw IOException() }
        rig.sync.refresh(scope, FeedRefresh.SOFT)

        assertEquals(listOf(1L, 2L), rig.ids())
        assertNull(rig.store.state.value.scope(scope).failure)
    }

    @Test
    fun `empty pages with hasMore loop to the next cursor`() = runTest {
        val rig = rig()
        rig.remote.onPage = { _, cursor, _ ->
            when (cursor) {
                null -> pageDto(listOf(1), session = "s", nextCursor = "s:1", hasMore = true)
                "s:1" -> pageDto(emptyList(), session = "s", nextCursor = "s:2", hasMore = true)
                "s:2" -> pageDto(listOf(1), session = "s", nextCursor = "s:3", hasMore = true)
                "s:3" -> pageDto(listOf(2), session = "s", nextCursor = "s:4", hasMore = true)
                else -> fail("asked past a page that added a row: $cursor").let { pageDto(emptyList()) }
            }
        }
        rig.sync.refresh(scope, FeedRefresh.SOFT)

        rig.sync.loadMore(scope)

        assertEquals(
            listOf("page forYou null soft", "page forYou s:1 soft", "page forYou s:2 soft", "page forYou s:3 soft"),
            rig.pages(),
        )
        assertEquals(listOf(1L, 2L), rig.ids())
        assertEquals(0, rig.store.state.value.scope(scope).emptyPagesInRow)
        assertFalse(rig.store.state.value.scope(scope).isLoadingMore)
    }

    @Test
    fun `a run of empty pages stops at the limit until the next first page`() = runTest {
        val rig = rig()
        var offset = 1
        rig.remote.onPage = { _, cursor, _ ->
            if (cursor == null) {
                pageDto(listOf(1), session = "s", nextCursor = "s:1", hasMore = true)
            } else {
                offset += 1
                pageDto(emptyList(), session = "s", nextCursor = "s:$offset", hasMore = true)
            }
        }
        rig.sync.refresh(scope, FeedRefresh.SOFT)

        rig.sync.loadMore(scope)

        assertEquals(1 + FEED_EMPTY_PAGE_RUN_LIMIT, rig.pages().size)
        assertEquals(FEED_EMPTY_PAGE_RUN_LIMIT, rig.store.state.value.scope(scope).emptyPagesInRow)

        rig.sync.loadMore(scope)
        assertEquals("nothing until the next first page", 1 + FEED_EMPTY_PAGE_RUN_LIMIT, rig.pages().size)

        clock.advanceSeconds(10)
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        assertEquals(0, rig.store.state.value.scope(scope).emptyPagesInRow)
        rig.sync.loadMore(scope)
        assertTrue(rig.pages().size > 2 + FEED_EMPTY_PAGE_RUN_LIMIT)
    }

    @Test
    fun `the feed's scopes never read the walls, even at their end`() = runTest {
        val rig = rig()
        rig.remote.onPage = { _, cursor, _ ->
            if (cursor == null) {
                pageDto(listOf(1), session = "s", nextCursor = "s:1", hasMore = true)
            } else {
                pageDto(emptyList(), session = "s")
            }
        }
        rig.remote.onWalls = { _, _ -> wallPageDto(listOf(100)) }
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        rig.sync.loadMore(scope)
        clock.advanceSeconds(10)
        rig.sync.pull(scope)

        assertTrue(rig.remote.requests("walls").isEmpty())
    }

    @Test
    fun `SessionExpired while paging triggers an immediate hard first page`() = runTest {
        val rig = rig()
        rig.remote.onPage = { _, cursor, _ ->
            if (cursor == null) {
                pageDto(listOf(1), session = "s", nextCursor = "s:1", hasMore = true)
            } else {
                throw ApiException(409, "feed_session_expired", "Сессия устарела.")
            }
        }
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        assertEquals(1, rig.pages().size)

        rig.sync.loadMore(scope)
        runCurrent()

        assertEquals(listOf("page forYou null soft", "page forYou s:1 soft", "page forYou null hard"), rig.pages())
        assertNull("not a failure", rig.store.state.value.scope(scope).failure)
    }

    @Test
    fun `any other paging failure is silent and frees the flag`() = runTest {
        val rig = rig()
        rig.remote.onPage = { _, cursor, _ ->
            if (cursor == null) pageDto(listOf(1), session = "s", nextCursor = "s:1", hasMore = true) else throw IOException()
        }
        rig.sync.refresh(scope, FeedRefresh.SOFT)

        rig.sync.loadMore(scope)

        val state = rig.store.state.value.scope(scope)
        assertNull(state.failure)
        assertFalse(state.isLoadingMore)
    }

    @Test
    fun `load more refuses while a first page of this viewer loads, and a second caller`() = runTest {
        val rig = rig()
        rig.remote.onPage = { _, cursor, _ ->
            if (cursor == null) pageDto(listOf(1), session = "s", nextCursor = "s:1", hasMore = true) else pageDto(listOf(2), session = "s")
        }
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        clock.advanceSeconds(10)

        val first = CompletableDeferred<FeedPageDto>()
        rig.remote.onPage = { _, _, _ -> first.await() }
        val refresh = launch { rig.sync.refresh(scope, FeedRefresh.SOFT) }
        runCurrent()
        rig.sync.loadMore(scope)
        assertEquals(2, rig.pages().size)
        first.complete(pageDto(listOf(1), session = "s"))
        refresh.join()

        val more = CompletableDeferred<FeedPageDto>()
        rig.remote.onPage = { _, _, _ -> more.await() }
        val paging = launch { rig.sync.loadMore(scope) }
        runCurrent()
        rig.sync.loadMore(scope)
        assertEquals(3, rig.pages().size)
        more.complete(pageDto(listOf(2), session = "s"))
        paging.join()
    }

    @Test
    fun `a pull computes before committing and commits once`() = runTest {
        val rig = rig()
        rig.remote.onPage = { _, _, _ -> pageDto(listOf(1, 2, 3), session = "s") }
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        clock.advanceSeconds(10)

        val seen = ArrayList<List<Long>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            rig.store.state.collect { seen += it.scope(scope).postIds }
        }
        val counters = CompletableDeferred<FeedPostsDto>()
        rig.remote.onPage = { _, _, _ -> pageDto(listOf(9, 1), session = "s", newCount = 1) }
        rig.remote.onPosts = { counters.await() }

        val pull = async { rig.sync.pull(scope) }
        runCurrent()
        assertEquals("nothing moves before the last answer", listOf(listOf(1L, 2L, 3L)), seen)
        assertEquals(listOf("page forYou null soft", "page forYou null hard"), rig.pages())

        counters.complete(FeedPostsDto(listOf(postDto(2))))

        assertTrue("the order changed", pull.await())
        runCurrent()
        assertEquals(listOf(listOf(1L, 2L, 3L), listOf(9L, 1L, 2L)), seen)
    }

    @Test
    fun `a pull that brought nothing new says so`() = runTest {
        val rig = rig()
        rig.remote.onPage = { _, _, _ -> pageDto(listOf(1, 2), session = "s") }
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        clock.advanceSeconds(10)

        assertFalse(rig.sync.pull(scope))
    }

    @Test
    fun `a pull of the walls reads the walls alone and says whether the order moved`() = runTest {
        val rig = rig()
        rig.remote.onWalls = { _, _ -> wallPageDto(listOf(100)) }
        rig.sync.refreshWalls()
        clock.advanceSeconds(10)
        rig.remote.log.clear()
        rig.remote.onWalls = { _, _ -> wallPageDto(listOf(101, 100)) }

        assertTrue(rig.sync.pullWalls())

        assertEquals(listOf("walls forYou null"), rig.remote.log)
        assertEquals(listOf(101L, 100L), rig.store.state.value.walls.postIds)
        clock.advanceSeconds(10)
        assertFalse(rig.sync.pullWalls())
    }

    @Test
    fun `the walls' first page is throttled, and a failure is the section's`() = runTest {
        val rig = rig()
        rig.remote.onWalls = { _, _ -> throw IOException() }
        rig.sync.refreshWalls()
        assertNotNull(rig.store.state.value.walls.failure)

        rig.remote.onWalls = { _, _ -> wallPageDto(listOf(100)) }
        rig.sync.refreshWalls()
        assertNull("a failure sets no throttle", rig.store.state.value.walls.failure)
        rig.sync.refreshWalls()
        assertEquals(2, rig.remote.requests("walls").size)
    }

    @Test
    fun `a failed pull is a failure of the scope and frees the marker`() = runTest {
        val rig = rig()
        rig.remote.onPage = { _, _, _ -> throw IOException() }

        assertFalse(rig.sync.pull(scope))
        assertNotNull(rig.store.state.value.scope(scope).failure)

        rig.remote.onPage = { _, _, _ -> pageDto(listOf(1)) }
        assertTrue(rig.sync.pull(scope))
    }

    @Test
    fun `a reset during an in-flight first page lets the new viewer's request out, and the old finally leaves its marker`() = runTest {
        val rig = rig()
        val ofA = CompletableDeferred<FeedPageDto>()
        val ofB = CompletableDeferred<FeedPageDto>()
        rig.remote.onPage = { _, _, _ -> ofA.await() }
        val a = launch { rig.sync.refresh(scope, FeedRefresh.SOFT) }
        runCurrent()

        rig.tokens.signIn(VIEWER_B)
        runCurrent()
        rig.remote.onPage = { _, _, _ -> ofB.await() }
        val b = launch { rig.sync.refresh(scope, FeedRefresh.SOFT) }
        runCurrent()
        assertEquals("A's marker counts as absent", 2, rig.pages().size)

        ofA.complete(pageDto(listOf(1)))
        a.join()
        assertTrue("A's page is dropped", rig.ids().isEmpty())

        rig.sync.refresh(scope, FeedRefresh.SOFT)
        assertEquals("A's finally left B's marker in place", 2, rig.pages().size)

        ofB.complete(pageDto(listOf(2)))
        b.join()
        assertEquals(listOf(2L), rig.ids())
    }

    @Test
    fun `a throttle of the old viewer does not stand in the new one's way`() = runTest {
        val rig = rig()
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        assertEquals(1, rig.pages().size)

        rig.tokens.signIn(VIEWER_B)
        runCurrent()
        rig.sync.refresh(scope, FeedRefresh.SOFT)

        assertEquals(2, rig.pages().size)
    }

    @Test
    fun `a stale first page sets no throttle for the new viewer`() = runTest {
        val rig = rig()
        val ofA = CompletableDeferred<FeedPageDto>()
        rig.remote.onPage = { _, _, _ -> ofA.await() }
        val a = launch { rig.sync.refresh(scope, FeedRefresh.SOFT) }
        runCurrent()

        rig.tokens.signIn(VIEWER_B)
        runCurrent()
        ofA.complete(pageDto(listOf(1)))
        a.join()

        rig.remote.onPage = { _, _, _ -> pageDto(listOf(2)) }
        rig.sync.refresh(scope, FeedRefresh.SOFT)

        assertEquals(2, rig.pages().size)
        assertEquals(listOf(2L), rig.ids())
    }

    @Test
    fun `a stale pull sets no throttle for the new viewer`() = runTest {
        val rig = rig()
        val ofA = CompletableDeferred<FeedPageDto>()
        rig.remote.onPage = { _, _, _ -> ofA.await() }
        val pull = async { rig.sync.pull(scope) }
        runCurrent()

        rig.tokens.signIn(VIEWER_B)
        runCurrent()
        ofA.complete(pageDto(listOf(1)))
        assertFalse(pull.await())
        assertTrue(rig.ids().isEmpty())

        rig.remote.onPage = { _, _, _ -> pageDto(listOf(2)) }
        rig.sync.refresh(scope, FeedRefresh.SOFT)

        assertEquals(2, rig.pages().size)
        assertEquals(listOf(2L), rig.ids())
    }

    @Test
    fun `a failure of the old viewer's first page is not the new one's`() = runTest {
        val rig = rig()
        val ofA = CompletableDeferred<FeedPageDto>()
        rig.remote.onPage = { _, _, _ -> ofA.await() }
        val a = launch { rig.sync.refresh(scope, FeedRefresh.SOFT) }
        runCurrent()

        rig.tokens.signIn(VIEWER_B)
        runCurrent()
        ofA.completeExceptionally(IOException())
        a.join()

        assertNull(rig.store.state.value.scope(scope).failure)
    }

    @Test
    fun `a load-more of the old viewer neither applies nor frees the new one's flag`() = runTest {
        val rig = rig()
        rig.remote.onPage = { _, cursor, _ -> if (cursor == null) pageDto(listOf(1), session = "s", nextCursor = "s:1", hasMore = true) else pageDto(emptyList()) }
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        val ofA = CompletableDeferred<FeedPageDto>()
        rig.remote.onPage = { _, _, _ -> ofA.await() }
        val a = launch { rig.sync.loadMore(scope) }
        runCurrent()

        rig.tokens.signIn(VIEWER_B)
        runCurrent()
        rig.store.setLoadingMore(scope, true, rig.store.generation)
        ofA.complete(pageDto(listOf(8), session = "s"))
        a.join()

        val state = rig.store.state.value
        assertNull(state.posts[8])
        assertTrue(state.scope(scope).isLoadingMore)
    }

    @Test
    fun `a load-more answered after a pull is dropped by epoch and cursor`() = runTest {
        val rig = rig()
        rig.remote.onPage = { _, _, _ -> pageDto(listOf(1, 2), session = "s", nextCursor = "s:2", hasMore = true) }
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        clock.advanceSeconds(10)

        val more = CompletableDeferred<FeedPageDto>()
        rig.remote.onPage = { _, cursor, _ ->
            if (cursor == "s:2") more.await() else pageDto(listOf(7, 8), session = "t", nextCursor = "t:2", hasMore = true)
        }
        val paging = launch { rig.sync.loadMore(scope) }
        runCurrent()
        assertTrue(rig.store.state.value.scope(scope).isLoadingMore)

        assertTrue(rig.sync.pull(scope))
        assertEquals(listOf(7L, 8L), rig.ids())

        more.complete(pageDto(listOf(3, 4), session = "s", nextCursor = "s:4", hasMore = true))
        paging.join()

        val state = rig.store.state.value.scope(scope)
        assertEquals(listOf(7L, 8L), state.postIds)
        assertEquals("t:2", state.order.nextCursor)
        assertFalse(state.isLoadingMore)
    }

    @Test
    fun `a soft refresh that shifted the cursor drops the page of the old offset`() = runTest {
        val rig = rig()
        rig.remote.onPage = { _, _, _ -> pageDto(listOf(1, 2), session = "s", nextCursor = "s:2", hasMore = true) }
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        clock.advanceSeconds(10)

        val more = CompletableDeferred<FeedPageDto>()
        rig.remote.onPage = { _, cursor, _ ->
            if (cursor == "s:2") more.await() else pageDto(listOf(9, 1), session = "s", nextCursor = "s:2", hasMore = true, newCount = 1)
        }
        val paging = launch { rig.sync.loadMore(scope) }
        runCurrent()
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        assertEquals("s:3", rig.store.state.value.scope(scope).order.nextCursor)

        more.complete(pageDto(listOf(3), session = "s", nextCursor = "s:3", hasMore = true))
        paging.join()

        assertEquals(listOf(9L, 1L, 2L), rig.ids())
        assertEquals("s:3", rig.store.state.value.scope(scope).order.nextCursor)
    }

    @Test
    fun `a walls page answered after a re-read of the walls is dropped by epoch and cursor`() = runTest {
        val rig = rig()
        rig.remote.onWalls = { _, _ -> wallPageDto(listOf(100, 99), nextBeforeId = 99, hasMore = true) }
        rig.sync.refreshWalls()
        assertEquals(listOf(100L, 99L), rig.store.state.value.walls.postIds)
        clock.advanceSeconds(10)

        val more = CompletableDeferred<FeedWallPageDto>()
        rig.remote.onWalls = { _, beforeId ->
            if (beforeId == 99L) more.await() else wallPageDto(listOf(100, 99), nextBeforeId = 99, hasMore = true)
        }
        val paging = launch { rig.sync.loadMoreWalls() }
        runCurrent()
        val epoch = rig.store.state.value.walls.epoch

        rig.sync.pullWalls()
        assertEquals(epoch + 1, rig.store.state.value.walls.epoch)

        more.complete(wallPageDto(listOf(98), nextBeforeId = 98, hasMore = true))
        paging.join()

        val walls = rig.store.state.value.walls
        assertEquals(listOf(100L, 99L), walls.postIds)
        assertEquals(99L, walls.order.nextCursor)
        assertFalse(walls.isLoadingMore)
    }

    @Test
    fun `walls are paged by their cursor and a failure is silent`() = runTest {
        val rig = rig()
        rig.remote.onWalls = { _, beforeId ->
            if (beforeId == null) wallPageDto(listOf(100), nextBeforeId = 100, hasMore = true) else wallPageDto(listOf(99))
        }
        rig.sync.refreshWalls()

        rig.sync.loadMoreWalls()
        assertEquals(listOf(100L, 99L), rig.store.state.value.walls.postIds)
        assertNull(rig.store.state.value.walls.order.nextCursor)

        rig.remote.onWalls = { _, _ -> throw IOException() }
        rig.sync.loadMoreWalls()
        assertNull(rig.store.state.value.walls.failure)
    }

    @Test
    fun `a walls page answered after a sign-out is dropped`() = runTest {
        val rig = rig(viewer = VIEWER_A)
        val gate = CompletableDeferred<FeedWallPageDto>()
        rig.remote.onWalls = { _, _ -> gate.await() }
        val refresh = launch { rig.sync.refreshWalls() }
        runCurrent()

        rig.tokens.signIn(null)
        runCurrent()
        gate.complete(wallPageDto(listOf(100)))
        refresh.join()

        assertTrue(rig.store.state.value.walls.postIds.isEmpty())
    }

    @Test
    fun `a post read keeps the seen flag, keeps the count while a thread is loaded, and clears gone`() = runTest {
        val rig = rig()
        rig.remote.onPost = { FeedPostEnvelopeDto(postDto(it, replyCount = 9)) }
        rig.store.markGone(1)

        val post = rig.sync.loadPost(1)
        assertEquals(9, post.replyCount)
        assertFalse(1L in rig.store.state.value.gone)

        rig.store.setReplyCount(1, 4)
        assertEquals(4, rig.sync.loadPost(1, keepsReplyCount = true).replyCount)
    }

    @Test
    fun `a gone post's read throws NotFound and marks nothing itself`() = runTest {
        val rig = rig()
        rig.remote.onPost = { throw ApiException(404, "post_not_found", "Нет такой.") }

        try {
            rig.sync.loadPost(1)
            fail("expected NotFound")
        } catch (_: WallException.NotFound) {
        }
    }

    @Test
    fun `replies answered NotFound mark the post gone`() = runTest {
        val rig = rig()
        rig.remote.onReplies = { _, _, _ -> throw ApiException(404, "post_not_found", "Нет такой.") }
        rig.remote.onPage = { _, _, _ -> pageDto(listOf(1)) }
        rig.sync.refresh(scope, FeedRefresh.SOFT)

        try {
            rig.sync.loadReplies(1, FeedReplySort.TOP, keepPaged = false)
            fail("expected NotFound")
        } catch (_: WallException.NotFound) {
        }

        assertTrue(1L in rig.store.state.value.gone)
        assertTrue(rig.ids().isEmpty())
    }

    @Test
    fun `a slow top page after a newer recent one is dropped`() = runTest {
        val rig = rig()
        rig.sync.loadPost(1)
        val top = CompletableDeferred<FeedRepliesPageDto>()
        rig.remote.onReplies = { _, sort, _ ->
            if (sort == "top") top.await() else FeedRepliesPageDto(threads = listOf(replyDto(20)))
        }
        val slow = launch { rig.sync.loadReplies(1, FeedReplySort.TOP, keepPaged = false) }
        runCurrent()

        rig.sync.loadReplies(1, FeedReplySort.RECENT, keepPaged = false)
        top.complete(FeedRepliesPageDto(threads = listOf(replyDto(10))))
        slow.join()

        val thread = rig.store.state.value.threads.getValue(1)
        assertEquals(FeedReplySort.RECENT, thread.sort)
        assertEquals(listOf(20L), thread.roots.map { it.id })
    }

    @Test
    fun `more replies follow the offset, one request at a time, and a failure is silent`() = runTest {
        val rig = rig()
        rig.sync.loadPost(1)
        rig.remote.onReplies = { _, _, offset ->
            if (offset == 0) {
                FeedRepliesPageDto(threads = listOf(replyDto(10)), replyCount = 2, nextOffset = 30, hasMore = true)
            } else {
                throw IOException()
            }
        }
        rig.sync.loadReplies(1, FeedReplySort.TOP, keepPaged = false)

        rig.sync.loadMoreReplies(1)
        assertFalse(rig.store.state.value.threads.getValue(1).isLoadingMore)

        val gate = CompletableDeferred<FeedRepliesPageDto>()
        rig.remote.onReplies = { _, _, _ -> gate.await() }
        val paging = launch { rig.sync.loadMoreReplies(1) }
        runCurrent()
        rig.sync.loadMoreReplies(1)
        assertEquals(listOf("replies 1 top 0", "replies 1 top 30", "replies 1 top 30"), rig.remote.requests("replies"))

        gate.complete(FeedRepliesPageDto(threads = listOf(replyDto(11)), replyCount = 2))
        paging.join()

        val thread = rig.store.state.value.threads.getValue(1)
        assertEquals(listOf(10L, 11L), thread.roots.map { it.id })
        assertNull(thread.nextOffset)
        assertFalse(thread.isLoadingMore)
    }

    @Test
    fun `a more-replies page begun before a re-read is dropped`() = runTest {
        val rig = rig()
        rig.sync.loadPost(1)
        rig.remote.onReplies = { _, _, _ -> FeedRepliesPageDto(threads = listOf(replyDto(10)), nextOffset = 30, hasMore = true) }
        rig.sync.loadReplies(1, FeedReplySort.TOP, keepPaged = false)

        val gate = CompletableDeferred<FeedRepliesPageDto>()
        rig.remote.onReplies = { _, _, offset ->
            if (offset == 30) gate.await() else FeedRepliesPageDto(threads = listOf(replyDto(10)), nextOffset = 30, hasMore = true)
        }
        val paging = launch { rig.sync.loadMoreReplies(1) }
        runCurrent()
        rig.sync.loadReplies(1, FeedReplySort.TOP, keepPaged = true)

        gate.complete(FeedRepliesPageDto(threads = listOf(replyDto(11))))
        paging.join()

        assertEquals(listOf(10L), rig.store.state.value.threads.getValue(1).roots.map { it.id })
    }
}
