package org.bonchhub.community.core.time

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

val UniversityZone: ZoneId = ZoneId.of("Europe/Moscow")

const val STUDY_DAYS_PER_WEEK = 6

fun LocalDate.startOfStudyWeek(): LocalDate =
    with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

fun LocalDate.normalizeToStudyDay(): LocalDate =
    if (dayOfWeek == DayOfWeek.SUNDAY) plusDays(1) else this

fun LocalDate.studyDayIndex(): Int =
    normalizeToStudyDay().let { it.dayOfWeek.value - 1 }.coerceIn(0, STUDY_DAYS_PER_WEEK - 1)

fun LocalDate.studyWeekDates(): List<LocalDate> {
    val monday = startOfStudyWeek()
    return List(STUDY_DAYS_PER_WEEK) { monday.plusDays(it.toLong()) }
}

fun LocalDate.plusStudyDays(days: Int): LocalDate {
    val from = normalizeToStudyDay()
    val index = from.studyDayIndex() + days
    return from.startOfStudyWeek()
        .plusWeeks(Math.floorDiv(index, STUDY_DAYS_PER_WEEK).toLong())
        .plusDays(Math.floorMod(index, STUDY_DAYS_PER_WEEK).toLong())
}

fun LocalDate.studyDaysUntil(other: LocalDate): Int {
    val from = normalizeToStudyDay()
    val to = other.normalizeToStudyDay()
    val weeks = ChronoUnit.WEEKS.between(from.startOfStudyWeek(), to.startOfStudyWeek()).toInt()
    return weeks * STUDY_DAYS_PER_WEEK + to.studyDayIndex() - from.studyDayIndex()
}
