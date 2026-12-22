package org.bonchhub.community.feature.diary.domain

import androidx.compose.runtime.Immutable
import java.time.LocalDate

@Immutable
data class JournalEntry(
    val date: LocalDate,
    val subject: String,
    val mark: String,
)

enum class MarkKind { GRADE, ABSENCE }

@Immutable
data class DiaryBadge(
    val id: String,
    val mark: String,
    val kind: MarkKind,
    val date: LocalDate,
    val isNew: Boolean,
    val newIndex: Int?,
    val orderIndex: Int,
)

@Immutable
data class DiarySubject(
    val name: String,
    val badges: List<DiaryBadge>,
) {
    val absences: Int get() = badges.sumOf { it.mark.absenceCount }

    val grades: List<String> get() = badges.filter { it.kind == MarkKind.GRADE }.map { it.mark }

    val averageGrade: Double?
        get() {
            val values = badges.flatMap { it.mark.gradeValues }
            return if (values.isEmpty()) null else values.sum().toDouble() / values.size
        }
}

fun buildDiarySubjects(
    current: List<JournalEntry>,
    previous: List<JournalEntry>?,
): List<DiarySubject> {
    val previousCounts = previous?.groupingBy { it.identityKey }?.eachCount().orEmpty()
    var newMarkCounter = 0
    var markCounter = 0

    return current
        .groupBy { it.subject }
        .toSortedMap()
        .map { (subject, entries) ->
            val seenSoFar = mutableMapOf<String, Int>()
            val badges = entries.sortedWith(JournalOrder).map { entry ->
                val key = entry.identityKey
                val occurrence = seenSoFar.getOrDefault(key, 0)
                seenSoFar[key] = occurrence + 1

                val isNew = previous != null && occurrence >= previousCounts.getOrDefault(key, 0)
                DiaryBadge(
                    id = "${subject}_${key}_$occurrence",
                    mark = entry.mark,
                    kind = entry.mark.markKind,
                    date = entry.date,
                    isNew = isNew,
                    newIndex = if (isNew) newMarkCounter++ else null,
                    orderIndex = markCounter++,
                )
            }
            DiarySubject(name = subject, badges = badges)
        }
}

private val JournalOrder = compareBy<JournalEntry>({ it.date }, { it.mark }, { it.subject })

private val JournalEntry.identityKey: String get() = "$date|$mark"

private val String.gradeValues: List<Int>
    get() = mapNotNull { character -> character.digitToIntOrNull()?.takeIf { it in GRADE_RANGE } }

private val String.absenceCount: Int get() = count { it == 'н' || it == 'Н' }

private val String.markKind: MarkKind
    get() = if (gradeValues.isEmpty() && absenceCount > 0) MarkKind.ABSENCE else MarkKind.GRADE

private val GRADE_RANGE = 2..5
