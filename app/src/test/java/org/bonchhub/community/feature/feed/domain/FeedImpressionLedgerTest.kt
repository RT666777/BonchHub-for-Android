package org.bonchhub.community.feature.feed.domain

import org.bonchhub.community.feature.feed.data.FeedViewItemRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedImpressionLedgerTest {
    private fun seen(ledger: FeedImpressionLedger, id: Long, position: Int, from: Long, to: Long) {
        ledger.appeared(id, position, from)
        ledger.disappeared(id, to)
    }

    @Test
    fun `999 ms is not a view and 1000 ms is`() {
        val ledger = FeedImpressionLedger()
        seen(ledger, 1, 0, 0, 999)
        assertTrue(ledger.pendingRecords().isEmpty())
        seen(ledger, 2, 4, 0, 1_000)
        assertEquals(listOf(FeedViewRecord(2, 1_000, 4, opened = false)), ledger.pendingRecords())
        assertTrue(ledger.hasPending)
    }

    @Test
    fun `two sightings of one post sum their dwell`() {
        val ledger = FeedImpressionLedger()
        seen(ledger, 1, 3, 0, 1_500)
        seen(ledger, 1, 3, 10_000, 12_000)
        assertEquals(3_500L, ledger.pendingRecords().single().dwellMs)
    }

    @Test
    fun `the position keeps the best`() {
        val ledger = FeedImpressionLedger()
        seen(ledger, 1, 5, 0, 2_000)
        seen(ledger, 1, 2, 5_000, 7_000)
        seen(ledger, 1, 9, 8_000, 10_000)
        assertEquals(2, ledger.pendingRecords().single().position)
    }

    @Test
    fun `opening is sticky and needs no dwell`() {
        val ledger = FeedImpressionLedger()
        ledger.opened(1)
        assertEquals(listOf(FeedViewRecord(1, 0, null, opened = true)), ledger.pendingRecords())
        seen(ledger, 1, 4, 0, 3_000)
        val record = ledger.pendingRecords().single()
        assertTrue(record.opened)
        assertEquals(3_000L, record.dwellMs)
        assertEquals(4, record.position)
        seen(ledger, 1, 4, 10_000, 12_000)
        assertTrue(ledger.pendingRecords().single().opened)
    }

    @Test
    fun `a post already visible keeps its first since`() {
        val ledger = FeedImpressionLedger()
        ledger.appeared(1, 0, 0)
        ledger.appeared(1, 7, 800)
        assertEquals(setOf(1L), ledger.visible)
        ledger.disappeared(1, 1_200)
        assertEquals(FeedViewRecord(1, 1_200, 0, opened = false), ledger.pendingRecords().single())
        assertTrue(ledger.visible.isEmpty())
    }

    @Test
    fun `disappearing what never appeared is nothing`() {
        val ledger = FeedImpressionLedger()
        ledger.disappeared(1, 5_000)
        assertFalse(ledger.hasPending)
    }

    @Test
    fun `a batch holds a hundred records at most, in the order they were first seen, and takes them out`() {
        val ledger = FeedImpressionLedger()
        (1L..150L).forEach { seen(ledger, it, it.toInt(), 0, 2_000) }

        val first = ledger.nextBatch { "b1" }!!
        assertEquals("b1", first.batchId)
        assertEquals((1L..100L).toList(), first.items.map { it.postId })
        assertEquals(50, ledger.pendingRecords().size)
        ledger.settle("b1")

        val second = ledger.nextBatch { "b2" }!!
        assertEquals((101L..150L).toList(), second.items.map { it.postId })
        assertFalse(ledger.hasPending)
        ledger.settle("b2")
        assertNull(ledger.nextBatch { "b3" })
    }

    @Test
    fun `the batch in flight is resent verbatim with the same id until it is settled`() {
        val ledger = FeedImpressionLedger()
        seen(ledger, 1, 0, 0, 2_000)
        var made = 0
        val first = ledger.nextBatch { "id${++made}" }!!
        seen(ledger, 2, 1, 0, 2_000)
        val again = ledger.nextBatch { "id${++made}" }!!
        assertSame(first, again)
        assertEquals(1, made)
        assertEquals(listOf(2L), ledger.pendingRecords().map { it.postId })
        ledger.settle("not-it")
        assertSame(first, ledger.nextBatch { "x" })
        ledger.settle(first.batchId)
        assertEquals(listOf(2L), ledger.nextBatch { "id2" }!!.items.map { it.postId })
    }

    @Test
    fun `a post seen again while its batch flies is a new record`() {
        val ledger = FeedImpressionLedger()
        seen(ledger, 1, 0, 0, 2_000)
        val batch = ledger.nextBatch { "b" }!!
        seen(ledger, 1, 0, 5_000, 7_000)
        assertEquals(2_000L, batch.items.single().dwellMs)
        assertEquals(2_000L, ledger.pendingRecords().single().dwellMs)
    }

    @Test
    fun `a snapshot restores what waited and what flew`() {
        val flying = FeedViewBatch("old", listOf(FeedViewRecord(9, 1_000, 1, false)))
        val ledger = FeedImpressionLedger(listOf(FeedViewRecord(1, 2_000, 0, false)), flying)
        assertEquals(flying, ledger.inFlightBatch())
        assertSame(flying, ledger.nextBatch { "new" })
        ledger.settle("old")
        assertNull(ledger.inFlightBatch())
        assertEquals(listOf(1L), ledger.nextBatch { "new" }!!.items.map { it.postId })
    }

    @Test
    fun `nothing pending gives no batch`() {
        assertNull(FeedImpressionLedger().nextBatch { "b" })
    }

    @Test
    fun `clear forgets everything`() {
        val ledger = FeedImpressionLedger()
        ledger.appeared(1, 0, 0)
        seen(ledger, 2, 0, 0, 2_000)
        ledger.nextBatch { "b" }
        ledger.clear()
        assertTrue(ledger.visible.isEmpty())
        assertFalse(ledger.hasPending)
        assertNull(ledger.inFlightBatch())
    }

    @Test
    fun `a record is clamped to the schema's limits`() {
        val clamped = clampedViewItem(FeedViewRecord(1, 90_000_000L, 20_000, opened = true))
        assertEquals(FeedViewItemRequest(1, 86_400_000L, 10_000, true), clamped)
        assertEquals(FeedViewItemRequest(1, 0, null, false), clampedViewItem(FeedViewRecord(1, -5, null, false)))
        assertEquals(FeedViewItemRequest(1, 1_000, 0, false), clampedViewItem(FeedViewRecord(1, 1_000, -3, false)))
    }
}
