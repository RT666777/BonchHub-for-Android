package org.bonchhub.community.core.notifications

import androidx.compose.runtime.Immutable
import java.time.DayOfWeek
import java.time.LocalTime

@Immutable
data class NotificationPreferences(
    val allEnabled: Boolean = true,

    val lessonReminder: Boolean = true,
    val lessonReminderMinutes: Int = 15,
    val scheduleChanges: Boolean = true,

    val cabinetMessages: Boolean = true,
    val newGrades: Boolean = true,
    val attestations: Boolean = true,
    val groupFiles: Boolean = true,
    val electives: Boolean = true,
    val teacherSurvey: Boolean = true,
    val autoAttendance: Boolean = true,

    val messengerMessages: Boolean = true,
    val showMessageText: Boolean = true,

    val reviewReplies: Boolean = true,

    val wallPosts: Boolean = true,

    val wallComments: Boolean = true,

    val groupAnnouncements: Boolean = true,

    val groupHomework: Boolean = true,

    val dating: Boolean = true,

    val socialFollows: Boolean = true,

    val suggestionStatus: Boolean = true,

    val daySummary: Boolean = false,
    val daySummaryTime: LocalTime = LocalTime.of(8, 0),
    val weekSummary: Boolean = false,
    val weekSummaryDay: DayOfWeek = DayOfWeek.SATURDAY,
    val weekSummaryTime: LocalTime = LocalTime.of(18, 0),

    val quietHours: Boolean = false,
    val quietStart: LocalTime = LocalTime.of(22, 0),
    val quietEnd: LocalTime = LocalTime.of(8, 0),
) {
    fun isQuietAt(now: LocalTime): Boolean {
        if (!quietHours) return false
        if (quietStart == quietEnd) return true
        return if (quietStart < quietEnd) {
            now >= quietStart && now < quietEnd
        } else {
            now >= quietStart || now < quietEnd
        }
    }

    companion object {
        val LESSON_REMINDER_CHOICES = listOf(5, 10, 15, 20, 30, 45, 60)
    }
}
