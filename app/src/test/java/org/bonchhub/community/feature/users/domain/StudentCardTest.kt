package org.bonchhub.community.feature.users.domain

import org.bonchhub.community.feature.users.ui.components.code128Modules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudentCardTest {
    @Test
    fun `the number is iOS's FNV-1a of the account id, nine digits`() {
        assertEquals("003950416", studentCardNumber("00000000000000000000000000000001"))
        assertEquals("193294665", studentCardNumber("preview-user-001"))
    }

    @Test
    fun `a short hash is zero-padded rather than printed shorter`() {
        val number = studentCardNumber("a")
        assertEquals("257967366", number)
        assertEquals(9, number?.length)
    }

    @Test
    fun `the id is trimmed and read as UTF-8 bytes`() {
        assertEquals(studentCardNumber("preview-user-001"), studentCardNumber("  preview-user-001  "))
        assertEquals("917077637", studentCardNumber("Пользователь"))
    }

    @Test
    fun `a blank id has no number`() {
        assertNull(studentCardNumber(""))
        assertNull(studentCardNumber("   "))
    }

    @Test
    fun `no role and the registry's no-role name both read as the default`() {
        assertNull(studentCardRole(null))
        assertNull(studentCardRole("  "))
        assertNull(studentCardRole("Пользователь"))
        assertNull(studentCardRole("пользователь"))
    }

    @Test
    fun `a real role is printed as it is named, trimmed`() {
        assertEquals("Разработчик", studentCardRole(" Разработчик "))
        assertEquals("Модератор", studentCardRole("Модератор"))
    }

    @Test
    fun `the card number becomes a Code 128 barcode with a one-module quiet zone`() {
        val modules = checkNotNull(code128Modules("003950416"))
        assertTrue(!modules.first() && !modules.last())
        assertTrue(modules[1] && modules[modules.size - 2])
    }

    @Test
    fun `a value Code 128 cannot carry draws nothing rather than failing`() {
        assertNull(code128Modules("Саша Невский"))
    }
}
