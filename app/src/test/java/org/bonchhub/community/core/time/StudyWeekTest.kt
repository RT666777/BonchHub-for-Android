package org.bonchhub.community.core.time

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class StudyWeekTest {
    private val monday = LocalDate.of(2026, 2, 9)
    private val saturday = LocalDate.of(2026, 2, 14)
    private val sunday = LocalDate.of(2026, 2, 15)

    @Test
    fun `week starts on Monday`() {
        assertEquals(monday, monday.startOfStudyWeek())
        assertEquals(monday, saturday.startOfStudyWeek())
    }

    @Test
    fun `Sunday belongs to the week that just ended, not the next one`() {
        assertEquals(monday, sunday.startOfStudyWeek())
    }

    @Test
    fun `Sunday resolves forward to Monday as a study day`() {
        assertEquals(monday.plusWeeks(1), sunday.normalizeToStudyDay())
    }

    @Test
    fun `study days keep their own dates`() {
        assertEquals(saturday, saturday.normalizeToStudyDay())
    }

    @Test
    fun `day index runs Monday zero to Saturday five`() {
        assertEquals(0, monday.studyDayIndex())
        assertEquals(5, saturday.studyDayIndex())
    }

    @Test
    fun `Sunday indexes as the following Monday`() {
        assertEquals(0, sunday.studyDayIndex())
    }

    @Test
    fun `adding a study day to Saturday lands on Monday`() {
        assertEquals(monday.plusWeeks(1), saturday.plusStudyDays(1))
    }

    @Test
    fun `subtracting a study day from Monday lands on Saturday`() {
        assertEquals(saturday.minusWeeks(1), monday.plusStudyDays(-1))
    }

    @Test
    fun `six study days are exactly one week`() {
        assertEquals(monday.plusWeeks(1), monday.plusStudyDays(STUDY_DAYS_PER_WEEK))
        assertEquals(monday.minusWeeks(2), monday.plusStudyDays(-2 * STUDY_DAYS_PER_WEEK))
    }

    @Test
    fun `counting study days is the inverse of adding them`() {
        for (days in -20..20) {
            assertEquals(days, monday.studyDaysUntil(monday.plusStudyDays(days)))
        }
    }

    @Test
    fun `counting runs backwards as well as forwards`() {
        assertEquals(5, monday.studyDaysUntil(saturday))
        assertEquals(-5, saturday.studyDaysUntil(monday))
    }

    @Test
    fun `Sunday counts as the Monday it resolves to`() {
        assertEquals(monday.studyDaysUntil(monday.plusWeeks(1)), monday.studyDaysUntil(sunday))
    }

    @Test
    fun `a week is six days and never includes Sunday`() {
        val dates = saturday.studyWeekDates()

        assertEquals(STUDY_DAYS_PER_WEEK, dates.size)
        assertEquals(monday, dates.first())
        assertEquals(saturday, dates.last())
    }
}
