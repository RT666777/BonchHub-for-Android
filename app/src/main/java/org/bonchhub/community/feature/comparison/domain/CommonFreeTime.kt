package org.bonchhub.community.feature.comparison.domain

import androidx.compose.runtime.Immutable
import java.time.Duration
import java.time.LocalTime

@Immutable
data class TimeSpan(val start: LocalTime, val end: LocalTime) {
    val isEmpty: Boolean get() = !end.isAfter(start)

    val length: Duration get() = if (isEmpty) Duration.ZERO else Duration.between(start, end)

    fun overlap(other: TimeSpan): Duration {
        val from = maxOf(start, other.start)
        val to = minOf(end, other.end)
        return if (to.isAfter(from)) Duration.between(from, to) else Duration.ZERO
    }
}

data class FreeTimeParticipant(val id: String, val busy: List<TimeSpan>)

@Immutable
data class CommonFreeTime(
    val windows: List<TimeSpan>,
    val allFreeAt: LocalTime?,
    val endByParticipant: Map<String, LocalTime>,
    val lastToFinish: List<String>,
)

val MinimumCommonWindow: Duration = Duration.ofHours(1)

fun commonFreeTime(
    participants: List<FreeTimeParticipant>,
    minimumWindow: Duration = MinimumCommonWindow,
): CommonFreeTime {
    val ends = LinkedHashMap<String, LocalTime>()
    val all = mutableListOf<TimeSpan>()
    val days = participants.map { participant ->
        val busy = participant.busy.filterNot { it.isEmpty }
        all += busy
        if (busy.isEmpty()) {
            null
        } else {
            val end = busy.maxOf { it.end }
            ends[participant.id] = ends[participant.id]?.let { maxOf(it, end) } ?: end
            TimeSpan(busy.minOf { it.start }, end)
        }
    }

    val blocks = merged(all)
    val windows = blocks.zipWithNext { previous, next -> TimeSpan(previous.end, next.start) }
        .filter { gap ->
            gap.length >= minimumWindow &&
                days.all { day -> day != null && !day.start.isAfter(gap.start) && !day.end.isBefore(gap.end) }
        }

    val allFreeAt = blocks.lastOrNull()?.end
    return CommonFreeTime(
        windows = windows,
        allFreeAt = allFreeAt,
        endByParticipant = ends,
        lastToFinish = if (allFreeAt == null) {
            emptyList()
        } else {
            participants.map { it.id }.distinct().filter { ends[it] == allFreeAt }
        },
    )
}

private fun merged(spans: List<TimeSpan>): List<TimeSpan> {
    val blocks = mutableListOf<TimeSpan>()
    spans.sortedBy { it.start }.forEach { span ->
        val last = blocks.lastOrNull()
        if (last != null && !span.start.isAfter(last.end)) {
            blocks[blocks.lastIndex] = TimeSpan(last.start, maxOf(last.end, span.end))
        } else {
            blocks += span
        }
    }
    return blocks
}
