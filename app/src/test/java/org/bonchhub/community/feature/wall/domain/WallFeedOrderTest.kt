package org.bonchhub.community.feature.wall.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WallFeedOrderTest {
    @Test
    fun `a re-read first page keeps what was paged in below it when the two join`() {
        val deep = WallFeedOrder(listOf(9, 8, 7, 6, 5, 4), nextBeforeId = 4, hasMore = true)
        val refreshed = deep.withFirstPage(listOf(10, 9, 8, 7), pinnedId = null, nextBeforeId = 7, hasMore = true)
        assertEquals(listOf(10L, 9, 8, 7, 6, 5, 4), refreshed.postIds)
        assertEquals(4L, refreshed.nextBeforeId)
    }

    @Test
    fun `a first page that does not join starts the feed again`() {
        val old = WallFeedOrder(listOf(3, 2, 1), nextBeforeId = 1, hasMore = false)
        val fresh = old.withFirstPage(listOf(30, 29), pinnedId = null, nextBeforeId = 29, hasMore = true)
        assertEquals(listOf(30L, 29), fresh.postIds)
        assertEquals(29L, fresh.nextBeforeId)
        assertTrue(fresh.canLoadMore)
    }

    @Test
    fun `the pinned post is drawn first and only once`() {
        val order = WallFeedOrder(listOf(5, 4, 3), pinnedId = 4)
        assertEquals(listOf(4L, 5, 3), order.ordered)
    }

    @Test
    fun `an unpinned post goes back to its place by time`() {
        val order = WallFeedOrder(listOf(9, 5, 3), pinnedId = 7)
        assertEquals(listOf(9L, 7, 5, 3), order.withPinned(null).ordered)
        assertEquals(listOf(5L, 9, 7, 3), order.withPinned(5).ordered)
    }

    @Test
    fun `one's own post heard on the socket before the answer is not inserted twice`() {
        val order = WallFeedOrder(listOf(2, 1)).withNewPost(3).withNewPost(3)
        assertEquals(listOf(3L, 2, 1), order.postIds)
        assertEquals(order, order.withNewPost(order.postIds.first()))
    }

    @Test
    fun `a blocked author's post is hidden, the owner's never`() {
        val authors = mapOf(1L to "owner", 2L to "blocked", 3L to "friend")
        val order = WallFeedOrder(listOf(3, 2, 1))
        assertEquals(listOf(3L, 1), order.visible("owner", setOf("blocked")) { authors[it] })
        assertEquals(listOf(3L, 2, 1), order.visible("blocked", setOf("blocked")) { authors[it] })
        assertEquals(listOf(3L), WallFeedOrder(listOf(3, 4)).visible("owner", emptySet()) { authors[it] })
    }

    @Test
    fun `a deleted post leaves the feed and the pin`() {
        val order = WallFeedOrder(listOf(3, 2), pinnedId = 3).without(3)
        assertEquals(listOf(2L), order.ordered)
        assertFalse(order.pinnedId == 3L)
    }
}
