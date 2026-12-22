package org.bonchhub.community.feature.semester.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

enum class CourseKind(val wire: String, val lessonType: LessonType) {
    LECTURE("lecture", LessonType.LECTURE),
    PRACTICE("practice", LessonType.PRACTICE),
    LAB("lab", LessonType.LAB),
    OTHER("other", LessonType.OTHER),
    ;

    companion object {
        fun fromWire(raw: String): CourseKind? = entries.firstOrNull { it.wire == raw }

        fun of(type: LessonType): CourseKind? = when (type) {
            LessonType.LECTURE -> LECTURE
            LessonType.PRACTICE -> PRACTICE
            LessonType.LAB -> LAB
            LessonType.OTHER -> OTHER
            LessonType.EXAM, LessonType.CREDIT, LessonType.GRADED_CREDIT, LessonType.CONSULTATION -> null
        }
    }
}

@Immutable
data class SemesterTerm(
    val key: String,
    val title: String,
    val startsOn: LocalDate,
    val endsOn: LocalDate,
) {
    fun elapsedFraction(date: LocalDate): Double? {
        val end = endsOn.plusDays(1)
        if (!end.isAfter(startsOn) || date.isBefore(startsOn) || !date.isBefore(end)) return null
        val total = ChronoUnit.DAYS.between(startsOn, end).toDouble()
        return ChronoUnit.DAYS.between(startsOn, date) / total
    }
}

@Immutable
data class SemesterCoverage(val weeksTotal: Int, val weeksKnown: Int) {
    val isComplete: Boolean get() = weeksTotal > 0 && weeksKnown >= weeksTotal
}

@Immutable
data class CourseRow(
    val kind: CourseKind,
    val occurrences: List<LocalDateTime>,
) {
    val total: Int get() = occurrences.size

    val last: LocalDateTime? get() = occurrences.lastOrNull()

    fun passedCount(now: LocalDateTime): Int = occurrences.count { !it.isAfter(now) }

    fun remainingCount(now: LocalDateTime): Int = total - passedCount(now)

    fun next(after: LocalDateTime): LocalDateTime? = occurrences.firstOrNull { it.isAfter(after) }
}

@Immutable
data class SubjectCourse(
    val key: String,
    val title: String,
    val rows: List<CourseRow>,
) {
    fun row(kind: CourseKind): CourseRow? = rows.firstOrNull { it.kind == kind }

    val lastOccurrence: LocalDateTime? get() = rows.mapNotNull { it.last }.maxOrNull()

    fun remainingCount(now: LocalDateTime): Int = rows.sumOf { it.remainingCount(now) }
}

enum class TotalConfidence {
    EXACT,

    PARTIAL_SEMESTER,

    ADDED_LATER,
}

@Immutable
data class CourseStanding(
    val kind: CourseKind,
    val ordinal: Int,
    val total: Int,
    val confidence: TotalConfidence,
    val last: LocalDateTime?,
) {
    val isTotalKnown: Boolean get() = confidence == TotalConfidence.EXACT

    val remaining: Int get() = (total - ordinal).coerceAtLeast(0)
}

@Immutable
data class SemesterProgress(
    val groupId: String,
    val term: SemesterTerm?,
    val coverage: SemesterCoverage,
    val courses: List<SubjectCourse>,
) {
    private val coursesByKey: Map<String, SubjectCourse> =
        courses.reversed().associateBy { it.key }

    val isEmpty: Boolean get() = courses.isEmpty()

    fun course(subject: String): SubjectCourse? = coursesByKey[subjectKey(subject)]

    fun courseByKey(key: String): SubjectCourse? = coursesByKey[key]

    fun standing(lesson: Lesson): CourseStanding? {
        val kind = CourseKind.of(lesson.type) ?: return null
        val row = course(lesson.subject)?.row(kind) ?: return null
        val start = lesson.startTime ?: return null
        val moment = LocalDateTime.of(lesson.date, start.truncatedTo(ChronoUnit.MINUTES))

        val index = row.occurrences.indexOf(moment)
        if (index >= 0) {
            return CourseStanding(
                kind = kind,
                ordinal = index + 1,
                total = row.total,
                confidence = if (coverage.isComplete) {
                    TotalConfidence.EXACT
                } else {
                    TotalConfidence.PARTIAL_SEMESTER
                },
                last = row.last,
            )
        }

        return CourseStanding(
            kind = kind,
            ordinal = row.occurrences.count { it.isBefore(moment) } + 1,
            total = row.total + 1,
            confidence = TotalConfidence.ADDED_LATER,
            last = row.last,
        )
    }

    fun coursesByDeadline(now: LocalDateTime): List<SubjectCourse> = courses.sortedWith(
        compareBy<SubjectCourse> { course -> course.isFinished(now) }
            .thenComparator { left, right ->
                val leftLast = left.lastOccurrence
                val rightLast = right.lastOccurrence
                when {
                    leftLast == null || rightLast == null || leftLast == rightLast -> 0
                    left.isFinished(now) -> rightLast.compareTo(leftLast)
                    else -> leftLast.compareTo(rightLast)
                }
            }
            .then(TitleOrder),
    )

    fun coursesByTitle(): List<SubjectCourse> = courses.sortedWith(TitleOrder)

    private fun SubjectCourse.isFinished(now: LocalDateTime): Boolean =
        lastOccurrence?.isAfter(now) != true
}

fun subjectKey(subject: String): String =
    subject.substringBefore('(')
        .trim()
        .split(Whitespace)
        .filter { it.isNotEmpty() }
        .joinToString(" ")
        .lowercase()
        .replace('ё', 'е')

fun parseOccurrence(raw: String): LocalDateTime? {
    val match = OccurrencePattern.matchEntire(raw.trim()) ?: return null
    val (year, month, day, hour, minute) = match.destructured
    return runCatching {
        LocalDateTime.of(
            LocalDate.of(year.toInt(), month.toInt(), day.toInt()),
            LocalTime.of(hour.toInt(), minute.toInt()),
        )
    }.getOrNull()
}

private val TitleOrder: Comparator<SubjectCourse> =
    compareBy { it.title.lowercase().replace('ё', 'е') }

private val Whitespace = Regex("""\s+""")

private val OccurrencePattern = Regex("""(\d{4})-(\d{2})-(\d{2})\s+(\d{1,2})[:.](\d{2})""")
