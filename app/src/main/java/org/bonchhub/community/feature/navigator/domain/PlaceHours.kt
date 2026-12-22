package org.bonchhub.community.feature.navigator.domain

import java.time.DayOfWeek
import java.time.LocalDateTime

data class PlaceHours(val intervals: List<Interval>) {
    data class Interval(
        val kind: Kind,
        val start: Int,
        val end: Int,
        val weekdays: Set<Int>?,
    ) {
        enum class Kind(val key: String) { OPEN("open"), RECEPTION("reception"), BREAK("break") }
    }

    sealed interface Status {
        data class Open(val until: Int) : Status

        data class OnBreak(val until: Int) : Status

        data class Closed(val opensAt: Int?) : Status
    }

    val isEmpty: Boolean get() = intervals.isEmpty()

    val opening: List<Interval> get() = intervals.filter { it.kind == Interval.Kind.OPEN }
    val reception: List<Interval> get() = intervals.filter { it.kind == Interval.Kind.RECEPTION }
    val breaks: List<Interval> get() = intervals.filter { it.kind == Interval.Kind.BREAK }

    val commonWeekdays: Set<Int>?
        get() = opening.mapNotNull(Interval::weekdays).toSet().singleOrNull()

    fun status(now: LocalDateTime): Status? {
        val opening = opening
        if (opening.isEmpty() || opening.any { it.weekdays == null }) return null

        val weekday = now.dayOfWeek.value
        val minute = now.hour * 60 + now.minute

        val today = opening.filter { weekday in it.weekdays.orEmpty() }.sortedBy(Interval::start)
        val current = today.firstOrNull { minute >= it.start && minute < it.end }
        if (current != null) {
            breaks.firstOrNull { minute >= it.start && minute < it.end }?.let {
                return Status.OnBreak(until = it.end)
            }
            val nextBreak = breaks
                .filter { it.start > minute && it.start < current.end }
                .minOfOrNull(Interval::start)
            return Status.Open(until = nextBreak ?: current.end)
        }
        return Status.Closed(opensAt = today.firstOrNull { it.start > minute }?.start)
    }

    companion object {
        val None = PlaceHours(emptyList())

        fun minutesOf(text: String): Int? {
            val parts = text.trim().split(':')
            if (parts.size != 2) return null
            val hours = parts[0].toIntOrNull() ?: return null
            val minutes = parts[1].toIntOrNull() ?: return null
            if (hours !in 0..24 || minutes !in 0..59) return null
            return hours * 60 + minutes
        }

        val EVERY_DAY: Set<Int> = DayOfWeek.entries.map(DayOfWeek::getValue).toSet()
        val WORKDAYS: Set<Int> = (1..5).toSet()
        val WORKDAYS_AND_SATURDAY: Set<Int> = (1..6).toSet()
    }
}
