package org.bonchhub.community.feature.recordbook.data

import org.bonchhub.community.core.lkdirect.LkZachetkaRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class RecordBookFromCabinetTest {
    private fun row(course: Int, semester: Int, name: String, grade: Int?) = LkZachetkaRow(
        course = course, semester = semester, name = name, hours = 72,
        control = if (grade != null) "exam" else "zachet", grade = grade?.toString() ?: "зачтено",
        gradeValue = grade, teachers = listOf("Петров П.П."), date = "2026-01-20",
    )

    @Test
    fun `semesters come newest first, each with its mean rounded as the server rounds it`() {
        val book = recordBookOf(
            listOf(row(1, 1, "А", 5), row(1, 1, "Б", 4), row(1, 1, "В", 4), row(2, 3, "Г", 3), row(1, 2, "Д", null)),
            Instant.parse("2026-11-20T12:00:00Z"),
        )

        assertEquals(listOf(3, 2, 1), book.semesters.map { it.semester })
        assertEquals(4.33, book.semesters.last().averageGrade!!, 0.0)
        assertNull(book.semesters[1].averageGrade)
        assertEquals(4, book.gradedCount)
        assertEquals(4.0, book.averageGrade!!, 0.0)
    }

    @Test
    fun `a teacher's directory id is the server's to know`() {
        val book = recordBookOf(listOf(row(1, 1, "А", 5)), Instant.EPOCH)

        assertNull(book.semesters.single().entries.single().teachers.single().teacherId)
        assertEquals("Петров П.П.", book.semesters.single().entries.single().teachers.single().name)
    }

    @Test
    fun `it reads into the same domain the server's answer does`() {
        val book = recordBookOf(listOf(row(1, 1, "А", 5)), Instant.EPOCH).toDomain()

        assertEquals(5, book.semesters.single().entries.single().gradeValue)
    }
}
