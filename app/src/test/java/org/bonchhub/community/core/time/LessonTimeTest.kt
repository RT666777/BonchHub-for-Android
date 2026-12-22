package org.bonchhub.community.core.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalTime

class LessonTimeTest {
    @Test
    fun `the university's two separators are one time`() {
        assertEquals(LocalTime.of(16, 30), parseLessonTime("16:30"))
        assertEquals(LocalTime.of(16, 30), parseLessonTime("16.30"))
    }

    @Test
    fun `a page that drops the leading zero is the same page`() {
        assertEquals(LocalTime.of(9, 0), parseLessonTime("9:00"))
        assertEquals(LocalTime.of(9, 0), parseLessonTime("9.00"))
    }

    @Test
    fun `the cell is trimmed, including the space the page renders as a gap`() {
        assertEquals(LocalTime.of(13, 0), parseLessonTime(" 13:00 "))
        assertEquals(LocalTime.of(13, 0), parseLessonTime("\u00A013:00\u00A0"))
    }

    @Test
    fun `a lesson published without a slot has no time rather than a wrong one`() {
        assertNull(parseLessonTime(""))
        assertNull(parseLessonTime("   "))
        assertNull(parseLessonTime(null))
    }

    @Test
    fun `a range is refused rather than half-read`() {
        assertNull(parseLessonTime("09:00-10:35"))
        assertNull(parseLessonTime("09.00 - 10.35"))
    }

    @Test
    fun `an hour that is not an hour is no time at all`() {
        assertNull(parseLessonTime("25:00"))
        assertNull(parseLessonTime("09:75"))
        assertNull(parseLessonTime("по расписанию"))
        assertNull(parseLessonTime("1630"))
    }
}
