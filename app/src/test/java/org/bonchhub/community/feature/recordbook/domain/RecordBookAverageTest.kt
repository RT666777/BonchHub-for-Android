package org.bonchhub.community.feature.recordbook.domain

import org.bonchhub.community.core.academic.ControlForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RecordBookAverageTest {
    private fun entry(
        name: String,
        grade: String,
        gradeValue: Int?,
        control: ControlForm = ControlForm.EXAM,
    ) = RecordBookEntry(
        name = name,
        hours = 72,
        control = control,
        grade = grade,
        gradeValue = gradeValue,
        teachers = emptyList(),
        date = LocalDate.of(2026, 1, 15),
    )

    @Test
    fun `the average is taken over the numeric grades`() {
        val entries = listOf(
            entry("Алгебра", "5", 5),
            entry("Физика", "4", 4),
            entry("Химия", "3", 3),
        )

        assertEquals(4.0, entries.averageGrade()!!, 0.001)
    }

    @Test
    fun `a credit does not count as a five`() {
        val entries = listOf(
            entry("Алгебра", "4", 4),
            entry("Физкультура", "зачтено", null, ControlForm.CREDIT),
        )

        assertEquals(4.0, entries.averageGrade()!!, 0.001)
    }

    @Test
    fun `an open ведомость has no grade rather than a bad one`() {
        val open = entry("Базы данных", "", null)

        assertTrue(open.isPending)
        assertNull(listOf(open).averageGrade())
    }

    @Test
    fun `a graded entry is not pending`() {
        assertFalse(entry("Базы данных", "5", 5).isPending)
    }

    @Test
    fun `a term with nothing numeric has no average at all`() {
        val entries = listOf(
            entry("Физкультура", "зачтено", null, ControlForm.CREDIT),
            entry("Философия", "зачтено", null, ControlForm.CREDIT),
        )

        assertNull(entries.averageGrade())
    }

    @Test
    fun `an entry is identified by its subject, date and grade together`() {
        val first = entry("Физика", "2", 2)
        val second = entry("Физика", "4", 4)

        assertTrue(first.id != second.id)
    }
}
