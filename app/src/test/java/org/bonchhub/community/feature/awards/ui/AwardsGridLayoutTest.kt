package org.bonchhub.community.feature.awards.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AwardsGridLayoutTest {
    @Test
    fun `every phone in portrait keeps three columns`() {
        listOf(336f, 369f, 388f, 406f).forEach { width ->
            val grid = AwardsGridLayout(width)
            assertEquals("width $width", 3, grid.columns)
            assertFalse(grid.centersContent)
        }
    }

    @Test
    fun `a tile is a whole dp, and three of them with their gaps fit the width`() {
        val grid = AwardsGridLayout(388f)
        assertEquals(122f, grid.side)
        assertTrue(3 * grid.side + 2 * AwardsGridLayout.SPACING <= 388f)
    }

    @Test
    fun `the height counts whole rows and the gaps between them only`() {
        val grid = AwardsGridLayout(388f)
        assertEquals(0f, grid.height(0))
        assertEquals(122f, grid.height(3))
        assertEquals(254f, grid.height(4))
        assertEquals(254f, grid.height(6))
    }

    @Test
    fun `a wide window adds columns instead of growing tiles, and centres the block`() {
        val grid = AwardsGridLayout(900f)
        assertTrue(grid.columns > 3)
        assertTrue(grid.side <= AwardsGridLayout.MAX_TILE_SIDE)
        assertTrue(grid.centersContent)
        val inset = grid.leadingInset(2)
        assertEquals(900f, 2 * inset + grid.contentWidth(2), 1f)
    }
}
