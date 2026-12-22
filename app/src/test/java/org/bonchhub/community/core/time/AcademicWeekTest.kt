package org.bonchhub.community.core.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AcademicWeekTest {
    private val samples = listOf(
        "22.08.2022" to 0, "29.08.2022" to 1, "05.09.2022" to 2,
        "30.01.2023" to 23, "06.02.2023" to 1,
        "28.08.2023" to 0, "04.09.2023" to 1, "29.01.2024" to 22,
        "05.02.2024" to 23, "12.02.2024" to 1,
        "26.08.2024" to 0, "02.09.2024" to 1, "03.02.2025" to 23,
        "10.02.2025" to 1, "17.02.2025" to 2,
        "01.09.2025" to 1, "05.01.2026" to 19, "26.01.2026" to 22,
        "02.02.2026" to 23, "09.02.2026" to 1, "01.06.2026" to 17,
        "29.06.2026" to 21, "06.07.2026" to 22, "10.08.2026" to 27,
        "17.08.2026" to 28, "24.08.2026" to 0,
        "31.08.2026" to 1, "12.10.2026" to 7, "28.12.2026" to 18,
        "04.01.2027" to 19, "25.01.2027" to 22, "01.02.2027" to 23,
        "08.02.2027" to 1,
        "30.08.2027" to 1, "06.09.2027" to 2, "31.01.2028" to 23,
        "07.02.2028" to 1, "14.02.2028" to 2,
        "28.08.2028" to 0, "04.09.2028" to 1,
    )

    @Test
    fun `every day of a week has the number the university prints over it`() {
        for ((monday, expected) in samples) {
            for (offset in 0L..6L) {
                val day = date(monday).plusDays(offset)
                assertEquals("$monday +$offset", expected, AcademicWeek.containing(day)?.number ?: 0)
            }
        }
    }

    @Test
    fun `the summer week before autumn has no number`() {
        assertNull(AcademicWeek.containing(date("26.08.2026")))
    }

    @Test
    fun `autumn starts on the Monday nearest the first of September`() {
        assertEquals(date("04.09.2023"), AcademicWeek.autumnStart(2023))
        assertEquals(date("31.08.2026"), AcademicWeek.autumnStart(2026))
    }

    @Test
    fun `parity is the parity of the number`() {
        assertFalse(AcademicWeek.containing(date("12.10.2026"))!!.isEven)
        assertTrue(AcademicWeek.containing(date("28.12.2026"))!!.isEven)
    }

    @Test
    fun `the 23rd week is still autumn and the next one is the first of spring`() {
        assertEquals(AcademicWeek(23, AcademicWeek.Term.AUTUMN), AcademicWeek.containing(date("01.02.2027")))
        assertEquals(AcademicWeek(1, AcademicWeek.Term.SPRING), AcademicWeek.containing(date("08.02.2027")))
    }

    private fun date(text: String): LocalDate {
        val (day, month, year) = text.split(".").map(String::toInt)
        return LocalDate.of(year, month, day)
    }
}
