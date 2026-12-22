package org.bonchhub.community.feature.lesson.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Immutable
data class AvailableAttendance(
    val raspId: String,
    val weekId: String,
    val subject: String,
    val time: String,
    val type: String?,
)

@Immutable
data class AttendanceMark(
    val raspId: String,
    val weekId: String,
    val subject: String,
    val lessonTime: String,
    val lessonDate: LocalDate?,
    val isAutomatic: Boolean,
    val markedAt: LocalDateTime?,
)

@Immutable
sealed interface LessonAttendanceState {
    data object Silent : LessonAttendanceState

    data object Unchecked : LessonAttendanceState

    data class Open(val attendance: AvailableAttendance) : LessonAttendanceState

    data class Marked(val mark: AttendanceMark) : LessonAttendanceState
}

fun lessonAttendanceState(
    lesson: Lesson,
    available: List<AvailableAttendance>?,
    marks: List<AttendanceMark>?,
    today: LocalDate,
): LessonAttendanceState {
    marks?.let { attendanceMarkFor(lesson, it) }?.let { return LessonAttendanceState.Marked(it) }
    if (lesson.date != today) return LessonAttendanceState.Silent
    if (available == null) return LessonAttendanceState.Unchecked
    return availableAttendanceFor(lesson, available)
        ?.let(LessonAttendanceState::Open)
        ?: LessonAttendanceState.Silent
}

internal fun availableAttendanceFor(
    lesson: Lesson,
    available: List<AvailableAttendance>,
): AvailableAttendance? {
    val slot = lesson.attendanceTimeSlot() ?: return null
    val subject = normalizeAttendanceSubject(lesson.subject)
    if (subject.isEmpty()) return null

    return available.firstOrNull { candidate ->
        normalizeAttendanceTime(candidate.time).contains(slot) &&
            normalizeAttendanceSubject(candidate.subject).overlaps(subject)
    }
}

internal fun attendanceMarkFor(lesson: Lesson, marks: List<AttendanceMark>): AttendanceMark? {
    val slot = lesson.attendanceTimeSlot() ?: return null
    val subject = normalizeAttendanceSubject(lesson.subject)
    if (subject.isEmpty()) return null

    return marks
        .mapNotNull { mark ->
            if (mark.lessonDate != lesson.date) return@mapNotNull null
            if (normalizeAttendanceTime(mark.lessonTime) != slot) return@mapNotNull null

            val markSubject = normalizeAttendanceSubject(mark.subject)
            val score = when {
                markSubject == subject -> EXACT_SUBJECT
                markSubject.overlaps(subject) -> PARTIAL_SUBJECT
                else -> return@mapNotNull null
            }
            mark to score
        }
        .maxWithOrNull(
            compareBy<Pair<AttendanceMark, Int>> { (_, score) -> score }
                .thenBy { (mark, _) -> mark.markedAt ?: LocalDateTime.MIN },
        )
        ?.first
}

private fun Lesson.attendanceTimeSlot(): String? {
    val start = startTime ?: return null
    val end = endTime ?: return null
    return "${start.format(SlotFormat)}-${end.format(SlotFormat)}"
}

internal fun normalizeAttendanceTime(value: String): String {
    val compact = value.replace(" ", "").replace('\u2013', '-').replace('\u2014', '-')
    val (startHour, startMinute, endHour, endMinute) =
        SlotPattern.find(compact)?.destructured ?: return compact
    return "${startHour.padStart(2, '0')}:$startMinute-${endHour.padStart(2, '0')}:$endMinute"
}

internal fun normalizeAttendanceSubject(value: String): String = value
    .substringBefore('(')
    .lowercase()
    .replace('ё', 'е')
    .filter { it.isLetterOrDigit() }

private fun String.overlaps(other: String): Boolean =
    isNotEmpty() && other.isNotEmpty() && (contains(other) || other.contains(this))

internal fun isAutomaticMarkType(markType: String): Boolean =
    markType.trim().lowercase().startsWith("auto")

private const val EXACT_SUBJECT = 3
private const val PARTIAL_SUBJECT = 2

private val SlotFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val SlotPattern = Regex("""(\d{1,2})[:.](\d{2})-(\d{1,2})[:.](\d{2})""")
