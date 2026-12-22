package org.bonchhub.community.feature.schedule.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import java.time.Duration
import java.time.LocalDateTime

@Immutable
sealed interface LessonPhase {
    val filledFraction: Float

    data object Upcoming : LessonPhase {
        override val filledFraction: Float get() = 0f
    }

    data class Ongoing(val progress: Float, val minutesLeft: Int) : LessonPhase {
        override val filledFraction: Float get() = progress
    }

    data object Finished : LessonPhase {
        override val filledFraction: Float get() = 1f
    }
}

fun lessonPhase(lesson: Lesson, now: LocalDateTime): LessonPhase? {
    val start = lesson.startsAt ?: return null
    val end = lesson.endsAt ?: return null
    if (!end.isAfter(start) || lesson.date != now.toLocalDate()) return null

    return when {
        now.isBefore(start) -> LessonPhase.Upcoming
        !now.isBefore(end) -> LessonPhase.Finished
        else -> {
            val length = Duration.between(start, end).seconds.toFloat()
            val elapsed = Duration.between(start, now).seconds.toFloat()
            val secondsLeft = Duration.between(now, end).seconds
            LessonPhase.Ongoing(
                progress = elapsed / length,
                minutesLeft = ((secondsLeft + SECONDS_PER_MINUTE - 1) / SECONDS_PER_MINUTE)
                    .toInt()
                    .coerceAtLeast(1),
            )
        }
    }
}

fun lessonPhases(lessons: List<Lesson>, now: LocalDateTime): Map<String, LessonPhase> =
    lessons.mapNotNull { lesson -> lessonPhase(lesson, now)?.let { lesson.id to it } }.toMap()

private const val SECONDS_PER_MINUTE = 60L
