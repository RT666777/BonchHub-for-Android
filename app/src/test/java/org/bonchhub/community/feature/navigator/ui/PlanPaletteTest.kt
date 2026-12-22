package org.bonchhub.community.feature.navigator.ui

import org.bonchhub.community.feature.navigator.ui.canvas.Lab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

class PlanPaletteTest {
    private fun lab(hex: Int) = Lab.ofArgb(hex)

    private fun chroma(value: Lab) = hypot(value.a, value.b)

    private fun hue(value: Lab) = atan2(value.b, value.a)

    @Test
    fun `lightness is Material's tone, on the scale it is stated in`() {
        assertEquals(100f, lab(0xFFFFFFFF.toInt()).l, 0.1f)
        assertEquals(0f, lab(0xFF000000.toInt()).l, 0.1f)
        assertEquals(27.6f, lab(0xFF424242.toInt()).l, 0.5f)
    }

    @Test
    fun `a grey of the drawing is a grey to the arithmetic too`() {
        for (hex in listOf(0xFFE6E7E8, 0xFFEFEFEF, 0xFFF1F2F2, 0xFFFFFFFF)) {
            assertTrue("$hex reads as coloured", chroma(lab(hex.toInt())) < 6f)
        }
    }

    @Test
    fun `the fills of the rooms are told apart by hue`() {
        val pink = lab(0xFFFFC3C2.toInt())
        val lavender = lab(0xFFF3E7FF.toInt())
        val peach = lab(0xFFFFE7D2.toInt())

        for (fill in listOf(pink, lavender, peach)) {
            assertTrue(chroma(fill) >= 6f)
        }
        assertTrue(abs(hue(pink) - hue(lavender)) > 0.5f)
        assertTrue(abs(hue(pink) - hue(peach)) > 0.3f)
    }

    @Test
    fun `re-toning keeps the hue and takes the lightness it is given`() {
        val source = lab(0xFFFFC3C2.toInt())
        val chroma = minOf(chroma(source), 18f)
        val retoned = Lab(26f, kotlin.math.cos(hue(source)) * chroma, kotlin.math.sin(hue(source)) * chroma)

        val back = lab(retoned.toColor().toArgb())

        assertEquals(26f, back.l, 1.5f)
        assertEquals(hue(source), hue(back), 0.15f)
    }

    @Test
    fun `a colour the screen cannot show comes back muted rather than the wrong hue`() {
        val source = lab(0xFFFFCC00.toInt())
        val vivid = Lab(92f, kotlin.math.cos(hue(source)) * 90f, kotlin.math.sin(hue(source)) * 90f)

        val back = lab(vivid.toColor().toArgb())

        assertTrue("the colour is not in gamut", back.l in 80f..100f)
        assertEquals(hue(source), hue(back), 0.2f)
    }
}

private fun androidx.compose.ui.graphics.Color.toArgb(): Int {
    val alpha = (alpha * 255f + 0.5f).toInt() shl 24
    val red = (red * 255f + 0.5f).toInt() shl 16
    val green = (green * 255f + 0.5f).toInt() shl 8
    val blue = (blue * 255f + 0.5f).toInt()
    return alpha or red or green or blue
}
