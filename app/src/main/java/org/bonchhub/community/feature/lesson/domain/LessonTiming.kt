package org.bonchhub.community.feature.lesson.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import java.time.Duration
import java.time.LocalDateTime

@Immutable
sealed interface LessonTiming {
    data object Unknown : LessonTiming

    data object Ended : LessonTiming

    data object Running : LessonTiming

    data class StartsIn(val minutes: Long) : LessonTiming

    data object Upcoming : LessonTiming
}

fun lessonTiming(lesson: Lesson, now: LocalDateTime): LessonTiming {
    val start = lesson.startsAt ?: return LessonTiming.Unknown
    val end = lesson.endsAt ?: return LessonTiming.Unknown

    return when {
        !now.isBefore(end) -> LessonTiming.Ended
        !now.isBefore(start) -> LessonTiming.Running
        else -> {
            val minutes = Duration.between(now, start).toMinutes()
            if (minutes < SOON_MINUTES) LessonTiming.StartsIn(minutes + 1) else LessonTiming.Upcoming
        }
    }
}

private const val SOON_MINUTES = 60L
