package org.bonchhub.community.feature.comparison.domain

import androidx.compose.runtime.Immutable
import java.time.LocalTime

@Immutable
sealed interface SlotEntry {
    val key: String

    data class Own(val lessonId: String, val jointGroupIds: List<String>) : SlotEntry {
        override val key: String get() = "own-$lessonId"
    }

    data class GroupPair(val groupId: String, val pair: ComparedPair) : SlotEntry {
        override val key: String get() = "pair-$groupId-${pair.id}"
    }

    data class Free(val groupId: String?) : SlotEntry {
        override val key: String get() = "free-${groupId ?: "own"}"
    }

    data class NotYet(val groupId: String?, val start: LocalTime) : SlotEntry {
        override val key: String get() = "not-yet-${groupId ?: "own"}"
    }

    data class Loading(val groupId: String) : SlotEntry {
        override val key: String get() = "loading-$groupId"
    }

    data class Failed(val groupId: String) : SlotEntry {
        override val key: String get() = "failed-$groupId"
    }
}

@Immutable
data class ComparisonSlot(
    val key: String,
    val span: TimeSpan?,
    val number: String,
    val entries: List<SlotEntry>,
)

@Immutable
data class ComparisonHome(
    val at: LocalTime,
    val includesOwn: Boolean,
    val groupIds: List<String>,
    val isEveryone: Boolean,
)

@Immutable
sealed interface ComparisonSection {
    val key: String

    data class Slot(val slot: ComparisonSlot) : ComparisonSection {
        override val key: String get() = slot.key
    }

    data class Window(val span: TimeSpan) : ComparisonSection {
        override val key: String get() = "window-${span.start}"
    }

    data class Home(val home: ComparisonHome) : ComparisonSection {
        override val key: String get() = "home-${home.at}"
    }
}

@Immutable
data class ComparisonDaySlots(
    val sections: List<ComparisonSection>,
    val summary: ComparisonDaySummary,
) {
    val windows: List<TimeSpan> get() = summary.windows
    val ownIsFree: Boolean get() = summary.ownIsFree
    val isEmptyForEveryone: Boolean get() = summary.isEmptyForEveryone
}

private data class SlotItem(val ownIndex: Int?, val groupId: String?, val pair: ComparedPair, val span: TimeSpan)

private data class Keyed(val at: LocalTime, val order: Int, val section: ComparisonSection)

fun comparisonDaySlots(
    ownId: String,
    own: List<ComparedPair>,
    groups: List<ComparedGroupDay>,
): ComparisonDaySlots {
    val summary = comparisonDaySummary(ownId, own, groups)

    val items = buildList {
        own.forEachIndexed { index, pair -> pair.span?.let { add(SlotItem(index, null, pair, it)) } }
        groups.forEach { group ->
            (group.day as? GroupDay.Loaded)?.pairs?.forEach { pair ->
                pair.span?.let { add(SlotItem(null, group.id, pair, it)) }
            }
        }
    }.sortedBy { it.span.start }

    val clusters = mutableListOf<MutableList<SlotItem>>()
    var clusterEnd: LocalTime? = null
    items.forEach { item ->
        val end = clusterEnd
        if (end != null && item.span.start.isBefore(end)) {
            clusters.last() += item
            clusterEnd = maxOf(end, item.span.end)
        } else {
            clusters += mutableListOf(item)
            clusterEnd = item.span.end
        }
    }

    fun daySpan(pairs: List<ComparedPair>): TimeSpan? {
        val spans = pairs.mapNotNull { it.span }
        if (spans.isEmpty()) return null
        return TimeSpan(spans.minOf { it.start }, spans.maxOf { it.end })
    }
    val knowsEnds = summary.end != null
    fun absence(groupId: String?, day: TimeSpan?, slot: TimeSpan): SlotEntry? = when {
        day == null -> SlotEntry.Free(groupId)
        knowsEnds && !slot.start.isBefore(day.end) -> null
        !slot.end.isAfter(day.start) -> SlotEntry.NotYet(groupId, day.start)
        else -> SlotEntry.Free(groupId)
    }
    val ownDay = daySpan(own)

    val keyed = mutableListOf<Keyed>()

    clusters.forEach { cluster ->
        val span = TimeSpan(cluster.minOf { it.span.start }, cluster.maxOf { it.span.end })
        val ownItems = cluster.filter { it.ownIndex != null }.sortedBy { it.ownIndex }

        val joint = mutableMapOf<Int, MutableList<String>>()
        val groupEntries = mutableListOf<SlotEntry>()
        groups.forEach { group ->
            when (val day = group.day) {
                GroupDay.Loading -> groupEntries += SlotEntry.Loading(group.id)
                GroupDay.Failed -> groupEntries += SlotEntry.Failed(group.id)
                is GroupDay.Loaded -> {
                    var isJoint = false
                    val rest = mutableListOf<ComparedPair>()
                    cluster.filter { it.groupId == group.id }.forEach { item ->
                        val match = ownItems.firstOrNull { isJointPair(item.pair, it.pair) }
                        if (match != null) {
                            val ids = joint.getOrPut(match.ownIndex!!) { mutableListOf() }
                            if (group.id !in ids) ids += group.id
                            isJoint = true
                        } else {
                            rest += item.pair
                        }
                    }
                    if (rest.isNotEmpty()) {
                        rest.forEach { groupEntries += SlotEntry.GroupPair(group.id, it) }
                    } else if (!isJoint) {
                        absence(group.id, daySpan(day.pairs), span)?.let { groupEntries += it }
                    }
                }
            }
        }

        val entries = buildList {
            ownItems.forEach { add(SlotEntry.Own(it.pair.id, joint[it.ownIndex].orEmpty())) }
            if (isEmpty() && !summary.ownIsFree) absence(null, ownDay, span)?.let(::add)
            addAll(groupEntries)
        }

        val number = ownItems.firstOrNull()?.pair?.number?.takeIf { it.isNotEmpty() }
            ?: cluster.firstOrNull { it.pair.number.isNotEmpty() }?.pair?.number
            ?: ""
        keyed += Keyed(
            span.start,
            ORDER_SLOT,
            ComparisonSection.Slot(ComparisonSlot("slot-${span.start}", span, number, entries)),
        )
    }

    var lastStart = LocalTime.MIN
    own.forEach { pair ->
        val start = pair.span?.start
        if (start != null) {
            lastStart = start
        } else {
            keyed += Keyed(
                lastStart,
                ORDER_UNTIMED,
                ComparisonSection.Slot(
                    ComparisonSlot(
                        key = "slot-untimed-${pair.id}",
                        span = null,
                        number = pair.number,
                        entries = listOf(SlotEntry.Own(pair.id, emptyList())),
                    ),
                ),
            )
        }
    }

    summary.windows.forEach { keyed += Keyed(it.start, ORDER_BREAK, ComparisonSection.Window(it)) }

    summary.end?.let { end ->
        end.finishes.groupBy { it.at }.forEach { (at, finishes) ->
            keyed += Keyed(
                at,
                ORDER_BREAK,
                ComparisonSection.Home(
                    ComparisonHome(
                        at = at,
                        includesOwn = finishes.any { it.isOwn },
                        groupIds = finishes.filterNot { it.isOwn }.map { it.id },
                        isEveryone = end.isTogether,
                    ),
                ),
            )
        }
    }

    return ComparisonDaySlots(
        sections = keyed.sortedWith(compareBy<Keyed> { it.at }.thenBy { it.order }).map { it.section },
        summary = summary,
    )
}

private const val ORDER_BREAK = 0
private const val ORDER_SLOT = 1
private const val ORDER_UNTIMED = 2
