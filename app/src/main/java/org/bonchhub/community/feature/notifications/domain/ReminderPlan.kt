package org.bonchhub.community.feature.notifications.domain

import org.bonchhub.community.core.notifications.NotificationPreferences
import org.bonchhub.community.core.notifications.PushType
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

sealed interface PlannedReminder {
    val at: LocalDateTime
    val type: PushType

    data class Lesson(
        override val at: LocalDateTime,
        val subject: String,
        val startTime: LocalTime,
        val room: String?,
    ) : PlannedReminder {
        override val type: PushType get() = PushType.LESSON_REMINDER
    }

    data class Summary(
        override val at: LocalDateTime,
        override val type: PushType,
        val lessonCount: Int,
        val firstSubject: String,
        val firstStart: LocalTime?,
        val firstDate: LocalDate,
    ) : PlannedReminder
}

object ReminderPlan {
    const val HORIZON_DAYS = 2L

    fun upcoming(
        now: LocalDateTime,
        lessons: List<Lesson>,
        preferences: NotificationPreferences,
    ): List<PlannedReminder> {
        if (!preferences.allEnabled) return emptyList()

        val horizon = now.plusDays(HORIZON_DAYS)
        return buildList {
            if (preferences.lessonReminder) {
                addAll(lessonReminders(lessons, preferences.lessonReminderMinutes))
            }
            if (preferences.daySummary) {
                daySummary(now, lessons, preferences)?.let(::add)
            }
            if (preferences.weekSummary) {
                weekSummary(now, lessons, preferences)?.let(::add)
            }
        }
            .filter { it.at > now && it.at <= horizon }
            .sortedBy(PlannedReminder::at)
    }

    private fun lessonReminders(lessons: List<Lesson>, minutesBefore: Int): List<PlannedReminder> =
        lessons.mapNotNull { lesson ->
            val startTime = lesson.startTime ?: return@mapNotNull null
            PlannedReminder.Lesson(
                at = LocalDateTime.of(lesson.date, startTime).minusMinutes(minutesBefore.toLong()),
                subject = lesson.cleanSubject,
                startTime = startTime,
                room = lesson.rooms.firstOrNull()?.takeIf(String::isNotBlank),
            )
        }

    private fun daySummary(
        now: LocalDateTime,
        lessons: List<Lesson>,
        preferences: NotificationPreferences,
    ): PlannedReminder? {
        val today = LocalDateTime.of(now.toLocalDate(), preferences.daySummaryTime)
        val at = if (today > now) today else today.plusDays(1)
        return summaryOf(at, PushType.DAY_SUMMARY, listOf(at.toLocalDate()), lessons)
    }

    private fun weekSummary(
        now: LocalDateTime,
        lessons: List<Lesson>,
        preferences: NotificationPreferences,
    ): PlannedReminder? {
        val todaySlot = LocalDateTime.of(now.toLocalDate(), preferences.weekSummaryTime)
        val at = if (now.dayOfWeek == preferences.weekSummaryDay && todaySlot > now) {
            todaySlot
        } else {
            LocalDateTime.of(
                now.toLocalDate().with(TemporalAdjusters.next(preferences.weekSummaryDay)),
                preferences.weekSummaryTime,
            )
        }
        val nextMonday = at.toLocalDate().with(TemporalAdjusters.next(DayOfWeek.MONDAY))
        return summaryOf(at, PushType.WEEK_SUMMARY, (0..5L).map(nextMonday::plusDays), lessons)
    }

    private fun summaryOf(
        at: LocalDateTime,
        type: PushType,
        days: List<LocalDate>,
        lessons: List<Lesson>,
    ): PlannedReminder? {
        val covered = lessons.filter { it.date in days }
        val first = covered.minWithOrNull(
            compareBy({ it.date }, { it.startTime ?: LocalTime.MAX }),
        ) ?: return null

        return PlannedReminder.Summary(
            at = at,
            type = type,
            lessonCount = covered.size,
            firstSubject = first.cleanSubject,
            firstStart = first.startTime,
            firstDate = first.date,
        )
    }
}
