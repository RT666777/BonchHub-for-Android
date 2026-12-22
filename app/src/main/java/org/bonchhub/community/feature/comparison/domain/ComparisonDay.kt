package org.bonchhub.community.feature.comparison.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.feature.schedule.domain.formatRooms
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import java.time.Duration
import java.time.LocalTime

@Immutable
data class ComparedPair(
    val id: String,
    val start: LocalTime?,
    val end: LocalTime?,
    val subject: String,
    val room: String,
    val number: String = "",
) {
    val span: TimeSpan?
        get() {
            val from = start ?: return null
            val to = end ?: return null
            return TimeSpan(from, to).takeUnless { it.isEmpty }
        }
}

fun Lesson.toComparedPair(): ComparedPair = ComparedPair(
    id = id,
    start = startTime,
    end = endTime,
    subject = subject,
    room = formatRooms(rooms),
    number = pairNumber,
)

@Immutable
sealed interface GroupDay {
    data object Loading : GroupDay

    data object Failed : GroupDay

    data class Loaded(val pairs: List<ComparedPair>) : GroupDay
}

@Immutable
data class ComparedGroupDay(
    val id: String,
    val name: String,
    val day: GroupDay,
)

@Immutable
data class ComparisonFinish(
    val id: String,
    val at: LocalTime,
    val isOwn: Boolean,
)

@Immutable
data class ComparisonEnd(
    val at: LocalTime,
    val finishes: List<ComparisonFinish>,
    val idleGroupIds: List<String>,
) {
    val isTogether: Boolean
        get() = finishes.size > 1 &&
            finishes.any { it.isOwn } &&
            finishes.map { it.at }.distinct().size == 1 &&
            idleGroupIds.isEmpty()
}

@Immutable
data class ComparisonDaySummary(
    val windows: List<TimeSpan>,
    val end: ComparisonEnd?,
    val ownIsFree: Boolean,
    val isEmptyForEveryone: Boolean,
)

fun comparisonDaySummary(
    ownId: String,
    own: List<ComparedPair>,
    groups: List<ComparedGroupDay>,
    minimumWindow: Duration = MinimumCommonWindow,
): ComparisonDaySummary {
    val isLoading = groups.any { it.day == GroupDay.Loading }
    val othersHavePairs = groups.any { (it.day as? GroupDay.Loaded)?.pairs?.isNotEmpty() == true }
    val hasFailed = groups.any { it.day == GroupDay.Failed }

    var windows = emptyList<TimeSpan>()
    var end: ComparisonEnd? = null
    if (!isLoading) {
        val participants = buildList {
            add(FreeTimeParticipant(ownId, own.mapNotNull { it.span }))
            groups.forEach { group ->
                (group.day as? GroupDay.Loaded)?.let { loaded ->
                    add(FreeTimeParticipant(group.id, loaded.pairs.mapNotNull { it.span }))
                }
            }
        }
        if (participants.size > 1) {
            val time = commonFreeTime(participants, minimumWindow)
            windows = time.windows
            time.allFreeAt?.let { at ->
                val finishes = buildList {
                    time.endByParticipant[ownId]?.let { add(ComparisonFinish(ownId, it, isOwn = true)) }
                    groups.filter { it.day is GroupDay.Loaded }.forEach { group ->
                        time.endByParticipant[group.id]?.let { add(ComparisonFinish(group.id, it, isOwn = false)) }
                    }
                }
                val idle = groups
                    .filter { it.day is GroupDay.Loaded && it.id !in time.endByParticipant }
                    .map { it.id }
                end = ComparisonEnd(at, finishes, idle)
            }
        }
    }

    return ComparisonDaySummary(
        windows = windows,
        end = end,
        ownIsFree = own.isEmpty(),
        isEmptyForEveryone = own.isEmpty() && !othersHavePairs && !isLoading && !hasFailed,
    )
}

fun isJointPair(pair: ComparedPair, own: ComparedPair): Boolean =
    normalizedSubject(pair.subject) == normalizedSubject(own.subject) &&
        pair.start == own.start &&
        (pair.room.isEmpty() || own.room.isEmpty() || normalizedRoom(pair.room) == normalizedRoom(own.room))

fun cleanSubjectName(subject: String): String = subject.substringBefore('(').trim().ifEmpty { subject }

private fun normalizedSubject(subject: String): String = cleanSubjectName(subject).lowercase()

private fun normalizedRoom(room: String): Set<String> =
    room.lowercase().split(';').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

@Immutable
data class ConcurrentGroup(
    val groupId: String,
    val groupName: String,
    val state: ConcurrentState,
)

@Immutable
sealed interface ConcurrentState {
    data object Loading : ConcurrentState
    data object Failed : ConcurrentState
    data object Free : ConcurrentState
    data class Pairs(val pairs: List<ConcurrentPair>) : ConcurrentState
}

@Immutable
data class ConcurrentPair(
    val id: String,
    val subject: String,
    val room: String,
    val span: TimeSpan,
    val isJoint: Boolean,
)

fun concurrentWith(group: ComparedGroupDay, own: ComparedPair): ConcurrentGroup {
    val state = when (val day = group.day) {
        GroupDay.Loading -> ConcurrentState.Loading
        GroupDay.Failed -> ConcurrentState.Failed
        is GroupDay.Loaded -> {
            val ownSpan = own.span
            val overlapping = day.pairs.mapNotNull { pair ->
                val span = pair.span ?: return@mapNotNull null
                if (ownSpan == null || span.overlap(ownSpan).isZero) return@mapNotNull null
                ConcurrentPair(
                    id = pair.id,
                    subject = cleanSubjectName(pair.subject),
                    room = pair.room,
                    span = span,
                    isJoint = isJointPair(pair, own),
                )
            }
            if (overlapping.isEmpty()) ConcurrentState.Free else ConcurrentState.Pairs(overlapping)
        }
    }
    return ConcurrentGroup(group.id, group.name, state)
}
