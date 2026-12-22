package org.bonchhub.community.core.designsystem

import org.bonchhub.community.core.designsystem.component.initialsOf
import org.junit.Assert.assertEquals
import org.junit.Test

class AvatarInitialsTest {
    @Test
    fun `both shapes the university publishes`() {
        assertEquals("ИП", initialsOf("Иван Петров"))
        assertEquals("КН", initialsOf("Ковалёва Н. А."))
    }

    @Test
    fun `an invisible letter is not an initial`() {
        assertEquals("Д", initialsOf("Дима ᅠᅠᅠᅠ"))
        assertEquals("Д", initialsOf("Дима ㅤ"))
    }

    @Test
    fun `a blank word does not use up one of the two places`() {
        assertEquals("ИП", initialsOf("Иван ᅠ Петров"))
    }

    @Test
    fun `punctuation is not an initial either`() {
        assertEquals("П", initialsOf("Пользователь ."))
    }

    @Test
    fun `a name with nothing drawable in it still fills the circle`() {
        assertEquals("?", initialsOf("ᅠᅠ"))
        assertEquals("?", initialsOf("   "))
    }
}
