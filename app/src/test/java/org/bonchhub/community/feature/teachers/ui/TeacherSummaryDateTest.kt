package org.bonchhub.community.feature.teachers.ui

import org.bonchhub.community.feature.teachers.ui.components.summaryUpdatedDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class TeacherSummaryDateTest {
    private val today = LocalDate.of(2026, 11, 29)

    @Test
    fun `this year's date is said without the year`() {
        assertEquals("12 ноября", summaryUpdatedDate(Instant.parse("2026-11-12T09:00:00Z"), today))
    }

    @Test
    fun `another year's date carries it`() {
        assertEquals("30 декабря 2025", summaryUpdatedDate(Instant.parse("2025-12-30T09:00:00Z"), today))
    }

    @Test
    fun `the day is Moscow's, not the stamp's`() {
        assertEquals("29 ноября", summaryUpdatedDate(Instant.parse("2026-11-28T21:30:00Z"), today))
    }

    @Test
    fun `a paragraph built on new year's night belongs to the new year`() {
        assertEquals(
            "1 января",
            summaryUpdatedDate(Instant.parse("2026-12-31T22:00:00Z"), LocalDate.of(2027, 1, 2)),
        )
    }
}
