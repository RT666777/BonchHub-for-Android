package org.bonchhub.community.feature.spotlight.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotlightBackdropBlurTest {
    @Test
    fun `a flat grey stays that grey to the very edge — no dark frame`() {
        val grey = 0xFF808080.toInt()
        val blurred = blurBackdropPixels(IntArray(96 * 54) { grey }, width = 96, height = 54)

        assertTrue(blurred.all { it == grey })
    }

    @Test
    fun `a hard edge becomes a ramp and the far sides keep their colour`() {
        val width = 96
        val height = 40
        val pixels = IntArray(width * height) { if (it % width < width / 2) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }

        val row = blurBackdropPixels(pixels, width, height).copyOfRange(0, width).map { it and 0xFF }

        assertEquals(0, row.first())
        assertEquals(255, row.last())
        assertTrue("the middle is a mix", row[width / 2] in 100..155)
        assertEquals("brightness only ever rises across the edge", row.sorted(), row)
    }

    @Test
    fun `colour comes out a little stronger and opaque`() {
        val dull = 0x00A06060
        val out = blurBackdropPixels(IntArray(16 * 16) { dull }, width = 16, height = 16).first()

        assertEquals(0xFF, out ushr 24)
        val red = (out shr 16) and 0xFF
        val green = (out shr 8) and 0xFF
        assertTrue("red moves away from grey", red > 0xA0)
        assertTrue("green moves the other way", green < 0x60)
    }
}
