package org.bonchhub.community.feature.tasks.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.time.UniversityZone
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

@Immutable
data class TaskDueLabel(val form: Form, val tone: Tone) {
    enum class Tone {
        NORMAL,

        SOON,
        OVERDUE,
    }

    @Immutable
    sealed interface Form {
        data class AllDay(val day: DayLabel?) : Form

        data class Relative(val minutes: Long, val isLesson: Boolean) : Form

        data class At(val day: DayLabel?, val time: LocalTime, val isLesson: Boolean) : Form
    }

    companion object {
        fun of(task: TaskItem, section: TaskSection?, now: Instant, zone: ZoneId = UniversityZone): TaskDueLabel? {
            val moment = task.dueMoment(zone) ?: return null
            val overdue = TaskBuckets.isOverdue(task, now, zone)
            val isLesson = task.lesson != null
            val untilDue = Duration.between(now, moment)
            val tone = when {
                overdue -> Tone.OVERDUE
                !task.due.isAllDay && !untilDue.isNegative && untilDue < SoonWindow -> Tone.SOON
                else -> Tone.NORMAL
            }
            val omitNear = section == TaskSection.Today || section == TaskSection.Tomorrow

            if (task.due.isAllDay) {
                return TaskDueLabel(Form.AllDay(dayLabel(moment, now, zone, omitNear)), tone)
            }
            if (!overdue && !task.isCompleted && untilDue < RelativeWindow) {
                return TaskDueLabel(Form.Relative(minutesUntil(moment, now), isLesson), tone)
            }
            return TaskDueLabel(
                Form.At(
                    day = dayLabel(moment, now, zone, omitNear),
                    time = moment.atZone(zone).toLocalTime().truncatedTo(ChronoUnit.MINUTES),
                    isLesson = isLesson && !overdue,
                ),
                tone,
            )
        }

        fun minutesUntil(moment: Instant, now: Instant): Long {
            val seconds = Duration.between(now, moment).seconds
            return if (seconds <= 0) 0 else (seconds + SECONDS_PER_MINUTE - 1) / SECONDS_PER_MINUTE
        }

        fun dayLabel(moment: Instant, now: Instant, zone: ZoneId = UniversityZone, omitNear: Boolean): DayLabel? {
            val today = now.atZone(zone).toLocalDate()
            val day = moment.atZone(zone).toLocalDate()
            return when (ChronoUnit.DAYS.between(today, day)) {
                0L -> DayLabel.Today.takeUnless { omitNear }
                1L -> DayLabel.Tomorrow.takeUnless { omitNear }
                -1L -> DayLabel.Yesterday
                else -> DayLabel.Date(day, showsYear = day.year != today.year)
            }
        }

        private val SoonWindow = Duration.ofHours(3)
        private val RelativeWindow = Duration.ofHours(6)
        private const val SECONDS_PER_MINUTE = 60L
    }
}

@Immutable
sealed interface DayLabel {
    data object Today : DayLabel
    data object Tomorrow : DayLabel
    data object Yesterday : DayLabel
    data class Date(val date: LocalDate, val showsYear: Boolean) : DayLabel
}
