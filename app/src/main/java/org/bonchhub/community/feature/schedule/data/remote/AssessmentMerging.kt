package org.bonchhub.community.feature.schedule.data.remote

import org.bonchhub.community.feature.schedule.domain.model.LessonType
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class DatedPair(val date: LocalDate, val pair: PairDto)

private val AssessmentDate: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")

fun assessmentDateOf(raw: String): LocalDate? =
    runCatching { LocalDate.parse(raw.trim(), AssessmentDate) }.getOrNull()

fun mergeAssessments(
    days: List<ScheduleDayDto>,
    vararg feeds: List<DatedPair>,
): List<ScheduleDayDto> {
    val byDate = days.associateBy { it.date }
    val taken = days.flatMapTo(HashSet()) { day -> day.pairs.map { assessmentKey(day.date, it) } }
    val added = mutableMapOf<String, MutableList<PairDto>>()

    feeds.forEach { feed ->
        val fromThisFeed = HashSet<AssessmentKey>()
        feed.forEach { (date, pair) ->
            val day = date.toString()
            if (day !in byDate) return@forEach
            val key = assessmentKey(day, pair)
            if (key in taken) return@forEach
            fromThisFeed += key
            added.getOrPut(day) { mutableListOf() } += pair
        }
        taken += fromThisFeed
    }

    if (added.isEmpty()) return days
    return days.map { day ->
        val extra = added[day.date] ?: return@map day
        day.copy(pairs = day.pairs + extra)
    }
}

private data class AssessmentKey(
    val date: String,
    val pairNumber: String,
    val subject: String,
    val type: LessonType,
)

private fun assessmentKey(date: String, pair: PairDto) = AssessmentKey(
    date = date,
    pairNumber = pair.pairNumber.trim(),
    subject = pair.subject.substringBefore('(').trim().ifEmpty { pair.subject.trim() }.lowercase(),
    type = LessonType.fromRawServerType(pair.type),
)
