package org.bonchhub.community.feature.feed.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedVisibilityTest {
    private val start = 0
    private val end = 1_000

    private fun visible(vararg items: VisibleItem, positionOf: (Long) -> Int? = { it.toInt() }) =
        visibleFeedPosts(items.toList(), start, end, positionOf)

    private fun post(id: Long, offset: Int, size: Int) = VisibleItem("feed-post-$id", offset, size)

    @Test
    fun `a row wholly in the window counts with its position`() {
        assertEquals(mapOf(5L to 5), visible(post(5, 100, 300)))
    }

    @Test
    fun `half visible counts and 49 percent does not`() {
        assertEquals(mapOf(1L to 1), visible(post(1, -50, 100)))
        assertTrue(visible(post(1, -51, 100)).isEmpty())
        assertEquals(mapOf(1L to 1), visible(post(1, 950, 100)))
        assertTrue(visible(post(1, 951, 100)).isEmpty())
    }

    @Test
    fun `a tall row counts once it fills half the window`() {
        assertEquals(mapOf(1L to 1), visible(post(1, -500, 3_000)))
        assertTrue(visible(post(1, 800, 3_000)).isEmpty())
        assertEquals(mapOf(1L to 1), visible(post(1, -2_000, 3_000)))
        assertTrue(visible(post(1, -2_600, 3_000)).isEmpty())
    }

    @Test
    fun `rows that are not posts are ignored`() {
        val items = arrayOf(
            VisibleItem("feed-wall-5", 0, 100),
            VisibleItem("feed-gap", 0, 100),
            VisibleItem("feed-seen-boundary", 0, 100),
            VisibleItem(5, 0, 100),
            VisibleItem("feed-post-x", 0, 100),
            post(7, 0, 100),
        )
        assertEquals(mapOf(7L to 7), visible(*items))
    }

    @Test
    fun `a post the scope does not know is skipped`() {
        assertEquals(mapOf(2L to 2), visible(post(1, 0, 100), post(2, 100, 100), positionOf = { if (it == 1L) null else 2 }))
    }

    @Test
    fun `a row with no height or wholly outside is not read`() {
        assertTrue(visible(post(1, 0, 0), post(2, 2_000, 100), post(3, -300, 100)).isEmpty())
    }
}
