package org.bonchhub.community.feature.lesson.data

import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.feature.lesson.domain.AttendanceMark
import org.bonchhub.community.feature.lesson.domain.AvailableAttendance
import org.bonchhub.community.feature.lesson.domain.isAutomaticMarkType
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

private val AVAILABLE_FRESHNESS = 2.minutes

private val MARKS_FRESHNESS = 15.minutes

@Singleton
class AttendanceRepository @Inject constructor(
    private val remote: LessonRemoteDataSource,
    private val cache: DocumentCache,
) {
    val availableSection = DocumentSection(
        cache = cache,
        serializer = AvailableAttendanceDto.serializer(),
        keyPrefix = "attendance_available",
        freshness = AVAILABLE_FRESHNESS,
        fetch = { userId -> remote.fetchAvailableAttendance(userId) },
        toDomain = AvailableAttendanceDto::toDomain,
    )

    fun marksSection(weekStart: LocalDate) = DocumentSection(
        cache = cache,
        serializer = AttendanceMarksDto.serializer(),
        keyPrefix = "attendance_marks:$weekStart",
        freshness = MARKS_FRESHNESS,
        fetch = { userId -> remote.fetchAttendanceMarks(userId, weekStart) },
        toDomain = AttendanceMarksDto::toDomain,
    )

    suspend fun mark(
        userId: String,
        attendance: AvailableAttendance,
        subject: String,
        time: String,
        weekStart: LocalDate,
    ): MarkResult {
        val response = remote.markAttendance(
            userId = userId,
            raspId = attendance.raspId,
            weekId = attendance.weekId,
            subject = subject,
            time = time,
        )
        if (!response.success) return MarkResult.Refused(response.message.trim().ifEmpty { null })

        marksSection(weekStart).refresh(userId)
        availableSection.refresh(userId)
        return MarkResult.Marked
    }
}

sealed interface MarkResult {
    data object Marked : MarkResult
    data class Refused(val message: String?) : MarkResult
}

internal fun AvailableAttendanceDto.toDomain(): List<AvailableAttendance> = lessons
    .filter { it.raspId.isNotBlank() && it.weekId.isNotBlank() }
    .map {
        AvailableAttendance(
            raspId = it.raspId,
            weekId = it.weekId,
            subject = it.subject,
            time = it.time,
            type = it.type?.takeIf { type -> type.isNotBlank() },
        )
    }

internal fun AttendanceMarksDto.toDomain(): List<AttendanceMark> = marks.map { mark ->
    AttendanceMark(
        raspId = mark.raspId,
        weekId = mark.weekId,
        subject = mark.subject.orEmpty(),
        lessonTime = mark.lessonTime.orEmpty(),
        lessonDate = mark.lessonDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        isAutomatic = isAutomaticMarkType(mark.markType),
        markedAt = mark.markedAt?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() },
    )
}
