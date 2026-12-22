package org.bonchhub.community.feature.feed.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeysetOrderTest {
    private fun page(ids: List<Long>, cursor: String?, hasMore: Boolean) = KeysetPage(ids, cursor, hasMore)

    private fun held() = KeysetOrder(listOf(5L, 4, 3), cursor = "c:3", hasMore = true)

    private fun withGap() = held().withFirstPage(page(listOf(30, 29, 28), "c:28", true))

    @Test
    fun `a first page into an empty order is the order`() {
        val order = KeysetOrder<String>().withFirstPage(page(listOf(3, 2, 1), "c:1", true))
        assertEquals(listOf(3L, 2, 1), order.ids)
        assertEquals("c:1", order.cursor)
        assertTrue(order.hasMore)
        assertNull(order.gap)
    }

    @Test
    fun `a joined page keeps the tail and the cursor`() {
        val order = KeysetOrder(listOf(10L, 9, 8, 7, 6), cursor = "c:6", hasMore = true)
        val refreshed = order.withFirstPage(page(listOf(12, 11, 10, 9), "c:9", true))
        assertEquals(listOf(12L, 11, 10, 9, 8, 7, 6), refreshed.ids)
        assertEquals("c:6", refreshed.cursor)
        assertTrue(refreshed.hasMore)
        assertNull(refreshed.gap)
    }

    @Test
    fun `a page of more new posts than it holds opens a gap and keeps the tail`() {
        val order = withGap()
        assertEquals(listOf(30L, 29, 28, 5, 4, 3), order.ids)
        assertEquals(KeysetGap(index = 3, cursor = "c:28", tailCursor = "c:3", tailHasMore = true), order.gap)
        assertEquals("c:28", order.nextCursor)
    }

    @Test
    fun `filling the gap inserts before the tail`() {
        val (order, added) = withGap().withMorePage(page(listOf(27, 26), "c:26", true))
        assertEquals(2, added)
        assertEquals(listOf(30L, 29, 28, 27, 26, 5, 4, 3), order.ids)
        assertEquals(KeysetGap(index = 5, cursor = "c:26", tailCursor = "c:3", tailHasMore = true), order.gap)
    }

    @Test
    fun `the gap closes on meeting the tail and the cursor is the tail's again`() {
        val (filled, _) = withGap().withMorePage(page(listOf(27, 26), "c:26", true))
        val (closed, added) = filled.withMorePage(page(listOf(25, 5), "c:5", true))
        assertEquals(1, added)
        assertEquals(listOf(30L, 29, 28, 27, 26, 25, 5, 4, 3), closed.ids)
        assertNull(closed.gap)
        assertEquals("c:3", closed.cursor)
        assertTrue(closed.hasMore)
        assertEquals("c:3", closed.nextCursor)
    }

    @Test
    fun `the gap closes when its page is the last`() {
        val (closed, _) = withGap().withMorePage(page(listOf(27), null, false))
        assertNull(closed.gap)
        assertEquals(listOf(30L, 29, 28, 27, 5, 4, 3), closed.ids)
        assertEquals("c:3", closed.cursor)
    }

    @Test
    fun `a first page that reaches past the gap closes it`() {
        val reached = withGap().withFirstPage(page(listOf(32, 31, 30, 29, 28, 5), "c:5", true))
        assertEquals(listOf(32L, 31, 30, 29, 28, 5, 4, 3), reached.ids)
        assertNull(reached.gap)
        assertEquals("c:3", reached.cursor)
        assertTrue(reached.hasMore)
    }

    @Test
    fun `a first page that joins above the gap moves the gap down with the new posts`() {
        val refreshed = withGap().withFirstPage(page(listOf(31, 30), "c:30", true))
        assertEquals(listOf(31L, 30, 29, 28, 5, 4, 3), refreshed.ids)
        assertEquals(4, refreshed.gap?.index)
        assertEquals("c:28", refreshed.gap?.cursor)
    }

    @Test
    fun `a last page that does not join replaces the list`() {
        val replaced = held().withFirstPage(page(listOf(30, 29), null, false))
        assertEquals(listOf(30L, 29), replaced.ids)
        assertNull(replaced.cursor)
        assertFalse(replaced.hasMore)
        assertNull(replaced.gap)
    }

    @Test
    fun `a second page that does not join while a gap is open starts again`() {
        val reset = withGap().withFirstPage(page(listOf(60, 59, 58), "c:58", true))
        assertEquals(listOf(60L, 59, 58), reset.ids)
        assertEquals("c:58", reset.cursor)
        assertTrue(reset.hasMore)
        assertNull(reset.gap)
    }

    @Test
    fun `an empty page replaces`() {
        val replaced = held().withFirstPage(page(emptyList(), null, false))
        assertTrue(replaced.ids.isEmpty())
        assertFalse(replaced.hasMore)
    }

    @Test
    fun `an older page without a gap is appended and the cursor replaced`() {
        val (order, added) = held().withMorePage(page(listOf(3, 2, 1), "c:1", false))
        assertEquals(2, added)
        assertEquals(listOf(5L, 4, 3, 2, 1), order.ids)
        assertEquals("c:1", order.cursor)
        assertFalse(order.hasMore)
        assertNull(order.nextCursor)
    }

    @Test
    fun `a page that added nothing counts none`() {
        val (order, added) = held().withMorePage(page(listOf(5, 4), "c:4", true))
        assertEquals(0, added)
        assertEquals(held().ids, order.ids)
        assertEquals("c:4", order.cursor)
    }

    @Test
    fun `removal before the gap moves it up`() {
        val removed = withGap().without(setOf(29L, 5L))
        assertEquals(listOf(30L, 28, 4, 3), removed.ids)
        assertEquals(2, removed.gap?.index)
        val order = withGap()
        assertTrue(order === order.without(setOf(99L)))
    }

    @Test
    fun `an insert at the top dedupes and moves the gap down`() {
        val inserted = withGap().withInsertedAt(0, 31)
        assertEquals(listOf(31L, 30, 29, 28, 5, 4, 3), inserted.ids)
        assertEquals(4, inserted.gap?.index)
        val again = inserted.withInsertedAt(0, 31)
        assertEquals(inserted, again)
    }

    @Test
    fun `an insert below the gap leaves it where it is`() {
        val inserted = withGap().withInsertedAt(5, 2)
        assertEquals(3, inserted.gap?.index)
    }

    @Test
    fun `more is needed near the end when there is no gap`() {
        val order = KeysetOrder((10L downTo 1L).toList(), cursor = "c:1", hasMore = true)
        assertFalse(order.needsMore(4))
        assertTrue(order.needsMore(5))
        assertFalse(order.copy(hasMore = false).needsMore(9))
        assertFalse(order.copy(cursor = null).needsMore(9))
    }

    @Test
    fun `more is needed near the gap and not near the end while a gap is open`() {
        val order = KeysetOrder((30L downTo 1L).toList(), cursor = "c:1", hasMore = true,
            gap = KeysetGap(index = 20, cursor = "c:11", tailCursor = "c:1", tailHasMore = true))
        assertTrue(order.needsMore(15))
        assertFalse(order.needsMore(14))
        assertFalse(order.needsMore(3))
        assertTrue(order.copy(hasMore = false, cursor = null).needsMore(16))
    }

    @Test
    fun `the wall half is the same rule over a numeric cursor`() {
        val order = KeysetOrder(listOf(9L, 8, 7), cursor = 7L, hasMore = true)
        val gapped = order.withFirstPage(KeysetPage(listOf(30L, 29), 29L, true))
        assertEquals(KeysetGap(index = 2, cursor = 29L, tailCursor = 7L, tailHasMore = true), gapped.gap)
        assertEquals(29L, gapped.nextCursor)
    }
}
