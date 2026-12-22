package org.bonchhub.community.feature.schedule.domain

import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class LessonMergingTest {
    @Test
    fun `folds a lab split across subgroups into one card`() {
        val merged = listOf(
            lesson(id = "a", teachers = listOf("Иванов И. И."), rooms = listOf("501")),
            lesson(id = "b", teachers = listOf("Петров П. П."), rooms = listOf("502")),
        ).mergeSubgroupDuplicates()

        assertEquals(1, merged.size)
        assertEquals(listOf("Иванов И. И.", "Петров П. П."), merged.single().teachers)
        assertEquals(listOf("501", "502"), merged.single().rooms)
    }

    @Test
    fun `keeps the id of the first row so list keys stay stable`() {
        val merged = listOf(
            lesson(id = "a", teachers = listOf("Иванов И. И.")),
            lesson(id = "b", teachers = listOf("Петров П. П.")),
        ).mergeSubgroupDuplicates()

        assertEquals("a", merged.single().id)
    }

    @Test
    fun `does not merge different pairs at the same time`() {
        val merged = listOf(
            lesson(id = "a", subject = "Базы данных"),
            lesson(id = "b", subject = "Философия"),
        ).mergeSubgroupDuplicates()

        assertEquals(2, merged.size)
    }

    @Test
    fun `does not merge the same subject on different days`() {
        val merged = listOf(
            lesson(id = "a", date = LocalDate.of(2026, 2, 9)),
            lesson(id = "b", date = LocalDate.of(2026, 2, 10)),
        ).mergeSubgroupDuplicates()

        assertEquals(2, merged.size)
    }

    @Test
    fun `matches on the subject without its type suffix`() {
        val merged = listOf(
            lesson(id = "a", subject = "Сети связи (лаб)", teachers = listOf("Иванов И. И.")),
            lesson(id = "b", subject = "Сети связи (лаб. работа)", teachers = listOf("Петров П. П.")),
        ).mergeSubgroupDuplicates()

        assertEquals(1, merged.size)
    }

    @Test
    fun `drops duplicate teachers rather than repeating them`() {
        val merged = listOf(
            lesson(id = "a", teachers = listOf("Иванов И. И."), rooms = listOf("501")),
            lesson(id = "b", teachers = listOf("Иванов И. И."), rooms = listOf("502")),
        ).mergeSubgroupDuplicates()

        assertEquals(listOf("Иванов И. И."), merged.single().teachers)
    }

    private fun lesson(
        id: String,
        date: LocalDate = LocalDate.of(2026, 2, 9),
        subject: String = "Сети связи",
        teachers: List<String> = listOf("Иванов И. И."),
        rooms: List<String> = listOf("501"),
    ) = Lesson(
        id = id,
        date = date,
        pairNumber = "2",
        startTime = LocalTime.of(10, 45),
        endTime = LocalTime.of(12, 20),
        subject = subject,
        type = LessonType.LAB,
        teachers = teachers,
        rooms = rooms,
    )
}
