package org.bonchhub.community.feature.navigator.ui

import androidx.compose.ui.geometry.Offset
import org.bonchhub.community.feature.navigator.ui.canvas.PolylineTrimmer
import org.junit.Assert.assertEquals
import org.junit.Test

class PolylineTrimmerTest {
    private val line = listOf(Offset(0f, 0f), Offset(100f, 0f), Offset(100f, 100f))

    @Test
    fun `nothing drawn is still the point it starts from`() {
        assertEquals(listOf(Offset.Zero), PolylineTrimmer.trimmed(line, 0f))
    }

    @Test
    fun `the finished line is the original, exactly`() {
        assertEquals(line, PolylineTrimmer.trimmed(line, 1f))
    }

    @Test
    fun `the last segment is cut where the fraction falls, not at the corner`() {
        val half = PolylineTrimmer.trimmed(line, 0.5f)

        assertEquals(2, half.size)
        assertEquals(Offset(100f, 0f), half.last())

        val threeQuarters = PolylineTrimmer.trimmed(line, 0.75f)
        assertEquals(3, threeQuarters.size)
        assertEquals(100f, threeQuarters.last().x, 0.01f)
        assertEquals(50f, threeQuarters.last().y, 0.01f)
    }

    @Test
    fun `a fraction outside the range is clamped rather than refused`() {
        assertEquals(listOf(Offset.Zero), PolylineTrimmer.trimmed(line, -1f))
        assertEquals(line, PolylineTrimmer.trimmed(line, 4f))
    }

    @Test
    fun `a line of one point is not a line`() {
        val single = listOf(Offset(5f, 5f))
        assertEquals(single, PolylineTrimmer.trimmed(single, 0.5f))
    }

    @Test
    fun `a line that goes nowhere does not divide by its own length`() {
        val stationary = listOf(Offset(5f, 5f), Offset(5f, 5f))
        assertEquals(listOf(Offset(5f, 5f)), PolylineTrimmer.trimmed(stationary, 0.5f))
    }
}
