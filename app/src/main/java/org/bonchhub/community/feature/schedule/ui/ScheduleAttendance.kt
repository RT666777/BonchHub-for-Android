package org.bonchhub.community.feature.schedule.ui

import org.bonchhub.community.feature.lesson.domain.AttendanceMark
import org.bonchhub.community.feature.lesson.domain.AvailableAttendance
import org.bonchhub.community.feature.lesson.domain.LessonAttendanceState
import org.bonchhub.community.feature.lesson.domain.lessonAttendanceState
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import java.time.LocalDate

enum class LessonAttendanceBadge {
    OPEN,

    MARKED,

    MARKED_AUTOMATICALLY,
}

internal fun lessonAttendanceBadges(
    lessons: Iterable<Lesson>,
    available: List<AvailableAttendance>?,
    marks: List<AttendanceMark>?,
    today: LocalDate,
): Map<String, LessonAttendanceBadge> = buildMap {
    lessons.forEach { lesson ->
        val badge = lessonAttendanceState(lesson, available, marks, today).badge()
        if (badge != null) put(lesson.id, badge)
    }
}

private fun LessonAttendanceState.badge(): LessonAttendanceBadge? = when (this) {
    is LessonAttendanceState.Open -> LessonAttendanceBadge.OPEN
    is LessonAttendanceState.Marked -> when {
        mark.isAutomatic -> LessonAttendanceBadge.MARKED_AUTOMATICALLY
        else -> LessonAttendanceBadge.MARKED
    }
    LessonAttendanceState.Silent, LessonAttendanceState.Unchecked -> null
}
