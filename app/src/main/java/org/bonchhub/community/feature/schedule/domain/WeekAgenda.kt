package org.bonchhub.community.feature.schedule.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime

@Immutable
data class AgendaEntry(
    val lessons: List<Lesson>,
) {
    init {
        require(lessons.isNotEmpty()) { "an agenda entry holds at least one lesson" }
    }

    val first: Lesson get() = lessons.first()
    val last: Lesson get() = lessons.last()

    val id: String get() = first.id

    val start: LocalTime? get() = first.startTime

    val end: LocalTime? get() = last.endTime
}

@Immutable
data class AgendaDay(
    val date: LocalDate,
    val entries: List<AgendaEntry>,
) {
    val lessonCount: Int get() = entries.sumOf { it.lessons.size }
}

fun agendaEntries(lessons: List<Lesson>): List<AgendaEntry> {
    val groups = mutableListOf<MutableList<Lesson>>()
    lessons.forEach { lesson ->
        val previous = groups.lastOrNull()?.last()
        if (previous != null && lesson.continues(previous)) {
            groups.last().add(lesson)
        } else {
            groups.add(mutableListOf(lesson))
        }
    }
    return groups.map { AgendaEntry(it.toList()) }
}

private fun Lesson.continues(previous: Lesson): Boolean {
    if (subject != previous.subject || type != previous.type || rooms != previous.rooms) return false

    val previousNumber = previous.pairNumber.trim().toIntOrNull()
    val number = pairNumber.trim().toIntOrNull()
    if (previousNumber != null && number != null) return number == previousNumber + 1

    val previousEnd = previous.endsAt ?: return false
    val start = startsAt ?: return false
    val gap = Duration.between(previousEnd, start)
    return !gap.isNegative && gap <= MaxBreakBetweenHalves
}

private val MaxBreakBetweenHalves: Duration = Duration.ofMinutes(45)

fun subjectShortName(subject: String): String {
    val lowered = subject.lowercase()
    CommonNames.firstOrNull { (roots, _) -> roots.all { it in lowered } }?.let { return it.second }
    return subject.substringBefore('(').trim().ifEmpty { subject }
}

private val CommonNames = listOf(
    listOf("физическ", "культур") to "Физкультура",
    listOf("иностранн", "язык") to "Иностранный язык",
)
