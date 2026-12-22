package org.bonchhub.community.feature.schedule.data

import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.parseServerTimestamp
import org.bonchhub.community.core.time.startOfStudyWeek
import org.bonchhub.community.feature.schedule.data.remote.ScheduleChangeResponse
import org.bonchhub.community.feature.schedule.data.remote.ScheduleChangesDto
import org.bonchhub.community.feature.schedule.data.remote.ScheduleChangesRemoteDataSource
import org.bonchhub.community.feature.schedule.domain.formatRooms
import org.bonchhub.community.feature.schedule.domain.model.ChangedLesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.schedule.domain.model.ScheduleChange
import org.bonchhub.community.feature.schedule.domain.model.ScheduleChangeKind
import org.bonchhub.community.feature.schedule.domain.reconcileScheduleChanges
import org.bonchhub.community.feature.schedule.domain.scheduleChangesStillAhead
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

private val CHANGES_FRESHNESS = 15.minutes

private const val WIRE_ADDED = "added"
private const val WIRE_REMOVED = "removed"
private const val WIRE_MODIFIED = "modified"

private val FIELD_SEPARATORS = charArrayOf(';', ',')

@Singleton
class ScheduleChangesRepository @Inject constructor(
    private val remote: ScheduleChangesRemoteDataSource,
    private val seen: ScheduleChangesSeenStore,
    private val clock: AppClock,
    cache: DocumentCache,
) {
    private val section = DocumentSection(
        cache = cache,
        serializer = ScheduleChangesDto.serializer(),
        keyPrefix = "schedule_changes",
        freshness = CHANGES_FRESHNESS,
        fetch = { groupId -> remote.fetchChanges(groupId) },
        toDomain = ScheduleChangesDto::toDomain,
    )

    fun observe(groupId: String): Flow<List<ScheduleChange>?> =
        section.observe(groupId).map { changes ->
            changes?.let { scheduleChangesStillAhead(it, clock.today()) }
        }

    suspend fun peek(groupId: String): List<ScheduleChange>? = section.peek(groupId)

    suspend fun isFresh(groupId: String): Boolean = section.isFresh(groupId)

    suspend fun refresh(groupId: String) = section.refresh(groupId)

    fun observeUnseenCount(groupId: String): Flow<Int> =
        combine(observe(groupId), seen.lastSeen(groupId)) { changes, lastSeen ->
            if (changes == null || lastSeen == null) 0 else changes.count { it.isNewerThan(lastSeen) }
        }.distinctUntilChanged()

    fun lastSeen(groupId: String): Flow<Instant?> = seen.lastSeen(groupId)

    suspend fun markSeen(groupId: String, changes: List<ScheduleChange>) {
        newest(changes)?.let { seen.markSeen(groupId, it) }
    }

    suspend fun markBaseline(groupId: String) {
        seen.markSeenIfUnset(groupId, clock.instant())
    }

    private fun newest(changes: List<ScheduleChange>): Instant? =
        changes.mapNotNull { it.detectedAt }.maxOrNull()
}

private fun ScheduleChange.isNewerThan(instant: Instant): Boolean =
    detectedAt?.isAfter(instant) == true

internal fun ScheduleChangesDto.toDomain(): List<ScheduleChange> =
    reconcileScheduleChanges(changes.map(ScheduleChangeResponse::toDomain))

private fun ScheduleChangeResponse.toDomain() = ScheduleChange(
    id = listOf(
        weekDate, dayIndex, changeType, pairNumber, timeStart,
        oldSubject, oldTeacher, oldRoom, newSubject, newTeacher, newRoom,
    ).joinToString("|") { it?.toString().orEmpty() },
    date = lessonDate(),
    pairNumber = pairNumber.trim(),
    timeStart = timeStart.trim(),
    timeEnd = timeEnd.trim(),
    kind = changeType.toKind(),
    before = lesson(oldSubject, oldTeacher, oldRoom, oldType),
    after = lesson(newSubject, newTeacher, newRoom, newType),
    detectedAt = parseServerTimestamp(detectedAt),
)

private fun ScheduleChangeResponse.lessonDate(): LocalDate? {
    if (dayIndex !in 0..<DAYS_IN_WEEK) return null
    return try {
        LocalDate.parse(weekDate.trim()).startOfStudyWeek().plusDays(dayIndex.toLong())
    } catch (_: DateTimeParseException) {
        null
    }
}

private fun String.toKind(): ScheduleChangeKind = when (trim().lowercase()) {
    WIRE_ADDED -> ScheduleChangeKind.ADDED
    WIRE_REMOVED -> ScheduleChangeKind.REMOVED
    WIRE_MODIFIED -> ScheduleChangeKind.REPLACED
    else -> ScheduleChangeKind.OTHER
}

private fun lesson(
    subject: String?,
    teacher: String?,
    room: String?,
    type: String?,
): ChangedLesson? {
    val fields = listOf(subject, teacher, room, type).map { it?.trim().orEmpty() }
    if (fields.all(String::isEmpty)) return null
    val (cleanSubject, cleanTeacher, rawRoom, rawType) = fields

    return ChangedLesson(
        subject = cleanSubject,
        teacher = cleanTeacher.splitFields().joinToString(", "),
        room = formatRooms(rawRoom.splitFields()),
        type = LessonType.fromRawServerType(rawType),
        rawType = rawType,
    )
}

private fun String.splitFields(): List<String> =
    split(*FIELD_SEPARATORS).map { it.trim() }.filter { it.isNotEmpty() }

private const val DAYS_IN_WEEK = 7
