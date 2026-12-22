package org.bonchhub.community.feature.tasks.ui

import android.content.res.Resources
import org.bonchhub.community.R
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.tasks.domain.DayLabel
import org.bonchhub.community.feature.tasks.domain.TaskDueLabel
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import org.bonchhub.community.feature.tasks.domain.TaskReminder
import org.bonchhub.community.feature.tasks.domain.TaskSection
import org.bonchhub.community.feature.tasks.domain.lessonTypeOfWire
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object TaskText {
    fun due(resources: Resources, label: TaskDueLabel): String = when (val form = label.form) {
        is TaskDueLabel.Form.AllDay -> form.day?.let { day(resources, it) }
            ?: resources.getString(R.string.tasks_due_all_day)

        is TaskDueLabel.Form.Relative -> {
            val distance = relative(resources, form.minutes)
            if (form.isLesson) resources.getString(R.string.tasks_due_lesson_relative, distance) else distance
        }

        is TaskDueLabel.Form.At -> {
            val time = form.time.format(TimeFormat)
            val moment = form.day?.let { resources.getString(R.string.tasks_due_day_time, day(resources, it), time) } ?: time
            if (form.isLesson) resources.getString(R.string.tasks_due_lesson_at, moment) else moment
        }
    }

    fun relative(resources: Resources, minutes: Long): String {
        if (minutes <= 0) return resources.getString(R.string.tasks_due_now)
        val hours = minutes / MINUTES_PER_HOUR
        val rest = minutes % MINUTES_PER_HOUR
        return when {
            hours == 0L -> resources.getString(R.string.tasks_due_in_minutes, rest)
            rest == 0L -> resources.getString(R.string.tasks_due_in_hours, hours)
            else -> resources.getString(R.string.tasks_due_in_hours_minutes, hours, rest)
        }
    }

    fun day(resources: Resources, label: DayLabel): String = when (label) {
        DayLabel.Today -> resources.getString(R.string.tasks_day_today)
        DayLabel.Tomorrow -> resources.getString(R.string.tasks_day_tomorrow)
        DayLabel.Yesterday -> resources.getString(R.string.tasks_day_yesterday)
        is DayLabel.Date -> date(label.date, label.showsYear)
    }

    fun date(date: LocalDate, showsYear: Boolean = false): String =
        date.format(if (showsYear) DateWithYearFormat else DateFormat)
            .replaceFirstChar { it.titlecase(Russian) }

    fun section(resources: Resources, section: TaskSection, bySubject: Boolean): String = when (section) {
        TaskSection.Overdue -> resources.getString(R.string.tasks_section_overdue)
        TaskSection.Today -> resources.getString(R.string.tasks_section_today)
        TaskSection.Tomorrow -> resources.getString(R.string.tasks_section_tomorrow)
        TaskSection.ThisWeek -> resources.getString(R.string.tasks_section_this_week)
        TaskSection.Later -> resources.getString(R.string.tasks_section_later)
        TaskSection.NoDate -> resources.getString(if (bySubject) R.string.tasks_section_no_lesson else R.string.tasks_section_no_date)
        is TaskSection.Subject -> section.title
        TaskSection.Completed -> resources.getString(R.string.tasks_section_completed)
    }

    fun lessonLine(resources: Resources, link: TaskLessonLink): String =
        resources.getString(R.string.tasks_lesson_line, link.subject, lessonTypeName(resources, lessonTypeOfWire(link.type)))

    fun lessonTypeName(resources: Resources, type: LessonType): String = resources.getString(
        when (type) {
            LessonType.LECTURE -> R.string.lesson_type_lecture
            LessonType.PRACTICE -> R.string.lesson_type_practice
            LessonType.LAB -> R.string.lesson_type_lab
            LessonType.EXAM, LessonType.CREDIT, LessonType.GRADED_CREDIT -> R.string.lesson_type_assessment
            LessonType.CONSULTATION -> R.string.lesson_type_consultation
            LessonType.OTHER -> R.string.lesson_type_other
        },
    )

    fun lessonState(resources: Resources, link: TaskLessonLink): String? = when (link.state) {
        TaskLessonLink.State.OK -> null
        TaskLessonLink.State.MOVED -> resources.getString(R.string.tasks_lesson_moved)
        TaskLessonLink.State.CANCELLED -> resources.getString(R.string.tasks_lesson_cancelled)
    }

    fun reminder(resources: Resources, reminder: TaskReminder, isLesson: Boolean): String = when (reminder) {
        TaskReminder.None -> resources.getString(R.string.tasks_reminder_none)
        TaskReminder.HourBefore -> resources.getString(
            if (isLesson) R.string.tasks_reminder_hour_before_lesson else R.string.tasks_reminder_hour_before,
        )
        TaskReminder.Morning -> resources.getString(R.string.tasks_reminder_morning)
        TaskReminder.EveningBefore -> resources.getString(R.string.tasks_reminder_evening_before)
        is TaskReminder.At -> resources.getString(R.string.tasks_reminder_custom)
    }

    private val Russian = Locale.forLanguageTag("ru-RU")
    private val TimeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val DateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EE, d MMM", Russian)
    private val DateWithYearFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EE, d MMM yyyy", Russian)
    private const val MINUTES_PER_HOUR = 60L
}
