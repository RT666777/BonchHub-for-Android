package org.bonchhub.community.feature.cardmetal.domain

import kotlin.math.exp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardFinishMaskBakingTest {
    @Test
    fun `the sparse blur is the ordinary gaussian with zero edges`() {
        val width = 23
        val height = 17
        val source = FloatArray(width * height)
        source[5 * width + 4] = 1f
        source[11 * width + 18] = 0.5f
        source[0] = 0.25f
        val sigma = 1.7f
        val out = CardFinishMaskBaking.blur(source, width, height, sigma)

        val radius = kotlin.math.ceil(sigma * 3).toInt()
        val kernel = DoubleArray(radius * 2 + 1) { exp(-((it - radius) * (it - radius)) / (2.0 * sigma * sigma)) }
        val sum = kernel.sum()
        for (y in 0 until height) for (x in 0 until width) {
            var expected = 0.0
            for (dy in -radius..radius) for (dx in -radius..radius) {
                val sx = x + dx
                val sy = y + dy
                if (sx !in 0 until width || sy !in 0 until height) continue
                expected += source[sy * width + sx] * kernel[dx + radius] / sum * kernel[dy + radius] / sum
            }
            assertEquals("at ($x, $y)", expected, out[y * width + x].toDouble(), 1e-5)
        }
    }

    private fun layout(width: Int, height: Int, pixelsPerDp: Float) = CardFinishLayout(
        widthPx = width,
        heightPx = height,
        pixelsPerDp = pixelsPerDp,
        headerBottom = 0f,
        footerTop = height / pixelsPerDp,
        photoX = -100f,
        photoY = -100f,
        photoWidth = 1f,
        photoHeight = 1f,
        photoCorner = 0f,
        corner = 0f,
    )

    private fun Int.r() = (this ushr 16) and 0xFF
    private fun Int.g() = (this ushr 8) and 0xFF
    private fun Int.b() = this and 0xFF

    private fun slope(byte: Int) = (byte / 255.0 * 2 - 1) * CardFinishMaskBaking.SLOPE_RANGE

    @Test
    fun `ink takes the classes' coverage and the relief its foil and slopes`() {
        val width = 40
        val height = 30
        val color = IntArray(width * height)
        val classes = IntArray(width * height)
        for (y in 10 until 20) for (x in 10 until 20) {
            color[y * width + x] = 0xFFEF8733.toInt()
            classes[y * width + x] = 0xFFFFFF00.toInt()
        }
        val baked = CardFinishMaskBaking.bake(layout(width, height, 2f), 0.3f, color, classes)

        val inside = 15 * width + 15
        assertEquals(0xFFEF8733.toInt(), baked.ink[inside])
        assertEquals(0, baked.ink[0])
        assertEquals(0xFF, baked.relief[inside].r())
        assertEquals(0.0, slope(baked.relief[inside].g()), 0.02)
        assertTrue(slope(baked.relief[15 * width + 10].g()) < -0.2)
        assertTrue(slope(baked.relief[15 * width + 19].g()) > 0.2)
        val outside = 15 * width + 22
        assertTrue(baked.detail2[outside].g() > 0)
        assertEquals(0, baked.relief[outside].r())
        for (texture in listOf(baked.relief, baked.detail, baked.detail2, baked.field, baked.weights)) {
            assertTrue(texture.all { (it ushr 24) == 0xFF })
        }
    }

    @Test
    fun `the foil's three shares add up to one everywhere`() {
        val baked = CardFinishMaskBaking.bake(layout(400, 240, 2.75f), 0.61f, null, null)
        assertEquals(50 * 30, baked.weights.size)
        for (w in baked.weights) assertEquals(255.0, (w.r() + w.g() + w.b()).toDouble(), 2.0)
    }

    @Test
    fun `a card without a mask still has its brushing and the owner's scratches`() {
        val a = CardFinishMaskBaking.bake(layout(400, 240, 2.75f), 0.61f, null, null)
        val b = CardFinishMaskBaking.bake(layout(400, 240, 2.75f), 0.12f, null, null)
        assertTrue(a.detail.map { it.r() }.toSet().size > 50)
        assertTrue(a.detail.any { it.g() > 40 })
        assertTrue(!a.detail.contentEquals(b.detail))
        assertTrue(a.ink.all { it == 0 })
    }

    @Test
    fun `the noise walked along a row is the shader's noise`() {
        val row = CardFinishNoise.Row()
        for (y in listOf(0.3f, 17.9f, 412.25f)) {
            row.start(y)
            var x = 0.1f
            while (x < 300f) {
                assertEquals(CardFinishNoise.valueNoise(x, y), row.at(x), 1e-6f)
                x += 0.37f
            }
        }
    }

    @Test
    fun `halving keeps a letter's colour on its edge and averages its coverage`() {
        val orange = 0xEF8733
        val pixels = intArrayOf(
            (0xFF shl 24) or orange, 0, 0x00000000, 0,
            (0x80 shl 24) or orange, 0, 0, (0xFF shl 24) or 0xFFFFFF,
        )
        val half = CardFinishMaskBaking.halve(pixels, 4, 2)
        assertEquals(2, half.size)
        assertEquals((95 shl 24) or orange, half[0])
        assertEquals((63 shl 24) or 0xFFFFFF, half[1])
        assertEquals(2 * 1, CardFinishMaskBaking.halve(IntArray(3 * 2), 3, 2).size)
    }
}
