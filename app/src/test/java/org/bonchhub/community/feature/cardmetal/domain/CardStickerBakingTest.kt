package org.bonchhub.community.feature.cardmetal.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CardStickerBakingTest {
    private val width = 60
    private val height = 40
    private val scale = 1.5f

    private fun Int.r() = (this ushr 16) and 0xFF
    private fun Int.g() = (this ushr 8) and 0xFF
    private fun Int.b() = this and 0xFF
    private fun slope(byte: Int, range: Float) = (byte / 255f * 2 - 1) * range

    private fun rect(x0: Int, y0: Int, x1: Int, y1: Int) = FloatArray(width * height) { i ->
        if (i % width in x0..x1 && i / width in y0..y1) 1f else 0f
    }

    @Test
    fun `a sheet on bare metal is flat inside and slopes down at its own edge`() {
        val baked = CardStickerBaking.bake(rect(20, 10, 40, 30), elements = null, width, height, scale)
        val inside = 20 * width + 30
        assertEquals(0f, slope(baked.edge[inside].r(), CardStickerBaking.EDGE_SLOPE_RANGE), 0.01f)
        assertEquals(0f, slope(baked.relief[inside].r(), CardStickerBaking.DRAPE_SLOPE_RANGE), 0.01f)
        assertEquals(0, baked.relief[inside].b())
        assertTrue(slope(baked.edge[20 * width + 20].r(), CardStickerBaking.EDGE_SLOPE_RANGE) < -0.05f)
        assertTrue(slope(baked.edge[20 * width + 40].r(), CardStickerBaking.EDGE_SLOPE_RANGE) > 0.05f)
        assertTrue(slope(baked.edge[10 * width + 30].g(), CardStickerBaking.EDGE_SLOPE_RANGE) < -0.05f)
    }

    @Test
    fun `the shadow's height is the sheet's and fades past its edge`() {
        val baked = CardStickerBaking.bake(rect(20, 10, 40, 30), elements = null, width, height, scale)
        assertEquals(255, baked.edge[20 * width + 30].b())
        val justOutside = baked.edge[20 * width + 42].b()
        assertTrue(justOutside in 1..200)
        assertEquals(0, baked.edge[20 * width + 50].b())
    }

    @Test
    fun `paper comes off a relief no steeper than its tension`() {
        val elements = FloatArray(width * height) { i -> if (i % width == 30) 1f else 0f }
        val drape = CardStickerBaking.drape(elements, width, height, scale)
        val row = 20 * width
        val perPixel = (CardStickerBaking.DRAPE_TENSION / scale).toFloat()
        for (x in 1 until width) {
            assertTrue("at $x", abs(drape[row + x] - drape[row + x - 1]) <= perPixel + 1e-4f)
        }
        assertTrue(drape[row + 30] > drape[row + 27] && drape[row + 27] > drape[row + 24])
        assertEquals(0f, drape[row + 10], 1e-4f)
    }

    @Test
    fun `a taut sheet bridges a narrow gap almost without sagging`() {
        val elements = FloatArray(width * height) { i -> if (i % width in 26..28 || i % width in 32..34) 1f else 0f }
        val drape = CardStickerBaking.drape(elements, width, height, scale)
        val row = 20 * width
        assertTrue(drape[row + 30] > 0.6f * drape[row + 27])
    }

    @Test
    fun `the drape is baked only under the paper, with a fold at a relief's foot`() {
        val elements = FloatArray(width * height) { i -> if (i % width in 29..31 && i / width in 12..28) 1f else 0f }
        val baked = CardStickerBaking.bake(rect(20, 10, 40, 30), elements, width, height, scale)
        val row = 20 * width
        assertTrue(slope(baked.relief[row + 27].r(), CardStickerBaking.DRAPE_SLOPE_RANGE) < -0.02f)
        assertTrue(slope(baked.relief[row + 33].r(), CardStickerBaking.DRAPE_SLOPE_RANGE) > 0.02f)
        assertEquals(0, baked.relief[row + 30].b())
        assertTrue((23..27).any { baked.relief[row + it].b() > 0 })
        assertEquals(128, baked.relief[row + 5].r())
        assertEquals(0, baked.relief[row + 5].b())
    }

    @Test
    fun `a hologram's patches are shares of one whole, the same for the same owner`() {
        val first = CardStickerBaking.holoShares(left = 8, top = 4, width = 40, height = 24, scale = scale, seed = 0.37f)
        val again = CardStickerBaking.holoShares(left = 8, top = 4, width = 40, height = 24, scale = scale, seed = 0.37f)
        assertEquals(10, first.width)
        assertEquals(6, first.height)
        assertTrue(first.pixels.contentEquals(again.pixels))
        first.pixels.forEach { assertEquals(255f, (it.r() + it.g() + it.b()).toFloat(), 2f) }
    }
}
