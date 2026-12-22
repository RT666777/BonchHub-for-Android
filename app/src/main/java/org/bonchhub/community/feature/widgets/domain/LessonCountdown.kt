package org.bonchhub.community.feature.widgets.domain

import org.bonchhub.community.feature.schedule.domain.model.Lesson
import java.time.Duration
import java.time.LocalDateTime

sealed interface LessonCountdown {
    data class Ticking(val target: LocalDateTime, val phase: Phase) : LessonCountdown

    data object Waiting : LessonCountdown

    data object None : LessonCountdown

    enum class Phase { BEFORE, DURING }

    companion object {
        val TICK_WINDOW: Duration = Duration.ofHours(1)
    }
}

fun lessonCountdown(lesson: Lesson, now: LocalDateTime): LessonCountdown {
    val start = lesson.startsAt
    val end = lesson.endsAt

    if (end != null && end.isAfter(now) && (start == null || !start.isAfter(now))) {
        return LessonCountdown.Ticking(end, LessonCountdown.Phase.DURING)
    }
    if (start == null || !start.isAfter(now)) return LessonCountdown.None

    return if (Duration.between(now, start) <= LessonCountdown.TICK_WINDOW) {
        LessonCountdown.Ticking(start, LessonCountdown.Phase.BEFORE)
    } else {
        LessonCountdown.Waiting
    }
}
