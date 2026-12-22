package org.bonchhub.community.core.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeChoiceTest {
    @Test
    fun `every choice survives being written and read back`() {
        ThemeChoice.entries.forEach { choice ->
            assertEquals(choice, themeChoiceOf(choice.name))
        }
    }

    @Test
    fun `nothing stored means following the phone`() {
        assertEquals(ThemeChoice.SYSTEM, themeChoiceOf(null))
    }

    @Test
    fun `a name this build does not know is read as following the phone`() {
        assertEquals(ThemeChoice.SYSTEM, themeChoiceOf("BLACK_OLED"))
        assertEquals(ThemeChoice.SYSTEM, themeChoiceOf(""))
        assertEquals(ThemeChoice.SYSTEM, themeChoiceOf("dark"))
    }
}
