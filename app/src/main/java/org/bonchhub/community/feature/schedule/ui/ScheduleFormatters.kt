package org.bonchhub.community.feature.schedule.ui

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val RussianLocale = Locale.forLanguageTag("ru-RU")

private val shortDayFormatter = DateTimeFormatter.ofPattern("EEE", RussianLocale)
private val dayMonthNumericFormatter = DateTimeFormatter.ofPattern("dd.MM", RussianLocale)
private val dayFormatter = DateTimeFormatter.ofPattern("d", RussianLocale)
private val dayMonthFormatter = DateTimeFormatter.ofPattern("d MMMM", RussianLocale)
private val fullDayFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", RussianLocale)
private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", RussianLocale)

fun LocalDate.formatShortDayName(): String =
    format(shortDayFormatter).trimEnd('.').replaceFirstChar { it.uppercase(RussianLocale) }

fun LocalDate.formatDayMonthNumeric(): String = format(dayMonthNumericFormatter)

fun LocalDate.formatFullDay(): String = format(fullDayFormatter)

fun LocalTime.formatTime(): String = format(timeFormatter)

private val dayShortMonthFormatter = DateTimeFormatter.ofPattern("d MMM", RussianLocale)

fun formatWeekRange(start: LocalDate, end: LocalDate): String = if (start.month == end.month) {
    "${start.format(dayFormatter)}–${end.format(dayMonthFormatter)}"
} else {
    "${start.format(dayMonthFormatter)} – ${end.format(dayMonthFormatter)}"
}

fun formatShortWeekRange(start: LocalDate, end: LocalDate): String = if (start.month == end.month) {
    "${start.format(dayFormatter)}–${end.format(dayShortMonthFormatter)}"
} else {
    "${start.format(dayShortMonthFormatter)} – ${end.format(dayShortMonthFormatter)}"
}
