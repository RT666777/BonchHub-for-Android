package org.bonchhub.community.feature.schedule.domain

import org.bonchhub.community.feature.schedule.domain.model.ChangedLesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType

private val ROOM_SEPARATORS = charArrayOf(' ', ',', ';', '/')

private val NAME_SEPARATORS = charArrayOf(' ', '.')

private val CELL_SEPARATORS = charArrayOf(';', ',')

private const val TRAILING_PUNCTUATION = ".,;"

internal object ScheduleFieldNormalizer {
    fun subject(value: String?): String = collapsed(value).trim { it in TRAILING_PUNCTUATION }

    fun teacher(value: String?): String =
        collapsed(value).split(*CELL_SEPARATORS)
            .map(::personKey)
            .filter(String::isNotEmpty)
            .distinct()
            .sorted()
            .joinToString(";")

    fun room(value: String?): String =
        collapsed(value).split(*ROOM_SEPARATORS)
            .filter(String::isNotEmpty)
            .distinct()
            .sorted()
            .joinToString(",")

    fun type(lesson: ChangedLesson?): String = when {
        lesson == null -> ""
        lesson.type == LessonType.OTHER -> collapsed(lesson.rawType)
        else -> lesson.type.name
    }

    fun time(value: String?): String = collapsed(value).replace('.', ':')

    private fun personKey(name: String): String {
        val parts = name.split(*NAME_SEPARATORS).filter(String::isNotEmpty)
        val surname = parts.firstOrNull() ?: return ""
        return (listOf(surname) + parts.drop(1).map { it.take(1) }).joinToString("|")
    }

    private fun collapsed(value: String?): String =
        value.orEmpty().lowercase().split(' ', '\t', '\n').filter(String::isNotEmpty).joinToString(" ")
}
