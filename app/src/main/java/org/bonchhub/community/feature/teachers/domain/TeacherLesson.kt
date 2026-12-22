package org.bonchhub.community.feature.teachers.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import java.time.LocalDate
import java.time.LocalTime

@Immutable
data class TeacherLesson(
    val date: LocalDate,
    val pairNumber: String,
    val startTime: LocalTime?,
    val endTime: LocalTime?,
    val subject: String,
    val type: LessonType,
    val groups: List<TeacherLessonGroup>,
) {
    val id: String
        get() = "$date|${startTime?.toString().orEmpty().ifEmpty { pairNumber }}|$subject|$type"

    val cleanSubject: String get() = subject.substringBefore('(').trim().ifEmpty { subject }

    val rooms: List<String> get() = groups.map { it.room }.filter { it.isNotEmpty() }.distinct()

    val hasSplitRooms: Boolean get() = rooms.size > 1
}

@Immutable
data class TeacherLessonGroup(
    val id: Int?,
    val name: String,
    val room: String,
)

fun List<TeacherLesson>.mergeGroupDuplicates(): List<TeacherLesson> = groupBy { it.slotKey() }
    .map { (_, rows) ->
        rows.first().copy(groups = rows.flatMap { it.groups }.distinctGroups().sortedWith(GroupOrder))
    }
    .sortedWith(LessonOrder)

private fun List<TeacherLessonGroup>.distinctGroups(): List<TeacherLessonGroup> =
    distinctBy { it.id ?: it.name.lowercase() }

private fun TeacherLesson.slotKey() = SlotKey(
    date = date,
    slot = startTime?.toString() ?: pairNumber,
    subject = normalizedSubject(cleanSubject),
    type = type,
)

private data class SlotKey(
    val date: LocalDate,
    val slot: String,
    val subject: String,
    val type: LessonType,
)

private fun normalizedSubject(subject: String): String = subject
    .lowercase()
    .replace('ё', 'е')
    .split(' ', '\t', '\n')
    .filter { it.isNotEmpty() }
    .joinToString(" ")

private val LessonOrder: Comparator<TeacherLesson> = compareBy<TeacherLesson> { it.date }
    .thenBy(nullsLast()) { it.startTime }
    .thenBy { it.pairNumber.toIntOrNull() ?: Int.MAX_VALUE }
    .thenBy { it.cleanSubject }

private val GroupOrder: Comparator<TeacherLessonGroup> =
    compareBy<TeacherLessonGroup> { it.name.isEmpty() }
        .thenComparator { left, right -> compareNaturally(left.name, right.name) }
        .thenBy(nullsLast()) { it.id }

internal fun compareNaturally(left: String, right: String): Int {
    var i = 0
    var j = 0
    while (i < left.length && j < right.length) {
        if (left[i].isDigit() && right[j].isDigit()) {
            var endLeft = i
            while (endLeft < left.length && left[endLeft].isDigit()) endLeft++
            var endRight = j
            while (endRight < right.length && right[endRight].isDigit()) endRight++

            val numberLeft = left.substring(i, endLeft).trimStart('0')
            val numberRight = right.substring(j, endRight).trimStart('0')
            if (numberLeft.length != numberRight.length) return numberLeft.length - numberRight.length
            numberLeft.compareTo(numberRight).let { if (it != 0) return it }

            i = endLeft
            j = endRight
        } else {
            left[i].lowercaseChar().compareTo(right[j].lowercaseChar()).let { if (it != 0) return it }
            i++
            j++
        }
    }
    return (left.length - i) - (right.length - j)
}
