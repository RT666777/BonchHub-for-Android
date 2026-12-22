package org.bonchhub.community.feature.schedule.domain

import org.bonchhub.community.core.time.startOfStudyWeek
import org.bonchhub.community.feature.schedule.domain.model.ChangedLesson
import org.bonchhub.community.feature.schedule.domain.model.LessonField
import org.bonchhub.community.feature.schedule.domain.model.LessonFieldDiff
import org.bonchhub.community.feature.schedule.domain.model.ScheduleChange
import org.bonchhub.community.feature.schedule.domain.model.ScheduleChangeDay
import org.bonchhub.community.feature.schedule.domain.model.ScheduleChangeKind
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

private const val DAY_WEIGHT = 100

fun reconcileScheduleChanges(changes: List<ScheduleChange>): List<ScheduleChange> {
    val described = changes.mapNotNull { it.described() }
    val (datable, undatable) = described.partition { it.date != null }

    val folded = datable
        .groupBy { it.slotKey() }
        .flatMap { (_, slot) -> slot.foldSlot() }

    return folded.linkMoves() + undatable
}

private fun ScheduleChange.slotKey(): Triple<LocalDate?, String, String> =
    Triple(date, pairNumber, ScheduleFieldNormalizer.time(timeStart))

private fun ScheduleChange.described(): ScheduleChange? {
    if (before == null || after == null) return this

    val diffs = lessonDiffs(before, after)
    if (diffs.isEmpty() && kind == ScheduleChangeKind.REPLACED) return null

    return copy(diffs = diffs)
}

private fun List<ScheduleChange>.foldSlot(): List<ScheduleChange> {
    if (size == 1) return this

    val runs = groupBy { it.detectedAt }.values
        .map { rows -> rows.foldGeneration() ?: return this }
        .sortedWith(compareBy(nullsFirst()) { it.detectedAt })

    return listOfNotNull((runs.singleOrNull() ?: runs.chained())?.described())
}

private fun List<ScheduleChange>.foldGeneration(): ScheduleChange? {
    singleOrNull()?.let { return it }
    if (size != 2) return null

    val departure = singleOrNull { it.kind == ScheduleChangeKind.REMOVED } ?: return null
    val arrival = singleOrNull { it.kind == ScheduleChangeKind.ADDED } ?: return null

    return arrival.copy(
        id = "${departure.id}>${arrival.id}",
        kind = ScheduleChangeKind.REPLACED,
        before = departure.before,
        after = arrival.after,
        timeEnd = arrival.timeEnd.ifBlank { departure.timeEnd },
    )
}

private fun List<ScheduleChange>.chained(): ScheduleChange? {
    val earliest = first()
    val latest = last()
    val before = earliest.before
    val after = latest.after

    val kind = when {
        before == null && after == null -> return null
        before == null -> ScheduleChangeKind.ADDED
        after == null -> ScheduleChangeKind.REMOVED
        else -> ScheduleChangeKind.REPLACED
    }

    return latest.copy(
        id = "${earliest.id}>${latest.id}",
        kind = kind,
        before = before,
        after = after,
    )
}

private fun List<ScheduleChange>.linkMoves(): List<ScheduleChange> {
    val departures = filter { it.kind == ScheduleChangeKind.REMOVED }.sortedBySlot()
    val arrivals = filter { it.kind == ScheduleChangeKind.ADDED }.sortedBySlot()
    if (departures.isEmpty() || arrivals.isEmpty()) return this

    val arrivalsByLesson = arrivals.indices.groupBy { arrivals[it].moveKey() }
    val taken = mutableSetOf<Int>()
    val linked = mutableSetOf<String>()
    val moves = mutableListOf<ScheduleChange>()

    departures.forEach { departure ->
        val match = arrivalsByLesson[departure.moveKey()].orEmpty()
            .filter { it !in taken && arrivals[it].slotKey() != departure.slotKey() }
            .minByOrNull { slotDistance(departure, arrivals[it]) } ?: return@forEach

        taken += match
        linked += departure.id
        linked += arrivals[match].id
        moves += movedFrom(departure, arrivals[match])
    }

    return filterNot { it.id in linked } + moves
}

private fun ScheduleChange.moveKey(): Pair<LocalDate?, String> =
    date?.startOfStudyWeek() to ScheduleFieldNormalizer.subject(subject)

private fun slotDistance(from: ScheduleChange, to: ScheduleChange): Int {
    val days = if (from.date == null || to.date == null) {
        0
    } else {
        abs(ChronoUnit.DAYS.between(from.date, to.date)).toInt()
    }
    val pairs = abs((from.pairNumber.toIntOrNull() ?: 0) - (to.pairNumber.toIntOrNull() ?: 0))
    return days * DAY_WEIGHT + pairs
}

private fun movedFrom(departure: ScheduleChange, arrival: ScheduleChange) = arrival.copy(
    id = "${departure.id}>${arrival.id}",
    kind = ScheduleChangeKind.MOVED,
    before = departure.before,
    after = arrival.after,
    origin = departure.slot,
    diffs = lessonDiffs(departure.before, arrival.after)
        .filterNot { it.field == LessonField.SUBJECT },
    detectedAt = listOfNotNull(departure.detectedAt, arrival.detectedAt).maxOrNull(),
)

internal fun lessonDiffs(before: ChangedLesson?, after: ChangedLesson?): List<LessonFieldDiff> {
    if (before == null || after == null) return emptyList()
    val normalized = ScheduleFieldNormalizer

    return buildList {
        if (normalized.subject(before.subject) != normalized.subject(after.subject)) {
            add(LessonFieldDiff(LessonField.SUBJECT, before.subject, after.subject))
        }
        if (normalized.teacher(before.teacher) != normalized.teacher(after.teacher)) {
            add(LessonFieldDiff(LessonField.TEACHER, before.teacher, after.teacher))
        }
        if (normalized.room(before.room) != normalized.room(after.room)) {
            add(LessonFieldDiff(LessonField.ROOM, before.room, after.room))
        }
        if (normalized.type(before) != normalized.type(after)) {
            add(LessonFieldDiff(LessonField.TYPE, before.rawType, after.rawType))
        }
    }
}

fun scheduleChangesStillAhead(changes: List<ScheduleChange>, today: LocalDate): List<ScheduleChange> =
    changes.filter { change -> change.date?.isBefore(today) != true }

fun groupScheduleChanges(changes: List<ScheduleChange>, today: LocalDate): List<ScheduleChangeDay> {
    val byDay = changes.groupBy { it.date }

    val upcoming = byDay.keys.filterNotNull().filter { !it.isBefore(today) }.sorted()
    val past = byDay.keys.filterNotNull().filter { it.isBefore(today) }.sortedDescending()
    val undated = if (byDay.containsKey(null)) listOf(null) else emptyList()

    return (upcoming + past + undated).map { date ->
        ScheduleChangeDay(date = date, changes = byDay.getValue(date).sortedBySlot())
    }
}

private fun List<ScheduleChange>.sortedBySlot(): List<ScheduleChange> =
    sortedWith(
        compareBy(
            { it.date },
            { it.pairNumber.toIntOrNull() ?: Int.MAX_VALUE },
            { it.timeStart },
            { it.subject },
        ),
    )
