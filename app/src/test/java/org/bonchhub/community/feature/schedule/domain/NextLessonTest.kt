package org.bonchhub.community.feature.schedule.domain

import org.bonchhub.community.core.time.studyWeekDates
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.schedule.domain.model.ScheduleDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class NextLessonTest {
    private val monday = LocalDate.of(2026, 2, 9)
    private val tuesday = monday.plusDays(1)

    @Test
    fun `picks the earliest lesson still ahead`() {
        val week = weekOf(
            monday to listOf(lesson("first", monday, 9, 0), lesson("second", monday, 13, 0)),
        )

        val nextId = week.findNextLessonId(LocalDateTime.of(monday, LocalTime.of(10, 0)))

        assertEquals("second", nextId)
    }

    @Test
    fun `looks past the end of the day into the rest of the week`() {
        val week = weekOf(
            monday to listOf(lesson("today", monday, 9, 0)),
            tuesday to listOf(lesson("tomorrow", tuesday, 9, 0)),
        )

        val nextId = week.findNextLessonId(LocalDateTime.of(monday, LocalTime.of(18, 0)))

        assertEquals("tomorrow", nextId)
    }

    @Test
    fun `a lesson that already started is not next`() {
        val week = weekOf(monday to listOf(lesson("running", monday, 9, 0)))

        val nextId = week.findNextLessonId(LocalDateTime.of(monday, LocalTime.of(9, 30)))

        assertNull(nextId)
    }

    @Test
    fun `no highlight on a week the user merely paged to`() {
        val futureMonday = monday.plusWeeks(3)
        val week = weekOf(futureMonday to listOf(lesson("future", futureMonday, 9, 0)))

        val nextId = week.findNextLessonId(LocalDateTime.of(monday, LocalTime.of(8, 0)))

        assertNull(nextId)
    }

    @Test
    fun `lessons published without a time are skipped`() {
        val week = weekOf(
            monday to listOf(
                lesson("timeless", monday, hour = null),
                lesson("timed", monday, 15, 0),
            ),
        )

        val nextId = week.findNextLessonId(LocalDateTime.of(monday, LocalTime.of(8, 0)))

        assertEquals("timed", nextId)
    }

    @Test
    fun `an empty week has nothing to highlight`() {
        assertNull(weekOf().findNextLessonId(LocalDateTime.of(monday, LocalTime.NOON)))
    }

    private fun weekOf(vararg days: Pair<LocalDate, List<Lesson>>): List<ScheduleDay> {
        val byDate = days.toMap()
        return monday.studyWeekDates().map { ScheduleDay(it, byDate[it].orEmpty()) }
    }

    private fun lesson(
        id: String,
        date: LocalDate,
        hour: Int? = null,
        minute: Int = 0,
    ) = Lesson(
        id = id,
        date = date,
        pairNumber = "1",
        startTime = hour?.let { LocalTime.of(it, minute) },
        endTime = hour?.let { LocalTime.of(it + 1, minute) },
        subject = "Сети связи",
        type = LessonType.LECTURE,
        teachers = listOf("Иванов И. И."),
        rooms = listOf("501"),
    )
}
