package org.bonchhub.community.feature.schedule.domain.model

import androidx.compose.runtime.Immutable
import java.time.Instant
import java.time.LocalDate

enum class ScheduleChangeKind { ADDED, REMOVED, REPLACED, MOVED, OTHER }

@Immutable
data class ChangedLesson(
    val subject: String,
    val teacher: String,
    val room: String,
    val type: LessonType,
    val rawType: String,
)

enum class LessonField { SUBJECT, TEACHER, ROOM, TYPE }

@Immutable
data class LessonFieldDiff(
    val field: LessonField,
    val before: String,
    val after: String,
)

@Immutable
data class LessonSlot(
    val date: LocalDate?,
    val pairNumber: String,
    val timeStart: String,
)

@Immutable
data class ScheduleChange(
    val id: String,
    val date: LocalDate?,
    val pairNumber: String,
    val timeStart: String,
    val timeEnd: String,
    val kind: ScheduleChangeKind,
    val before: ChangedLesson?,
    val after: ChangedLesson?,
    val detectedAt: Instant?,
    val diffs: List<LessonFieldDiff> = emptyList(),
    val origin: LessonSlot? = null,
) {
    val subject: String get() = (after ?: before)?.subject.orEmpty()

    val type: LessonType get() = (after ?: before)?.type ?: LessonType.OTHER

    val slot: LessonSlot get() = LessonSlot(date, pairNumber, timeStart)

    val subjectChanged: Boolean get() = diffs.any { it.field == LessonField.SUBJECT }

    val timeRange: String
        get() = when {
            timeStart.isBlank() -> timeEnd
            timeEnd.isBlank() -> timeStart
            else -> "$timeStart – $timeEnd"
        }
}

@Immutable
data class ScheduleChangeDay(
    val date: LocalDate?,
    val changes: List<ScheduleChange>,
)
