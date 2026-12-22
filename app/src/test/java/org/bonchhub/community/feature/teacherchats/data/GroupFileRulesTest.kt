package org.bonchhub.community.feature.teacherchats.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class GroupFileRulesTest {
    @Test
    fun `the cabinet's dates parse with any of its separators`() {
        val expected = Instant.parse("2026-06-07T09:10:00Z")
        assertEquals(expected, parseCabinetTimestamp("07-06-2026", "12:10"))
        assertEquals(expected, parseCabinetTimestamp("07.06.2026", "12:10"))
        assertEquals(expected, parseCabinetTimestamp("07/06/2026", "12:10"))
    }

    @Test
    fun `a year written first is recognised by its size`() {
        assertEquals(Instant.parse("2026-06-07T09:10:00Z"), parseCabinetTimestamp("2026-06-07", "12:10"))
    }

    @Test
    fun `the time takes its seconds or goes without them`() {
        assertEquals(Instant.parse("2026-06-07T06:05:45Z"), parseCabinetTimestamp("07-06-2026", "09:05:45"))
        assertEquals(Instant.parse("2026-06-07T06:05:00Z"), parseCabinetTimestamp("07-06-2026", "9:05"))
    }

    @Test
    fun `an unreadable time is midnight and an unreadable date is nothing`() {
        assertEquals(Instant.parse("2026-06-06T21:00:00Z"), parseCabinetTimestamp("07-06-2026", "25:00"))
        assertNull(parseCabinetTimestamp("не дата", "12:10"))
        assertNull(parseCabinetTimestamp("32-06-2026", "12:10"))
        assertNull(parseCabinetTimestamp("29-02-2026", ""))
        assertNull(parseCabinetTimestamp("", ""))
    }

    @Test
    fun `links resolve against the cabinet`() {
        assertEquals("https://lk.sut.ru/files/a.pdf", resolveCabinetFileUrl("/files/a.pdf"))
        assertEquals("https://lk.sut.ru/files/a.pdf", resolveCabinetFileUrl("files/a.pdf"))
        assertEquals("https://example.org/a.pdf", resolveCabinetFileUrl("  https://example.org/a.pdf "))
    }

    @Test
    fun `an escaped ampersand and cyrillic survive into a usable link`() {
        assertEquals(
            "https://lk.sut.ru/f?a=1&b=2",
            resolveCabinetFileUrl("https://lk.sut.ru/f?a=1&amp;b=2"),
        )
        assertEquals(
            "https://lk.sut.ru/%D0%BB%D0%B5%D0%BA%D1%86%D0%B8%D1%8F%201.pdf",
            resolveCabinetFileUrl("/лекция 1.pdf"),
        )
    }

    @Test
    fun `a link that is not http is not a file`() {
        assertNull(resolveCabinetFileUrl(""))
        assertNull(resolveCabinetFileUrl("javascript:void(0)"))
        assertNull(resolveCabinetFileUrl("mailto:dean@sut.ru"))
    }

    @Test
    fun `a name cannot walk out of its folder`() {
        assertEquals("_etc_passwd", safeFileName("../etc/passwd"))
        assertEquals("_.._x.pdf", safeFileName("/../x.pdf"))
        assertEquals("x.pdf", safeFileName("..x.pdf"))
        assertEquals("a_b_c.pdf", safeFileName("a\\b:c.pdf"))
    }

    @Test
    fun `an empty name still makes a file`() {
        assertEquals("Файл", safeFileName("   "))
        assertEquals("Файл", safeFileName("..."))
    }

    @Test
    fun `a long name is cut before its extension, which decides the app that opens it`() {
        val name = "Лекция ".repeat(40) + "итог.pptx"
        val safe = safeFileName(name)
        assertTrue(safe.endsWith(".pptx"))
        assertEquals(120, safe.length)
        assertTrue(safe.toByteArray().size <= 255)
    }

    @Test
    fun `a page where a file was expected goes to the browser`() {
        assertTrue(isPageInsteadOfFile("text/html; charset=utf-8", "voprosi.pdf"))
        assertFalse(isPageInsteadOfFile("application/pdf", "voprosi.pdf"))
        assertFalse(isPageInsteadOfFile("application/octet-stream", "voprosi.pdf"))
        assertFalse(isPageInsteadOfFile("text/html", "страница.html"))
    }
}
