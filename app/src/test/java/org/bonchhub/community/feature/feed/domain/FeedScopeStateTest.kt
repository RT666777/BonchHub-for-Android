package org.bonchhub.community.feature.feed.domain

import org.bonchhub.community.feature.wall.domain.WallCapabilities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedScopeStateTest {
    private val failure = IllegalStateException("boom")

    private fun loaded(ids: List<Long>, session: String? = "s", cursor: String? = "s:${ids.size}", hasMore: Boolean = true) =
        FeedScopeState(
            order = KeysetOrder(ids, cursor, hasMore),
            orderEpoch = 3,
            session = session,
            didLoad = true,
            failure = failure,
            signedOut = true,
            emptyPagesInRow = 4,
        )

    @Test
    fun `a first page into nothing is the list`() {
        val state = FeedScopeState().applyingFirstPage(
            feedPage(listOf(3, 2, 1), session = "s", nextCursor = "s:3", hasMore = true, seenBoundary = 2),
            FeedRefresh.SOFT,
        )
        assertEquals(listOf(3L, 2, 1), state.postIds)
        assertEquals("s:3", state.order.cursor)
        assertTrue(state.order.hasMore)
        assertEquals("s", state.session)
        assertEquals(2L, state.seenBoundaryPostId)
        assertTrue(state.didLoad)
        assertEquals(1L, state.orderEpoch)
    }

    @Test
    fun `a hard refresh into a new session replaces, the tail and the cursor go`() {
        val state = loaded(listOf(3, 2, 1)).applyingFirstPage(
            feedPage(listOf(9, 8), session = "t", nextCursor = "t:2", hasMore = true), FeedRefresh.HARD,
        )
        assertEquals(listOf(9L, 8), state.postIds)
        assertEquals("t:2", state.order.cursor)
        assertEquals("t", state.session)
    }

    @Test
    fun `a hard refresh the server throttled answers in the same session and merges, cursor shifted by none`() {
        val state = loaded(listOf(3, 2, 1), cursor = "s:20").applyingFirstPage(
            feedPage(listOf(3, 2), session = "s", nextCursor = "s:2", hasMore = true, newCount = 0), FeedRefresh.HARD,
        )
        assertEquals(listOf(3L, 2, 1), state.postIds)
        assertEquals("s:20", state.order.cursor)
    }

    @Test
    fun `a soft refresh in the same session merges and moves the cursor down by the new posts`() {
        val state = loaded(listOf(3, 2, 1), cursor = "s:20").applyingFirstPage(
            feedPage(listOf(5, 4, 3), session = "s", nextCursor = "s:3", hasMore = true, newCount = 2), FeedRefresh.SOFT,
        )
        assertEquals(listOf(5L, 4, 3, 2, 1), state.postIds)
        assertEquals("s:22", state.order.cursor)
        assertTrue(state.order.hasMore)
    }

    @Test
    fun `a soft refresh after the server rebuilt the snapshot replaces`() {
        val state = loaded(listOf(3, 2, 1)).applyingFirstPage(
            feedPage(listOf(9, 8), session = "t", nextCursor = "t:2", hasMore = true), FeedRefresh.SOFT,
        )
        assertEquals(listOf(9L, 8), state.postIds)
        assertEquals("t", state.session)
    }

    @Test
    fun `a chronological refresh that joins keeps the tail and the cursor`() {
        val before = loaded(listOf(10, 9, 8, 7, 6), session = null, cursor = "c:6")
        val state = before.applyingFirstPage(
            feedPage(listOf(12, 11, 10, 9), nextCursor = "c:9", hasMore = true), FeedRefresh.SOFT,
        )
        assertEquals(listOf(12L, 11, 10, 9, 8, 7, 6), state.postIds)
        assertEquals("c:6", state.order.cursor)
    }

    @Test
    fun `a pull deep in a chronological scope keeps what joins`() {
        val before = loaded(listOf(10, 9, 8, 7, 6), session = null, cursor = "c:6")
        val state = before.applyingFirstPage(
            feedPage(listOf(11, 10, 9), nextCursor = "c:9", hasMore = true), FeedRefresh.HARD,
        )
        assertEquals(listOf(11L, 10, 9, 8, 7, 6), state.postIds)
    }

    @Test
    fun `more new posts than a page open a gap in a chronological scope`() {
        val before = loaded(listOf(5, 4, 3), session = null, cursor = "c:3")
        val state = before.applyingFirstPage(
            feedPage(listOf(30, 29, 28), nextCursor = "c:28", hasMore = true), FeedRefresh.SOFT,
        )
        assertEquals(listOf(30L, 29, 28, 5, 4, 3), state.postIds)
        assertEquals(3, state.order.gap?.index)
    }

    @Test
    fun `before the first answer a pre-inserted post does not survive the first page`() {
        val state = FeedScopeState(order = KeysetOrder(listOf(99L))).applyingFirstPage(
            feedPage(listOf(3, 2), session = "s", nextCursor = "s:2", hasMore = true), FeedRefresh.SOFT,
        )
        assertEquals(listOf(3L, 2), state.postIds)
    }

    @Test
    fun `every branch records the boundary, marks loaded and clears the failure`() {
        val pages = listOf(
            FeedScopeState() to feedPage(listOf(1), session = "s", seenBoundary = 1),
            loaded(listOf(1)) to feedPage(listOf(1), session = "s", seenBoundary = 1),
            loaded(listOf(1)) to feedPage(listOf(2), session = "t", seenBoundary = 1),
            loaded(listOf(1), session = null) to feedPage(listOf(1), seenBoundary = 1),
        )
        for ((state, page) in pages) {
            val next = state.applyingFirstPage(page, FeedRefresh.SOFT)
            assertEquals(1L, next.seenBoundaryPostId)
            assertTrue(next.didLoad)
            assertNull(next.failure)
            assertFalse(next.signedOut)
            assertEquals(0, next.emptyPagesInRow)
            assertEquals(state.orderEpoch + 1, next.orderEpoch)
            assertEquals(page.session, next.session)
        }
    }

    @Test
    fun `a snapshot cursor moves down by the new posts`() {
        assertEquals("s:22", shiftedCursor("s:20", 2))
        assertEquals("s:20", shiftedCursor("s:20", 0))
        assertEquals("s:20", shiftedCursor("s:20", -1))
    }

    @Test
    fun `a cursor that is not session and number is left alone`() {
        assertEquals("abc:x", shiftedCursor("abc:x", 3))
        assertEquals("nocolon", shiftedCursor("nocolon", 3))
        assertEquals("a:b:c", shiftedCursor("a:b:c", 3))
        assertEquals("c:126", shiftedCursor("c:123", 3))
    }

    @Test
    fun `counter ids keep the new order, are those on screen and not on the page`() {
        val ids = counterIdsAfterFirstPage(
            newOrder = listOf(9, 8, 7, 6, 5),
            shown = setOf(5L, 7L, 8L, 100L),
            pageIds = setOf(8L),
        )
        assertEquals(listOf(7L, 5), ids)
    }

    @Test
    fun `counter ids are at most fifty`() {
        val order = (1L..80L).toList()
        assertEquals((1L..50L).toList(), counterIdsAfterFirstPage(order, order.toSet(), emptySet()))
    }

    @Test
    fun `nothing is counted after a replace, as nothing was shown`() {
        assertTrue(counterIdsAfterFirstPage(listOf(1, 2), emptySet(), setOf(1L, 2L)).isEmpty())
    }

    @Test
    fun `rows after the fiftieth are never counted missing`() {
        val requested = (1L..60L).toList()
        val returned = (1L..50L).filter { it != 7L }.map { feedPost(it) }
        assertEquals(setOf(7L), missingAfterCounters(requested, returned))
    }

    @Test
    fun `extras the server returned are ignored`() {
        assertEquals(emptySet<Long>(), missingAfterCounters(listOf(1, 2), listOf(feedPost(1), feedPost(2), feedPost(3))))
    }

    @Test
    fun `a page asked before the order changed is not accepted`() {
        val state = loaded(listOf(3, 2, 1), cursor = "s:3")
        assertTrue(state.acceptsMorePage(epoch = 3, cursor = "s:3"))
        val pulled = state.applyingFirstPage(feedPage(listOf(4, 3), session = "s", nextCursor = "s:2", hasMore = true, newCount = 1), FeedRefresh.SOFT)
        assertFalse(pulled.acceptsMorePage(epoch = 3, cursor = "s:3"))
    }

    @Test
    fun `a gap opened during a load-more makes the old page unacceptable`() {
        val state = loaded(listOf(5, 4, 3), session = null, cursor = "c:3")
        val gapped = state.applyingFirstPage(feedPage(listOf(30, 29, 28), nextCursor = "c:28", hasMore = true), FeedRefresh.SOFT)
        assertFalse(gapped.acceptsMorePage(epoch = 3, cursor = "c:3"))
        assertTrue(gapped.acceptsMorePage(epoch = gapped.orderEpoch, cursor = "c:28"))
    }

    @Test
    fun `a soft refresh that shifted the cursor refuses the page of the old offset`() {
        val state = loaded(listOf(3, 2, 1), cursor = "s:20")
        val shifted = state.applyingFirstPage(feedPage(listOf(5, 4, 3), session = "s", nextCursor = "s:3", hasMore = true, newCount = 2), FeedRefresh.SOFT)
        assertEquals("s:22", shifted.order.nextCursor)
        assertFalse(shifted.acceptsMorePage(epoch = shifted.orderEpoch, cursor = "s:20"))
        assertTrue(shifted.acceptsMorePage(epoch = shifted.orderEpoch, cursor = "s:22"))
    }

    @Test
    fun `the same rule holds for the walls`() {
        val state = FeedWallsState(order = KeysetOrder(listOf(9L, 8), cursor = 8L, hasMore = true), epoch = 2)
        assertTrue(state.acceptsMorePage(2, 8L))
        assertFalse(state.acceptsMorePage(1, 8L))
        assertFalse(state.acceptsMorePage(2, 7L))
    }

    @Test
    fun `a snapshot page is appended without what is held and the cursor replaced`() {
        val (state, added) = loaded(listOf(3, 2, 1), cursor = "s:3").withMorePage(
            feedPage(listOf(1, 0), session = "s", nextCursor = "s:5", hasMore = false),
        )
        assertEquals(1, added)
        assertEquals(listOf(3L, 2, 1, 0), state.postIds)
        assertEquals("s:5", state.order.cursor)
        assertFalse(state.order.hasMore)
        assertEquals(0, state.emptyPagesInRow)
        assertEquals("s", state.session)
    }

    @Test
    fun `an empty page with more behind it counts toward the run`() {
        val (state, added) = loaded(listOf(3, 2, 1), cursor = "s:3").withMorePage(
            feedPage(listOf(2, 1), session = "s", nextCursor = "s:5", hasMore = true),
        )
        assertEquals(0, added)
        assertEquals(5, state.emptyPagesInRow)
        assertEquals("s:5", state.order.cursor)
    }

    @Test
    fun `a chronological page fills the gap`() {
        val gapped = loaded(listOf(5, 4, 3), session = null, cursor = "c:3")
            .applyingFirstPage(feedPage(listOf(30, 29, 28), nextCursor = "c:28", hasMore = true), FeedRefresh.SOFT)
        val (state, added) = gapped.withMorePage(feedPage(listOf(27, 26), nextCursor = "c:26", hasMore = true))
        assertEquals(2, added)
        assertEquals(listOf(30L, 29, 28, 27, 26, 5, 4, 3), state.postIds)
    }

    @Test
    fun `more is asked for only once loaded, idle, under the empty run limit and near the end`() {
        val ids = (20L downTo 1L).toList()
        val state = loaded(ids, cursor = "s:20").copy(failure = null, emptyPagesInRow = 0)
        assertTrue(state.needsMore(15))
        assertFalse(state.needsMore(14))
        assertFalse(state.copy(isLoadingMore = true).needsMore(19))
        assertFalse(state.copy(didLoad = false).needsMore(19))
        assertFalse(state.copy(emptyPagesInRow = FEED_EMPTY_PAGE_RUN_LIMIT).needsMore(19))
        assertTrue(state.copy(emptyPagesInRow = FEED_EMPTY_PAGE_RUN_LIMIT - 1).needsMore(19))
    }

    @Test
    fun `the walls' first page joins what was paged in and clears the failure`() {
        val page = { ids: List<Long>, hasMore: Boolean ->
            FeedWallPage(ids.map { wallPost(it) to FeedWallExtras(wallPost(it).author, WallCapabilities.Unknown) }, ids.lastOrNull(), hasMore)
        }
        val first = FeedWallsState(failure = IllegalStateException()).withFirstPage(page(listOf(9, 8), true))
        assertEquals(listOf(9L, 8), first.postIds)
        assertTrue(first.didLoad)
        assertNull(first.failure)
        assertEquals(1L, first.epoch)
        val (paged, _) = first.withMorePage(page(listOf(7, 6), false))
        val pulled = paged.withFirstPage(page(listOf(10, 9), true))
        assertEquals(listOf(10L, 9, 8, 7, 6), pulled.postIds)
        assertNull(pulled.order.nextCursor)
    }

    @Test
    fun `a published post goes in at the top of a loaded scope, once`() {
        val state = loaded(listOf(3, 2, 1))
        val published = state.withPublished(9)
        assertEquals(listOf(9L, 3, 2, 1), published.postIds)
        assertEquals(published, published.withPublished(9))
        assertEquals(listOf(9L, 3, 2, 1), state.withPublished(9).postIds)
    }

    @Test
    fun `a published post already on the page is not duplicated`() {
        val state = loaded(listOf(9, 3, 2, 1))
        assertEquals(listOf(9L, 3, 2, 1), state.withPublished(9).postIds)
    }

    @Test
    fun `a scope not read yet is untouched by a publish`() {
        val unread = FeedScopeState()
        assertEquals(unread, unread.withPublished(9))
    }

    @Test
    fun `removal takes ids out of the posts`() {
        val state = loaded(listOf(3, 2, 1))
        assertEquals(listOf(3L, 1), state.removingIds(setOf(2L)).postIds)
    }
}
