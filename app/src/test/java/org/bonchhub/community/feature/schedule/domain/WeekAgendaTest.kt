package org.bonchhub.community.feature.schedule.domain

import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class WeekAgendaTest {
    private val day = LocalDate.of(2026, 10, 7)

    @Test
    fun `the same lesson two bells running is one line spanning both`() {
        val first = lesson(number = "1", start = LocalTime.of(9, 0), end = LocalTime.of(10, 35))
        val second = lesson(number = "2", start = LocalTime.of(10, 45), end = LocalTime.of(12, 20))

        val entries = agendaEntries(listOf(first, second))

        assertEquals(1, entries.size)
        assertEquals(listOf(first, second), entries.single().lessons)
        assertEquals(LocalTime.of(9, 0), entries.single().start)
        assertEquals(LocalTime.of(12, 20), entries.single().end)
    }

    @Test
    fun `the same lesson after a gap is two lines`() {
        val entries = agendaEntries(
            listOf(
                lesson(number = "1", start = LocalTime.of(9, 0), end = LocalTime.of(10, 35)),
                lesson(number = "3", start = LocalTime.of(13, 0), end = LocalTime.of(14, 35)),
            ),
        )

        assertEquals(2, entries.size)
    }

    @Test
    fun `another room, type or subject is another lesson`() {
        val base = lesson(number = "1", start = LocalTime.of(9, 0), end = LocalTime.of(10, 35))
        val next = lesson(number = "2", start = LocalTime.of(10, 45), end = LocalTime.of(12, 20))

        assertEquals(2, agendaEntries(listOf(base, next.copy(rooms = listOf("615")))).size)
        assertEquals(2, agendaEntries(listOf(base, next.copy(type = LessonType.PRACTICE))).size)
        assertEquals(2, agendaEntries(listOf(base, next.copy(subject = "Физика"))).size)
    }

    @Test
    fun `without pair numbers the bell is told by a break no longer than lunch`() {
        val first = lesson(number = "", start = LocalTime.of(9, 0), end = LocalTime.of(10, 35))
        val afterBreak = lesson(number = "", start = LocalTime.of(11, 15), end = LocalTime.of(12, 50))
        val afterLunch = lesson(number = "", start = LocalTime.of(11, 25), end = LocalTime.of(13, 0))

        assertEquals(1, agendaEntries(listOf(first, afterBreak)).size)
        assertEquals(2, agendaEntries(listOf(first, afterLunch)).size)
    }

    @Test
    fun `a long official name is said the way students say it`() {
        assertEquals("Физкультура", subjectShortName("Элективные дисциплины по физической культуре и спорту"))
        assertEquals("Иностранный язык", subjectShortName("Иностранный язык (английский)"))
        assertEquals("Базы данных", subjectShortName("Базы данных (доп. глава)"))
        assertEquals("(доп.)", subjectShortName("(доп.)"))
    }

    private fun lesson(number: String, start: LocalTime, end: LocalTime) = Lesson(
        id = "$day-$number-$start",
        date = day,
        pairNumber = number,
        startTime = start,
        endTime = end,
        subject = "Базы данных",
        type = LessonType.LAB,
        teachers = listOf("Иванов И.И."),
        rooms = listOf("513", "пр. Большевиков 22/1"),
    )
}
