package org.bonchhub.community.feature.widgets.domain

import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class WidgetAttendanceTest {
    private val monday = LocalDate.of(2026, 2, 9)

    @Test
    fun `inside the hour before a pair, the open button is worth asking about`() {
        val now = monday.at(9, 30)

        assertTrue(widgetNeedsOpenAttendance(now, planWidgetDay(now, listOf(lesson(monday, 10)))))
    }

    @Test
    fun `during a pair too, which is when the cabinet actually opens it`() {
        val now = monday.at(10, 30)

        assertTrue(widgetNeedsOpenAttendance(now, planWidgetDay(now, listOf(lesson(monday, 10)))))
    }

    @Test
    fun `further off than an hour it is not`() {
        val now = monday.at(8, 0)

        assertFalse(widgetNeedsOpenAttendance(now, planWidgetDay(now, listOf(lesson(monday, 14)))))
    }

    @Test
    fun `the evening's roll to tomorrow asks nothing`() {
        val now = monday.at(20, 0)
        val plan = planWidgetDay(now, listOf(lesson(monday, 9), lesson(monday.plusDays(1), 9)))

        assertFalse(widgetNeedsOpenAttendance(now, plan))
    }

    @Test
    fun `a free day asks nothing`() {
        val now = monday.at(12, 0)

        assertFalse(widgetNeedsOpenAttendance(now, planWidgetDay(now, emptyList())))
    }

    @Test
    fun `a pair the university published with no hour asks nothing`() {
        val now = monday.at(12, 0)
        val plan = planWidgetDay(now, listOf(lesson(monday, hour = null)))

        assertFalse(widgetNeedsOpenAttendance(now, plan))
    }

    private fun LocalDate.at(hour: Int, minute: Int) =
        LocalDateTime.of(this, LocalTime.of(hour, minute))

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
