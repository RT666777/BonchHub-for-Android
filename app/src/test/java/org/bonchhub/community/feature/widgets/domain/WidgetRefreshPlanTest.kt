package org.bonchhub.community.feature.widgets.domain

import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class WidgetRefreshPlanTest {
    private val monday = LocalDate.of(2026, 2, 9)

    @Test
    fun `inside the hour before a pair, the counter ticks`() {
        val lesson = lesson(monday, 10)
        val countdown = lessonCountdown(lesson, monday.at(9, 30))

        assertEquals(
            LessonCountdown.Ticking(monday.at(10, 0), LessonCountdown.Phase.BEFORE),
            countdown,
        )
    }

    @Test
    fun `further off than an hour, the hour itself is the answer`() {
        assertEquals(LessonCountdown.Waiting, lessonCountdown(lesson(monday, 14), monday.at(9, 0)))
    }

    @Test
    fun `during a pair, the counter runs to its end`() {
        val countdown = lessonCountdown(lesson(monday, 10), monday.at(10, 30))

        assertEquals(
            LessonCountdown.Ticking(monday.at(11, 35), LessonCountdown.Phase.DURING),
            countdown,
        )
    }

    @Test
    fun `a pair with no published hour has nothing to count to`() {
        assertEquals(
            LessonCountdown.None,
            lessonCountdown(lesson(monday, hour = null), monday.at(10, 0)),
        )
    }

    @Test
    fun `the refresh is laid for the moment the hour becomes a counter`() {
        val now = monday.at(8, 0)
        val plan = planWidgetDay(now, listOf(lesson(monday, 14)))

        assertEquals(monday.at(13, 0), nextWidgetRefresh(now, plan))
    }

    @Test
    fun `then for the start, and then for the end`() {
        val lessons = listOf(lesson(monday, 14))

        val beforeStart = monday.at(13, 30)
        assertEquals(
            monday.at(14, 0),
            nextWidgetRefresh(beforeStart, planWidgetDay(beforeStart, lessons)),
        )

        val during = monday.at(14, 30)
        assertEquals(
            monday.at(15, 35),
            nextWidgetRefresh(during, planWidgetDay(during, lessons)),
        )
    }

    @Test
    fun `a day with nothing left still wakes at the turn of the day`() {
        val now = monday.at(21, 0)
        val plan = planWidgetDay(now, emptyList())

        assertEquals(monday.plusDays(1).at(0, 1), nextWidgetRefresh(now, plan))
    }

    @Test
    fun `the turn of the day wins over a boundary that is further away`() {
        val now = monday.at(23, 0)
        val plan = planWidgetDay(now, listOf(lesson(monday.plusDays(1), 9)))

        assertEquals(monday.plusDays(1).at(0, 1), nextWidgetRefresh(now, plan))
    }

    @Test
    fun `a checkpoint that has just fired is never laid again`() {
        val now = monday.at(14, 0)
        val next = nextWidgetRefresh(now, planWidgetDay(now, listOf(lesson(monday, 14))))

        assertTrue(next.isAfter(now))
        assertEquals(monday.at(15, 35), next)
    }

    private fun LocalDate.at(hour: Int, minute: Int) = LocalDateTime.of(this, LocalTime.of(hour, minute))

    private fun lesson(date: LocalDate, hour: Int? = null) = Lesson(
        id = "$date-$hour",
        date = date,
        pairNumber = "1",
        startTime = hour?.let { LocalTime.of(it, 0) },
        endTime = hour?.let { LocalTime.of(it + 1, 35) },
        subject = "Сети связи",
        type = LessonType.LECTURE,
        teachers = listOf("Иванов И. И."),
        rooms = listOf("501"),
    )
}
