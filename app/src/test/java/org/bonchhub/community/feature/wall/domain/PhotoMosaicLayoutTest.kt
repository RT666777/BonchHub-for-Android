package org.bonchhub.community.feature.wall.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoMosaicLayoutTest {
    private val width = 360f
    private val shapes = listOf(0.5f, 0.75f, 1f, 1.33f, 1.78f, 3f)

    @Test
    fun `no layout is taller than one and a quarter widths`() {
        for (count in 1..4) {
            for (first in shapes) for (rest in shapes) {
                val layout = photoMosaicLayout(listOf(first) + List(count - 1) { rest }, width)
                assertTrue("$count: $first/$rest → ${layout.height}", layout.height <= width * 1.25f + 0.5f)
                assertEquals(count, layout.tiles.size)
            }
        }
    }

    @Test
    fun `tiles stay inside the mosaic and do not overlap`() {
        for (count in 1..4) for (first in shapes) {
            val layout = photoMosaicLayout(listOf(first) + List(count - 1) { 1f }, width)
            layout.tiles.forEach { tile ->
                assertTrue(tile.x >= 0f && tile.right <= width + 0.01f)
                assertTrue(tile.y >= 0f && tile.bottom <= layout.height + 0.01f)
            }
            layout.tiles.forEachIndexed { i, a ->
                layout.tiles.drop(i + 1).forEach { b ->
                    val overlaps = a.x < b.right && b.x < a.right && a.y < b.bottom && b.y < a.bottom
                    assertTrue("$count/$first: $a over $b", !overlaps)
                }
            }
        }
    }

    @Test
    fun `the first photo is never smaller than the others`() {
        for (count in 2..4) for (first in shapes) {
            val tiles = photoMosaicLayout(listOf(first) + List(count - 1) { 1f }, width).tiles
            val area = { t: MosaicTile -> t.width * t.height }
            assertTrue(tiles.drop(1).all { area(tiles[0]) >= area(it) - 1f })
        }
    }

    @Test
    fun `one photo keeps its proportions within four by five and sixteen by nine`() {
        assertEquals(360f / 0.8f, photoMosaicLayout(listOf(0.3f), width).height, 1f)
        assertEquals(202f, photoMosaicLayout(listOf(3f), width).height, 1f)
        assertEquals(270f, photoMosaicLayout(listOf(1.3333f), width).height, 1f)
    }

    @Test
    fun `two wide photos stack, two tall ones stand side by side`() {
        val stacked = photoMosaicLayout(listOf(2f, 2f), width).tiles
        assertEquals(stacked[0].width, width)
        assertTrue(stacked[1].y > 0f)
        val sideBySide = photoMosaicLayout(listOf(0.75f, 0.75f), width).tiles
        assertEquals(0f, sideBySide[1].y)
    }

    @Test
    fun `only the mosaic's own outer corners are rounded`() {
        val layout = photoMosaicLayout(listOf(1f, 1f, 1f, 1f), width)
        val corners = layout.tiles.map { mosaicCorners(it, width, layout.height) }
        assertEquals(MosaicCorners(topStart = true, topEnd = false, bottomEnd = false, bottomStart = true), corners[0])
        assertEquals(MosaicCorners(topStart = false, topEnd = true, bottomEnd = false, bottomStart = false), corners[1])
    }

    @Test
    fun `nothing to lay out lays out nothing`() {
        assertEquals(0f, photoMosaicLayout(emptyList(), width).height)
        assertEquals(0f, photoMosaicLayout(listOf(1f), 0f).height)
    }
}
