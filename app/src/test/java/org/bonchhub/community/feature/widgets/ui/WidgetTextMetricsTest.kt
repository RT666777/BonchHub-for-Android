package org.bonchhub.community.feature.widgets.ui

import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetTextMetricsTest {
    @Test
    fun `a Roboto line is 1·328 em tall with its font padding, and grows with the font scale`() {
        assertEquals(21.25f, textHeight(16.sp, 1f), 0.01f)
        assertEquals(21.25f * 1.3f, textHeight(16.sp, 1.3f), 0.01f)
        assertEquals(16 * (1.172f * 2 + 0.156f), textHeight(16.sp, 1f, lines = 2), 0.01f)
    }

    @Test
    fun `width is additive, bold is wider, and a larger size is wider in proportion`() {
        val regular = textWidth("Философия", 14.sp, 1f)
        assertTrue(textWidth("Философия", 14.sp, 1f, bold = true) > regular)
        assertEquals(regular * 2, textWidth("Философия", 28.sp, 1f), 0.01f)
        assertEquals(
            textWidth("10:45", 14.sp, 1f) + textWidth("–12:20", 14.sp, 1f),
            textWidth("10:45–12:20", 14.sp, 1f),
            0.01f,
        )
    }

    @Test
    fun `an hour at 30sp bold is under the width a Pixel 2x2 has inside its padding`() {
        assertTrue(textWidth("10:45", 30.sp, 1f, bold = true) < 151f)
    }

    @Test
    fun `text wraps by word and a word wider than the line is broken across lines`() {
        val line = textWidth("Теория", 16.sp, 1f, bold = true) + 1f
        assertEquals(1, wrappedLines("Теория", 16.sp, 1f, line, maxLines = 4, bold = true))
        assertEquals(2, wrappedLines("Теория Теория", 16.sp, 1f, line, maxLines = 4, bold = true))
        assertEquals(3, wrappedLines("Теориятеориятеория", 16.sp, 1f, line, maxLines = 4, bold = true))
        assertEquals(2, wrappedLines("Теория Теория Теория", 16.sp, 1f, line, maxLines = 2, bold = true))
    }
}
