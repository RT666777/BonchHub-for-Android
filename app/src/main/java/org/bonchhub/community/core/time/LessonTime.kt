package org.bonchhub.community.core.time

import java.time.LocalTime

fun parseLessonTime(raw: String?): LocalTime? {
    val text = raw?.trim()?.takeIf(String::isNotEmpty) ?: return null
    val match = LessonTimePattern.matchEntire(text) ?: return null
    val (hour, minute) = match.destructured
    return runCatching { LocalTime.of(hour.toInt(), minute.toInt()) }.getOrNull()
}

private val LessonTimePattern = Regex("""(\d{1,2})[.:](\d{2})""")
