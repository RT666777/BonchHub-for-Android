package org.bonchhub.community.feature.widgets.domain

import org.bonchhub.community.core.time.normalizeToStudyDay
import org.bonchhub.community.core.time.plusStudyDays
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import java.time.LocalDate
import java.time.LocalDateTime

data class WidgetDayPlan(
    val date: LocalDate,
    val lessons: List<Lesson>,
    val next: Lesson?,
) {
    val endedCount: Int
        get() = next?.let { pending -> lessons.indexOfFirst { it.id == pending.id } } ?: lessons.size
}

fun planWidgetDay(now: LocalDateTime, lessons: List<Lesson>): WidgetDayPlan {
    val date = widgetDay(now, lessons)
    val ofDay = lessons.filter { it.date == date }.sortedWith(TimetableOrder)
    return WidgetDayPlan(
        date = date,
        lessons = ofDay,
        next = ofDay.firstOrNull { it.hasNotEndedBy(now) },
    )
}

private fun widgetDay(now: LocalDateTime, lessons: List<Lesson>): LocalDate {
    val today = now.toLocalDate()
    val studyToday = today.normalizeToStudyDay()
    if (studyToday != today) return studyToday

    val todays = lessons.filter { it.date == studyToday }
    val stillGoing = todays.any { it.hasNotEndedBy(now) }
    return if (todays.isNotEmpty() && !stillGoing) studyToday.plusStudyDays(1) else studyToday
}

private fun Lesson.hasNotEndedBy(now: LocalDateTime): Boolean {
    val end = endsAt ?: return true
    return end.isAfter(now)
}

private val TimetableOrder: Comparator<Lesson> =
    compareBy<Lesson> { it.startTime == null }
        .thenBy { it.startTime }
        .thenBy { it.pairNumber.toIntOrNull() ?: Int.MAX_VALUE }
        .thenBy { it.pairNumber }
