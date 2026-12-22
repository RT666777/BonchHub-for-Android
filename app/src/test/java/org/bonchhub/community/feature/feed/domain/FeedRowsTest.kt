package org.bonchhub.community.feature.feed.domain

import org.bonchhub.community.feature.wall.domain.WallPost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedRowsTest {
    private fun state(
        ids: List<Long>,
        hasMore: Boolean = false,
        boundary: Long? = null,
        gap: KeysetGap<String>? = null,
        isLoadingMore: Boolean = false,
    ) = FeedScopeState(
        order = KeysetOrder(ids, cursor = "c", hasMore = hasMore, gap = gap),
        seenBoundaryPostId = boundary,
        didLoad = true,
        isLoadingMore = isLoadingMore,
    )

    private fun walls(
        ids: List<Long>,
        cursor: Long? = null,
        gap: KeysetGap<Long>? = null,
        isLoadingMore: Boolean = false,
    ) = FeedWallsState(
        order = KeysetOrder(ids, cursor = cursor, hasMore = cursor != null, gap = gap),
        didLoad = true,
        isLoadingMore = isLoadingMore,
    )

    private fun posts(vararg ids: Long) = ids.associateWith { feedPost(it) }

    private fun keys(rows: List<FeedRow>) = rows.map { it.key }

    @Test
    fun `the seen boundary sits before its post`() {
        val rows = feedRows(state(listOf(3, 2, 1), boundary = 2), posts(3, 2, 1))
        assertEquals(listOf("feed-post-3", "feed-seen-boundary", "feed-post-2", "feed-post-1"), keys(rows))
    }

    @Test
    fun `a boundary id that is not in the list draws no separator`() {
        val rows = feedRows(state(listOf(3, 2), boundary = 99), posts(3, 2))
        assertEquals(listOf("feed-post-3", "feed-post-2"), keys(rows))
    }

    @Test
    fun `an id whose post is unknown draws nothing`() {
        val rows = feedRows(state(listOf(3, 2, 1)), posts(3, 1))
        assertEquals(listOf("feed-post-3", "feed-post-1"), keys(rows))
    }

    @Test
    fun `a duplicated id yields one row`() {
        val duplicated = FeedScopeState(order = KeysetOrder(listOf(3L, 2, 3)), didLoad = true)
        val rows = feedRows(duplicated, posts(3, 2))
        assertEquals(listOf("feed-post-3", "feed-post-2"), keys(rows))
    }

    @Test
    fun `the end spinner shows while paging`() {
        val rows = feedRows(state(listOf(2, 1), hasMore = true, isLoadingMore = true), posts(2, 1))
        assertEquals(FeedRow.LoadingMore, rows.last())
    }

    @Test
    fun `the walls section draws only wall rows, newest first`() {
        val posts = mapOf(10L to wallPost(10), 11L to wallPost(11))
        assertEquals(listOf("feed-wall-11", "feed-wall-10"), keys(wallRows(walls(listOf(11, 10)), posts, emptyMap(), emptySet())))
    }

    @Test
    fun `a blocked owner or author hides a wall row`() {
        val posts = mapOf(10L to wallPost(10, authorId = "a"), 11L to wallPost(11, authorId = "b", ownerId = "blocked-owner"))
        val extras = mapOf(11L to wallExtras("blocked-owner"), 10L to wallExtras("fine"))
        val rows = wallRows(walls(listOf(10, 11)), posts, extras, setOf("blocked-owner"))
        assertEquals(listOf("feed-wall-10"), keys(rows))
        val byAuthor = wallRows(walls(listOf(10, 11)), posts, extras, setOf("a"))
        assertEquals(listOf("feed-wall-11"), keys(byAuthor))
    }

    @Test
    fun `a wall row carries the extras it was fetched with`() {
        val extras = mapOf(10L to wallExtras("owner"))
        val rows = wallRows(walls(listOf(10)), mapOf(10L to wallPost(10)), extras, emptySet())
        assertEquals(extras[10L], (rows.last() as FeedRow.Wall).extras)
    }

    @Test
    fun `the wall spinner shows while more is paged, and a gap draws its row instead`() {
        val posts = mapOf(10L to wallPost(10), 9L to wallPost(9))
        val loading = wallRows(walls(listOf(10), cursor = 10, isLoadingMore = true), posts, emptyMap(), emptySet())
        assertEquals(FeedRow.WallsLoadingMore, loading.last())
        val gap = KeysetGap(index = 1, cursor = 10L, tailCursor = null, tailHasMore = false)
        val gapped = wallRows(walls(listOf(10, 9), gap = gap, isLoadingMore = true), posts, emptyMap(), emptySet())
        assertEquals(listOf("feed-wall-10", "feed-gap", "feed-wall-9"), keys(gapped))
    }

    @Test
    fun `a gap row sits between the head and the tail`() {
        val gap = KeysetGap(index = 2, cursor = "c:8", tailCursor = "c:1", tailHasMore = true)
        val rows = feedRows(state(listOf(9, 8, 3, 2), hasMore = true, gap = gap), posts(9, 8, 3, 2))
        assertEquals(listOf("feed-post-9", "feed-post-8", "feed-gap", "feed-post-3", "feed-post-2"), keys(rows))
    }

    @Test
    fun `a gap row leaves when the gap closes`() {
        val rows = feedRows(state(listOf(9, 8, 3, 2), hasMore = true), posts(9, 8, 3, 2))
        assertFalse(rows.contains(FeedRow.Gap))
    }

    @Test
    fun `a gap after the last post is still drawn`() {
        val gap = KeysetGap(index = 2, cursor = "c:8", tailCursor = null, tailHasMore = false)
        val rows = feedRows(state(listOf(9, 8), gap = gap), posts(9, 8))
        assertEquals(listOf("feed-post-9", "feed-post-8", "feed-gap"), keys(rows))
    }

    @Test
    fun `an open gap's fill draws no second spinner at the end`() {
        val gap = KeysetGap(index = 1, cursor = "c:8", tailCursor = "c:1", tailHasMore = true)
        val rows = feedRows(state(listOf(9, 3), hasMore = true, gap = gap, isLoadingMore = true), posts(9, 3))
        assertEquals(1, rows.count { it.contentType == "spinner" })
        assertTrue(rows.contains(FeedRow.Gap))
    }

    @Test
    fun `keys are stable and typed`() {
        assertEquals("feed-post-7", FeedRow.Post(feedPost(7)).key)
        assertEquals("post", FeedRow.Post(feedPost(7)).contentType)
        assertEquals("feed-wall-7", FeedRow.Wall(wallPost(7), null).key)
        assertEquals("wall", FeedRow.Wall(wallPost(7), null).contentType)
        assertTrue(FeedRow.Post(feedPost(7)).key != FeedRow.Wall(wallPost(7), null).key)
        val all = listOf(
            FeedRow.SeenBoundary, FeedRow.LoadingMore, FeedRow.Gap, FeedRow.WallsLoadingMore,
        )
        assertEquals(all.size, all.map { it.key }.toSet().size)
    }

    @Test
    fun `visible wall ids drop unknown and duplicate ids`() {
        val walls: Map<Long, WallPost> = mapOf(1L to wallPost(1), 2L to wallPost(2))
        assertEquals(listOf(2L, 1L), visibleWallIds(listOf(2, 9, 1, 2), walls, emptyMap(), emptySet()))
    }
}
