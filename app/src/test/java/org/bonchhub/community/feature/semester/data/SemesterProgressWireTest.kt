package org.bonchhub.community.feature.semester.data

import org.bonchhub.community.feature.semester.domain.CourseKind
import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class SemesterProgressWireTest {
    private val progress = wirePayload(SemesterProgressDto.serializer(), "semester_progress.json").toDomain()

    @Test
    fun `the term and the coverage arrive as they were sent`() {
        assertEquals("55210", progress.groupId)
        assertEquals(LocalDate.of(2026, 9, 1), progress.term?.startsOn)
        assertEquals(LocalDate.of(2027, 1, 31), progress.term?.endsOn)
        assertTrue(progress.coverage.isComplete)
    }

    @Test
    fun `a moment that does not read is dropped alone and a repeated one is one lesson`() {
        val language = progress.course("Иностранный язык")!!
        assertEquals(
            listOf(LocalDateTime.of(2026, 9, 1, 9, 0), LocalDateTime.of(2026, 9, 8, 9, 0)),
            language.row(CourseKind.PRACTICE)?.occurrences,
        )
        assertEquals(2, progress.course("Базы данных")!!.row(CourseKind.LAB)?.total)
    }

    @Test
    fun `a kind this build does not know is dropped, and a discipline left with nothing goes too`() {
        assertEquals(listOf(CourseKind.PRACTICE), progress.course("Иностранный язык")!!.rows.map { it.kind })
        assertNull(progress.course("Факультатив"))
        assertNull(progress.course("Сети и телекоммуникации"))
        assertEquals(2, progress.courses.size)
    }

    @Test
    fun `dates that do not read cost the calendar, not the count`() {
        val broken = wireJson.decodeFromString(
            SemesterProgressDto.serializer(),
            """
            {"group_id": 1, "term": {"key": "k", "title": "t", "starts_on": "сентябрь", "ends_on": "2027-01-31"},
             "coverage": {"weeks_total": 1, "weeks_known": 1},
             "subjects": [{"key": "x", "title": "Физика", "kinds": [{"kind": "lecture", "occurrences": ["2026-09-01 09:00"]}]}]}
            """.trimIndent(),
        ).toDomain()

        assertNull(broken.term)
        assertEquals(1, broken.course("физика")?.row(CourseKind.LECTURE)?.total)
    }
}
