package org.bonchhub.community.feature.notifications.domain

import org.bonchhub.community.core.notifications.NotificationPreferences
import org.bonchhub.community.core.notifications.PushType
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class ReminderPlanTest {
    private val now = LocalDateTime.of(2026, 3, 3, 10, 0)
    private val today: LocalDate = now.toLocalDate()

    private val on = NotificationPreferences(
        lessonReminder = true,
        lessonReminderMinutes = 15,
        daySummary = false,
        weekSummary = false,
    )

    @Test
    fun `a lesson is announced the chosen number of minutes before it starts`() {
        val plan = ReminderPlan.upcoming(
            now = now,
            lessons = listOf(lesson(today, LocalTime.of(13, 0), "Матанализ", room = "501")),
            preferences = on,
        )

        val reminder = plan.single() as PlannedReminder.Lesson
        assertEquals(LocalDateTime.of(2026, 3, 3, 12, 45), reminder.at)
        assertEquals("Матанализ", reminder.subject)
        assertEquals("501", reminder.room)
    }

    @Test
    fun `a lesson already under way is not announced`() {
        val plan = ReminderPlan.upcoming(
            now = now,
            lessons = listOf(
                lesson(today, LocalTime.of(9, 0), "Физика"),
                lesson(today, LocalTime.of(10, 10), "Химия"),
            ),
            preferences = on,
        )

        assertTrue(plan.isEmpty())
    }

    @Test
    fun `a session entry with no time is skipped rather than guessed at`() {
        val plan = ReminderPlan.upcoming(
            now = now,
            lessons = listOf(lesson(today, start = null, subject = "Консультация")),
            preferences = on,
        )

        assertTrue(plan.isEmpty())
    }

    @Test
    fun `the master switch stops everything, including what the server never sees`() {
        val plan = ReminderPlan.upcoming(
            now = now,
            lessons = listOf(lesson(today, LocalTime.of(13, 0), "Матанализ")),
            preferences = on.copy(allEnabled = false, daySummary = true, weekSummary = true),
        )

        assertTrue(plan.isEmpty())
    }

    @Test
    fun `reminders come back soonest first`() {
        val plan = ReminderPlan.upcoming(
            now = now,
            lessons = listOf(
                lesson(today, LocalTime.of(15, 0), "Позже"),
                lesson(today, LocalTime.of(13, 0), "Раньше"),
            ),
            preferences = on,
        )

        assertEquals(
            listOf("Раньше", "Позже"),
            plan.filterIsInstance<PlannedReminder.Lesson>().map { it.subject },
        )
    }

    @Test
    fun `a daily summary lands on the day it describes`() {
        val preferences = on.copy(
            lessonReminder = false,
            daySummary = true,
            daySummaryTime = LocalTime.of(8, 0),
        )

        val plan = ReminderPlan.upcoming(
            now = now,
            lessons = listOf(
                lesson(today, LocalTime.of(9, 0), "Сегодня"),
                lesson(today.plusDays(1), LocalTime.of(9, 0), "Завтра"),
                lesson(today.plusDays(1), LocalTime.of(11, 0), "Тоже завтра"),
            ),
            preferences = preferences,
        )

        val summary = plan.single() as PlannedReminder.Summary
        assertEquals(LocalDateTime.of(2026, 3, 4, 8, 0), summary.at)
        assertEquals(2, summary.lessonCount)
        assertEquals("Завтра", summary.firstSubject)
    }

    @Test
    fun `a summary of an empty day is not sent at all`() {
        val plan = ReminderPlan.upcoming(
            now = now,
            lessons = listOf(lesson(today, LocalTime.of(9, 0), "Сегодня")),
            preferences = on.copy(
                lessonReminder = false,
                daySummary = true,
                daySummaryTime = LocalTime.of(8, 0),
            ),
        )

        assertTrue(plan.isEmpty())
    }

    @Test
    fun `the weekly summary describes the week that starts after it`() {
        val saturday = LocalDateTime.of(2026, 3, 7, 12, 0)
        val nextMonday = LocalDate.of(2026, 3, 9)

        val plan = ReminderPlan.upcoming(
            now = saturday,
            lessons = listOf(
                lesson(saturday.toLocalDate(), LocalTime.of(9, 0), "Уже прошло"),
                lesson(nextMonday, LocalTime.of(9, 0), "Понедельник"),
                lesson(nextMonday.plusDays(2), LocalTime.of(9, 0), "Среда"),
            ),
            preferences = on.copy(
                lessonReminder = false,
                weekSummary = true,
                weekSummaryDay = DayOfWeek.SATURDAY,
                weekSummaryTime = LocalTime.of(18, 0),
            ),
        )

        val summary = plan.single() as PlannedReminder.Summary
        assertEquals(PushType.WEEK_SUMMARY, summary.type)
        assertEquals(LocalDateTime.of(2026, 3, 7, 18, 0), summary.at)
        assertEquals(2, summary.lessonCount)
        assertEquals("Понедельник", summary.firstSubject)
        assertEquals(nextMonday, summary.firstDate)
    }

    @Test
    fun `nothing is planned beyond the horizon`() {
        val plan = ReminderPlan.upcoming(
            now = now,
            lessons = listOf(lesson(today.plusDays(5), LocalTime.of(9, 0), "Далеко")),
            preferences = on,
        )

        assertTrue(plan.isEmpty())
    }

    private fun lesson(
        date: LocalDate,
        start: LocalTime?,
        subject: String = "Предмет",
        room: String? = null,
    ) = Lesson(
        id = "$date-$start-$subject",
        date = date,
        pairNumber = "1",
        startTime = start,
        endTime = start?.plusMinutes(90),
        subject = subject,
        type = LessonType.LECTURE,
        teachers = emptyList(),
        rooms = listOfNotNull(room),
    )
}
