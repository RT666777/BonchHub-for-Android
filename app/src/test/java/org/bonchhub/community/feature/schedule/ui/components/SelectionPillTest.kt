package org.bonchhub.community.feature.schedule.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionPillTest {
    private val rowWidth = 600f
    private val gap = 12f

    @Test
    fun `at rest the pill covers one cell, inset by the gap`() {
        val pill = selectionPill(offset = 2f, rowWidth = rowWidth, gap = gap)

        assertEquals(206f, pill.left, TOLERANCE)
        assertEquals(88f, pill.width, TOLERANCE)
    }

    @Test
    fun `the pill stretches on the way and settles back on arrival`() {
        val travelling = selectionPill(offset = 2.5f, rowWidth = rowWidth, gap = gap)
        val arrived = selectionPill(offset = 3f, rowWidth = rowWidth, gap = gap)

        assertTrue(travelling.width > arrived.width)
        assertEquals(arrived.width, selectionPill(2f, rowWidth, gap).width, TOLERANCE)
    }

    @Test
    fun `the stretch grows evenly from both ends`() {
        val resting = selectionPill(offset = 2f, rowWidth = rowWidth, gap = gap)
        val travelling = selectionPill(offset = 2.5f, rowWidth = rowWidth, gap = gap)

        val grownLeft = resting.left + 50f - travelling.left
        val grownRight = travelling.right - (resting.right + 50f)
        assertEquals(grownLeft, grownRight, TOLERANCE)
    }

    @Test
    fun `the pill never leaves the row at either end`() {
        for (step in 0..50) {
            val pill = selectionPill(offset = step / 10f, rowWidth = rowWidth, gap = gap)

            assertTrue("left out of range at $step", pill.left >= 0f)
            assertTrue("right out of range at $step", pill.right <= rowWidth)
            assertTrue("empty pill at $step", pill.width > 0f)
        }
    }

    private companion object {
        const val TOLERANCE = 0.001f
    }
}
