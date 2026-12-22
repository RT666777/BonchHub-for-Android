package org.bonchhub.community.feature.widgets.domain

import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class WidgetDayPlanTest {
    private val monday = LocalDate.of(2026, 2, 9)
    private val tuesday = monday.plusDays(1)
    private val saturday = monday.plusDays(5)
    private val sunday = monday.plusDays(6)
    private val nextMonday = monday.plusDays(7)

    @Test
    fun `the day is today while a pair is still ahead`() {
        val plan = planWidgetDay(monday.at(10, 0), listOf(lesson("late", monday, 13)))

        assertEquals(monday, plan.date)
        assertEquals("late", plan.next?.id)
    }

    @Test
    fun `a pair that is running is the one counted down, not the one after it`() {
        val plan = planWidgetDay(
            monday.at(9, 30),
            listOf(lesson("running", monday, 9), lesson("after", monday, 11)),
        )

        assertEquals("running", plan.next?.id)
    }

    @Test
    fun `the day rolls to tomorrow once every pair has ended`() {
        val plan = planWidgetDay(
            monday.at(19, 0),
            listOf(lesson("done", monday, 9), lesson("tomorrow", tuesday, 9)),
        )

        assertEquals(tuesday, plan.date)
        assertEquals("tomorrow", plan.next?.id)
    }

    @Test
    fun `a day the university publishes nothing for stays on screen as an empty day`() {
        val plan = planWidgetDay(monday.at(10, 0), listOf(lesson("tomorrow", tuesday, 9)))

        assertEquals(monday, plan.date)
        assertTrue(plan.lessons.isEmpty())
        assertNull(plan.next)
    }

    @Test
    fun `Sunday shows Monday`() {
        val plan = planWidgetDay(sunday.at(12, 0), listOf(lesson("monday", nextMonday, 9)))

        assertEquals(nextMonday, plan.date)
        assertEquals("monday", plan.next?.id)
    }

    @Test
    fun `a Saturday evening rolls to Monday rather than to an empty Sunday`() {
        val plan = planWidgetDay(
            saturday.at(20, 0),
            listOf(lesson("saturday", saturday, 9), lesson("monday", nextMonday, 9)),
        )

        assertEquals(nextMonday, plan.date)
        assertEquals("monday", plan.next?.id)
    }

    @Test
    fun `a pair with no published time is still on the day and is still ahead`() {
        val plan = planWidgetDay(monday.at(23, 0), listOf(lesson("exam", monday, hour = null)))

        assertEquals(monday, plan.date)
        assertEquals("exam", plan.next?.id)
    }

    @Test
    fun `pairs are ordered by the hour, with the hourless ones after them`() {
        val plan = planWidgetDay(
            monday.at(7, 0),
            listOf(
                lesson("second", monday, 13),
                lesson("undated", monday, hour = null, pairNumber = "7"),
                lesson("first", monday, 9),
            ),
        )

        assertEquals(listOf("first", "second", "undated"), plan.lessons.map { it.id })
    }

    @Test
    fun `nothing cached at all is an empty day rather than a crash`() {
        val plan = planWidgetDay(monday.at(10, 0), emptyList())

        assertEquals(monday, plan.date)
        assertNull(plan.next)
    }

    @Test
    fun `the pairs before the one being counted down are the ones that are over`() {
        val day = listOf(lesson("first", monday, 9), lesson("second", monday, 11), lesson("third", monday, 13))

        assertEquals(0, planWidgetDay(monday.at(8, 0), day).endedCount)
        assertEquals(0, planWidgetDay(monday.at(10, 30), day).endedCount)
        assertEquals(1, planWidgetDay(monday.at(11, 0), day).endedCount)
        assertEquals(2, planWidgetDay(monday.at(14, 0), day).endedCount)
    }

    @Test
    fun `the day it has rolled to has nothing over yet`() {
        val plan = planWidgetDay(
            monday.at(19, 0),
            listOf(lesson("done", monday, 9), lesson("tomorrow", tuesday, 9)),
        )

        assertEquals(0, plan.endedCount)
    }

    private fun LocalDate.at(hour: Int, minute: Int) = LocalDateTime.of(this, LocalTime.of(hour, minute))

    private fun lesson(
        id: String,
        date: LocalDate,
        hour: Int? = null,
        pairNumber: String = "1",
    ) = Lesson(
        id = id,
        date = date,
        pairNumber = pairNumber,
        startTime = hour?.let { LocalTime.of(it, 0) },
        endTime = hour?.let { LocalTime.of(it + 1, 35) },
        subject = "Сети связи (лек)",
        type = LessonType.LECTURE,
        teachers = listOf("Иванов И. И."),
        rooms = listOf("501", "пр. Большевиков 22/2"),
    )
}
