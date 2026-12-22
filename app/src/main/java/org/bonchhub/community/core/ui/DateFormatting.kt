package org.bonchhub.community.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import org.bonchhub.community.core.time.UniversityZone
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val RussianLocale = Locale.forLanguageTag("ru-RU")

private val UpdatedAtFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM, HH:mm", RussianLocale).withZone(UniversityZone)

private val FullDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM yyyy", RussianLocale).withZone(UniversityZone)

private val FullDateWithWeekdayFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", RussianLocale).withZone(UniversityZone)

private val WeekdayAndDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE, d MMMM", RussianLocale).withZone(UniversityZone)

private val ChatTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm", RussianLocale).withZone(UniversityZone)

private val DayMonthFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM", RussianLocale).withZone(UniversityZone)

private val ShortDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM", RussianLocale).withZone(UniversityZone)

private val ShortWeekdayFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE", RussianLocale).withZone(UniversityZone)

@Composable
fun formatUpdatedAt(instant: Instant): String =
    remember(instant) { UpdatedAtFormatter.format(instant) }

fun formatChatTime(instant: Instant): String = ChatTimeFormatter.format(instant)

fun formatDayMonth(date: LocalDate): String = DayMonthFormatter.format(date)

fun formatShortDate(date: LocalDate): String = ShortDateFormatter.format(date)

fun formatFullDate(date: LocalDate): String = FullDateFormatter.format(date)

fun formatDateWithWeekday(date: LocalDate): String = FullDateWithWeekdayFormatter.format(date)

fun formatDayHeading(date: LocalDate): String =
    WeekdayAndDateFormatter.format(date).replaceFirstChar { it.uppercase(RussianLocale) }

fun formatShortWeekday(date: LocalDate): String =
    ShortWeekdayFormatter.format(date).replaceFirstChar { it.uppercase(RussianLocale) }
