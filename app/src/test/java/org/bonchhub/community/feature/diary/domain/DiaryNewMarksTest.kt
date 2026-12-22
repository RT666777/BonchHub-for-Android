package org.bonchhub.community.feature.diary.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DiaryNewMarksTest {
    private val monday: LocalDate = LocalDate.of(2026, 3, 9)

    private fun entry(day: Long, subject: String, mark: String) =
        JournalEntry(date = monday.plusDays(day), subject = subject, mark = mark)

    @Test
    fun `first load marks nothing as new`() {
        val entries = listOf(entry(0, "Базы данных", "5"), entry(1, "Базы данных", "4"))

        val subjects = buildDiarySubjects(current = entries, previous = null)

        assertEquals(1, subjects.size)
        assertTrue(subjects.single().badges.none { it.isNew })
    }

    @Test
    fun `a mark absent from the previous snapshot is new`() {
        val previous = listOf(entry(0, "Базы данных", "5"))
        val current = previous + entry(1, "Базы данных", "4")

        val badges = buildDiarySubjects(current, previous).single().badges

        assertEquals(listOf(false, true), badges.map { it.isNew })
    }

    @Test
    fun `a repeated mark is new only beyond the count already seen`() {
        val previous = listOf(entry(0, "Физика", "4"), entry(0, "Физика", "4"))
        val current = previous + entry(0, "Физика", "4")

        val badges = buildDiarySubjects(current, previous).single().badges

        assertEquals(3, badges.size)
        assertEquals(listOf(false, false, true), badges.map { it.isNew })
    }

    @Test
    fun `new marks are numbered across all subjects, not within each`() {
        val previous = listOf(entry(0, "Алгебра", "5"))
        val current = previous + listOf(entry(1, "Алгебра", "4"), entry(1, "Базы данных", "3"))

        val subjects = buildDiarySubjects(current, previous)
        val newIndices = subjects.flatMap { it.badges }.filter { it.isNew }.map { it.newIndex }

        assertEquals(listOf(0, 1), newIndices)
    }

    @Test
    fun `marks that are not new carry no cascade position`() {
        val previous = listOf(entry(0, "Алгебра", "5"))

        val badge = buildDiarySubjects(previous, previous).single().badges.single()

        assertFalse(badge.isNew)
        assertNull(badge.newIndex)
    }

    @Test
    fun `subjects come back in alphabetical order`() {
        val entries = listOf(
            entry(0, "Философия", "5"),
            entry(0, "Архитектура ЭВМ", "4"),
            entry(0, "Базы данных", "3"),
        )

        val names = buildDiarySubjects(entries, previous = null).map { it.name }

        assertEquals(listOf("Архитектура ЭВМ", "Базы данных", "Философия"), names)
    }

    @Test
    fun `an absence is counted separately from a grade`() {
        val entries = listOf(
            entry(0, "Физика", "Н"),
            entry(1, "Физика", "н"),
            entry(2, "Физика", "4"),
        )

        val subject = buildDiarySubjects(entries, previous = null).single()

        assertEquals(2, subject.absences)
        assertEquals(listOf("4"), subject.grades)
        assertEquals(4.0, subject.averageGrade!!, 0.001)
    }

    @Test
    fun `badges are ordered oldest first`() {
        val entries = listOf(entry(5, "Физика", "3"), entry(1, "Физика", "5"))

        val badges = buildDiarySubjects(entries, previous = null).single().badges

        assertEquals(listOf(monday.plusDays(1), monday.plusDays(5)), badges.map { it.date })
    }

    @Test
    fun `every badge carries its position among all marks on the page`() {
        val entries = listOf(
            entry(0, "Алгебра", "5"),
            entry(1, "Алгебра", "4"),
            entry(0, "Базы данных", "3"),
        )

        val order = buildDiarySubjects(entries, previous = null)
            .flatMap { it.badges }
            .map { it.orderIndex }

        assertEquals(listOf(0, 1, 2), order)
    }
}
