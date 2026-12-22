package org.bonchhub.community.feature.recordbook.data

import org.bonchhub.community.core.academic.ControlForm
import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RecordBookWireMappingTest {
    private val recordBook = wirePayload(RecordBookDto.serializer(), "record_book.json").toDomain()

    @Test
    fun `an exam grade is an exam`() {
        val entry = recordBook.semesters.first().entries.first()

        assertEquals("Высшая математика", entry.name)
        assertEquals(ControlForm.EXAM, entry.control)
        assertEquals(4, entry.gradeValue)
        assertEquals(LocalDate.of(2026, 6, 26), entry.date)
    }

    @Test
    fun `a credit signed off with a word is a plain credit`() {
        val entry = recordBook.semesters.first().entries[1]

        assertEquals(ControlForm.CREDIT, entry.control)
        assertEquals("зачтено", entry.grade)
        assertNull(entry.gradeValue)
    }

    @Test
    fun `a credit signed off with a number is a graded credit`() {
        val entry = recordBook.semesters.first().entries[3]

        assertEquals("История России", entry.name)
        assertEquals(ControlForm.GRADED_CREDIT, entry.control)
        assertEquals(4, entry.gradeValue)
    }

    @Test
    fun `an open ведомость has no form and no grade`() {
        val entry = recordBook.semesters[1].entries[1]

        assertEquals(ControlForm.UNKNOWN, entry.control)
        assertTrue(entry.isPending)
        assertNull(entry.date)
    }

    @Test
    fun `a teacher the directory could not place keeps their name and loses their link`() {
        val teachers = recordBook.semesters.first().entries[1].teachers

        assertEquals("Лесная Т.С.", teachers.single().name)
        assertNull(teachers.single().teacherId)
    }

    @Test
    fun `two teachers on one row both arrive`() {
        val teachers = recordBook.semesters.first().entries[2].teachers

        assertEquals(listOf("Синицына А.А.", "Солнцева Ю.М."), teachers.map { it.name })
    }

    @Test
    fun `the averages are the server's, not recomputed on the way in`() {
        assertEquals(4.0, recordBook.semesters.first().averageGrade!!, 0.001)
        assertEquals(3.0, recordBook.semesters[1].averageGrade!!, 0.001)
        assertEquals(3.75, recordBook.averageGrade!!, 0.001)
        assertEquals(4, recordBook.gradedCount)
    }

    @Test
    fun `semesters keep the order the server sent, newest first`() {
        assertEquals(listOf(2, 1), recordBook.semesters.map { it.semester })
    }

    @Test
    fun `a semester average the server omitted is worked out rather than dropped`() {
        val dto = wireJson.decodeFromString(
            RecordBookDto.serializer(),
            """
            {"semesters": [{"course": 2, "semester": 1, "entries": [
              {"name": "А", "control": "exam", "grade": "5", "grade_value": 5},
              {"name": "Б", "control": "exam", "grade": "4", "grade_value": 4}
            ]}]}
            """.trimIndent(),
        )

        assertEquals(4.5, dto.toDomain().semesters.single().averageGrade!!, 0.001)
    }
}
