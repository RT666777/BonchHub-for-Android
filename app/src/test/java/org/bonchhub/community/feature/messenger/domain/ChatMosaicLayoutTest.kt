package org.bonchhub.community.feature.messenger.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.min

class ChatMosaicLayoutTest {
    private val landscape = 4032.0 to 3024.0
    private val portrait = 3024.0 to 4032.0
    private val square = 1000.0 to 1000.0

    private fun mosaic(vararg sizes: Pair<Double, Double>) = chatMosaicLayout(300.0, 380.0, sizes.toList())

    @Test
    fun `two landscapes are stacked, each the full width`() {
        val result = mosaic(landscape, landscape)
        assertEquals(ChatMosaicItem(0.0, 0.0, 300.0, 189.0, MosaicEdges(top = true, left = true, right = true)), result.items[0])
        assertEquals(0.0, result.items[1].x, 0.0)
        assertEquals(190.0, result.items[1].y, 0.0)
        assertEquals(300.0, result.width, 0.0)
        assertEquals(379.0, result.height, 0.0)
    }

    @Test
    fun `two squares stand side by side, a point apart`() {
        val result = mosaic(square, square)
        assertEquals(ChatMosaicItem(0.0, 0.0, 149.5, 149.0, MosaicEdges(top = true, left = true, bottom = true)), result.items[0])
        assertEquals(ChatMosaicItem(150.5, 0.0, 149.5, 149.0, MosaicEdges(top = true, right = true, bottom = true)), result.items[1])
    }

    @Test
    fun `a portrait first takes the left side whole, and the result is squeezed into the bound`() {
        val result = mosaic(portrait, landscape, landscape)
        assertEquals(300.0, result.width, 0.0)
        val first = result.items[0]
        assertTrue(abs(first.height - result.height) <= 1.0)
        assertTrue(result.height >= 378.0)
        assertEquals(MosaicEdges(top = true, left = true, bottom = true), first.edges)
        assertTrue(abs(result.items[1].x - first.right - 1.0) <= 0.05)
    }

    @Test
    fun `a single panorama still gets a tile`() {
        val result = mosaic(5000.0 to 1000.0)
        assertEquals(1, result.items.size)
        assertTrue(result.items[0].width > 0)
    }

    @Test
    fun `one photo fits the bound and keeps its proportions`() {
        assertEquals(300.0 to 225.0, displaySize(4032, 3024, 400.0))
        assertEquals(285.0 to 380.0, displaySize(3024, 4032, 400.0))
        assertEquals(300.0 to 74.0, displaySize(4000, 200, 400.0))
    }

    @Test
    fun `an album narrower than the bound shrinks the bound whole`() {
        assertEquals(280.0 to 354.0, albumMaximumSize(280.0))
        assertEquals(300.0 to 380.0, albumMaximumSize(360.0))
    }

    @Test
    fun `every album fits its bound, without gaps or overlaps`() {
        val mixed = listOf(landscape, portrait, square, 4000.0 to 900.0, portrait, landscape, 800.0 to 3000.0, square, landscape, portrait)
        val shapes = listOf(
            List(10) { landscape },
            List(10) { portrait },
            List(10) { square },
            mixed,
            List(10) { 6000.0 to 1000.0 },
            List(10) { 0.0 to 0.0 },
        )
        for (screen in listOf(320.0, 375.0, 393.0, 430.0)) {
            val available = screen * 0.78 - 4
            for (shape in shapes) {
                for (count in 1..MAX_MESSAGE_PHOTOS) {
                    val sizes = shape.take(count).map { (w, h) -> w.toInt() to h.toInt() }
                    val result = chatAlbumLayout(sizes, available)
                    val label = "screen=$screen count=$count shape=${shape.first()}"
                    assertEquals(label, count, result.items.size)
                    assertTrue(label, result.width <= min(300.0, available) + 0.01)
                    for (item in result.items) {
                        assertTrue("$label tile $item", item.width >= 1 && item.height >= 1)
                        assertTrue("$label tile $item", item.x >= -0.01 && item.y >= -0.01)
                        assertTrue("$label tile $item", item.right <= result.width + 0.5 && item.bottom <= result.height + 1.0)
                    }
                    for (i in result.items.indices) {
                        for (j in i + 1 until result.items.size) {
                            val a = result.items[i]
                            val b = result.items[j]
                            val overlaps = a.x + 0.25 < b.right - 0.25 && b.x + 0.25 < a.right - 0.25 &&
                                a.y + 0.25 < b.bottom - 0.25 && b.y + 0.25 < a.bottom - 0.25
                            assertTrue("$label tiles $i and $j overlap", !overlaps)
                        }
                    }
                    assertTrue(label, abs(result.items.maxOf { it.right } - result.width) <= 1.0)
                    assertTrue(label, abs(result.items.maxOf { it.bottom } - result.height) <= 1.0)
                }
            }
        }
    }

    @Test
    fun `five and more are laid in rows, the outer tiles on the outer edges`() {
        val result = mosaic(*Array(7) { landscape })
        val top = result.items.filter { it.edges.top }
        val bottom = result.items.filter { it.edges.bottom }
        assertTrue(top.isNotEmpty() && bottom.isNotEmpty())
        assertTrue(top.all { it.y == 0.0 })
        assertTrue(result.items.first().edges.left && result.items.first().edges.top)
        assertTrue(result.items.last().edges.right && result.items.last().edges.bottom)
    }
}
