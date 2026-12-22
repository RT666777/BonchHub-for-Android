package org.bonchhub.community.feature.semester.domain

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import java.time.LocalDateTime

@Immutable
data class SemesterJournalCell(val date: LocalDate, val subject: String, val text: String)

@Immutable
data class SemesterAttendanceMark(
    val lessonDate: LocalDate,
    val lessonTime: String,
    val subject: String,
    val isAutomatic: Boolean,
)

enum class LessonPresence {
    MARKED,

    MARKED_AUTOMATICALLY,

    ABSENT,

    UNKNOWN,
    ;

    val isMarked: Boolean get() = this == MARKED || this == MARKED_AUTOMATICALLY
}

@Immutable
data class LessonRecord(
    val presence: LessonPresence = LessonPresence.UNKNOWN,
    val grades: List<String> = emptyList(),
    val sharedDayMarks: List<String> = emptyList(),
) {
    companion object {
        val Empty = LessonRecord()
    }
}

@Immutable
data class UnplacedJournalDay(val day: LocalDate, val marks: List<String>)

@Immutable
data class CourseRecordSummary(
    val absences: Int,
    val gradeValues: List<Int>,
    val markedCount: Int,
    val passedCount: Int,
) {
    val average: Double? get() = if (gradeValues.isEmpty()) null else gradeValues.average()
}

object JournalMarks {
    fun split(text: String): List<String> = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    fun absenceCount(mark: String): Int {
        val letters = mark.lowercase()
        return if (letters.isNotEmpty() && letters.all { it == 'н' }) letters.length else 0
    }

    fun gradeValue(mark: String): Int? = mark.toIntOrNull()?.takeIf { it in 2..5 }
}

@Immutable
class SemesterRecord private constructor(
    val termKey: String,
    val hasAttendanceData: Boolean,
    private val lessons: Map<LessonKey, LessonRecord>,
    private val unplacedByCourse: Map<String, List<UnplacedJournalDay>>,
    private val absencesByCourse: Map<String, Int>,
    private val gradesByCourse: Map<String, List<Int>>,
) {
    private data class LessonKey(val courseKey: String, val kind: CourseKind, val occurrence: LocalDateTime)

    fun lesson(course: SubjectCourse, kind: CourseKind, occurrence: LocalDateTime): LessonRecord =
        lessons[LessonKey(course.key, kind, occurrence)] ?: LessonRecord.Empty

    fun lessons(course: SubjectCourse, row: CourseRow): List<LessonRecord> =
        row.occurrences.map { lesson(course, row.kind, it) }

    fun unplacedDays(course: SubjectCourse): List<UnplacedJournalDay> = unplacedByCourse[course.key].orEmpty()

    fun hasData(course: SubjectCourse): Boolean =
        (absencesByCourse[course.key] ?: 0) > 0 ||
            gradesByCourse[course.key].orEmpty().isNotEmpty() ||
            unplacedByCourse[course.key].orEmpty().isNotEmpty() ||
            course.rows.any { row -> lessons(course, row).any { it != LessonRecord.Empty } }

    fun isShownFor(course: SubjectCourse): Boolean = hasAttendanceData || hasData(course)

    fun summary(course: SubjectCourse, now: LocalDateTime): CourseRecordSummary {
        var marked = 0
        var passed = 0
        course.rows.forEach { row ->
            row.occurrences.filter { !it.isAfter(now) }.forEach { occurrence ->
                passed += 1
                if (lesson(course, row.kind, occurrence).presence.isMarked) marked += 1
            }
        }
        return CourseRecordSummary(
            absences = absencesByCourse[course.key] ?: 0,
            gradeValues = gradesByCourse[course.key].orEmpty(),
            markedCount = marked,
            passedCount = passed,
        )
    }

    override fun equals(other: Any?): Boolean = other is SemesterRecord &&
        termKey == other.termKey &&
        hasAttendanceData == other.hasAttendanceData &&
        lessons == other.lessons &&
        unplacedByCourse == other.unplacedByCourse &&
        absencesByCourse == other.absencesByCourse &&
        gradesByCourse == other.gradesByCourse

    override fun hashCode(): Int = lessons.hashCode() * 31 + termKey.hashCode()

    companion object {
        fun build(
            term: SemesterTerm,
            courses: List<SubjectCourse>,
            journal: List<SemesterJournalCell>,
            attendance: List<SemesterAttendanceMark>,
        ): SemesterRecord {
            val matcher = SemesterSubjectMatcher(courses)
            fun inTerm(day: LocalDate) = !day.isBefore(term.startsOn) && !day.isAfter(term.endsOn)

            val lessonsByDay = HashMap<String, MutableMap<LocalDate, MutableList<LessonKey>>>()
            courses.forEach { course ->
                course.rows.forEach { row ->
                    row.occurrences.forEach { occurrence ->
                        lessonsByDay.getOrPut(course.key) { HashMap() }
                            .getOrPut(occurrence.toLocalDate()) { ArrayList() }
                            .add(LessonKey(course.key, row.kind, occurrence))
                    }
                }
            }

            val lessons = HashMap<LessonKey, LessonRecord>()
            fun update(key: LessonKey, change: (LessonRecord) -> LessonRecord) {
                lessons[key] = change(lessons[key] ?: LessonRecord.Empty)
            }

            var markedCount = 0
            attendance.forEach { mark ->
                if (!inTerm(mark.lessonDate)) return@forEach
                val minute = startMinute(mark.lessonTime) ?: return@forEach
                val courseKey = matcher.courseKey(mark.subject) ?: return@forEach
                val key = lessonsByDay[courseKey]?.get(mark.lessonDate)
                    ?.firstOrNull { it.occurrence.minuteOfDay() == minute }
                    ?: return@forEach
                update(key) { record ->
                    val automatic = mark.isAutomatic || record.presence == LessonPresence.MARKED_AUTOMATICALLY
                    record.copy(presence = if (automatic) LessonPresence.MARKED_AUTOMATICALLY else LessonPresence.MARKED)
                }
                markedCount += 1
            }

            val dayMarks = HashMap<String, MutableMap<LocalDate, MutableList<String>>>()
            journal.forEach { cell ->
                if (!inTerm(cell.date)) return@forEach
                val courseKey = matcher.courseKey(cell.subject) ?: return@forEach
                val marks = JournalMarks.split(cell.text)
                if (marks.isEmpty()) return@forEach
                dayMarks.getOrPut(courseKey) { HashMap() }.getOrPut(cell.date) { ArrayList() }.addAll(marks)
            }

            val unplaced = HashMap<String, MutableList<UnplacedJournalDay>>()
            val absences = HashMap<String, Int>()
            val grades = HashMap<String, MutableList<Int>>()

            dayMarks.forEach { (courseKey, days) ->
                days.keys.sorted().forEach { day ->
                    val marks = days.getValue(day)
                    absences[courseKey] = (absences[courseKey] ?: 0) + marks.sumOf(JournalMarks::absenceCount)
                    grades.getOrPut(courseKey) { ArrayList() }.addAll(marks.mapNotNull(JournalMarks::gradeValue))

                    val keys = lessonsByDay[courseKey]?.get(day).orEmpty().sortedBy { it.occurrence }
                    if (keys.isEmpty()) {
                        unplaced.getOrPut(courseKey) { ArrayList() }.add(UnplacedJournalDay(day, marks))
                    } else {
                        distribute(marks, keys, lessons)
                    }
                }
            }

            return SemesterRecord(
                termKey = term.key,
                hasAttendanceData = markedCount > 0,
                lessons = lessons,
                unplacedByCourse = unplaced.mapValues { (_, days) -> days.sortedBy { it.day } },
                absencesByCourse = absences,
                gradesByCourse = grades,
            )
        }

        private fun distribute(
            marks: List<String>,
            keys: List<LessonKey>,
            lessons: MutableMap<LessonKey, LessonRecord>,
        ) {
            fun update(key: LessonKey, change: (LessonRecord) -> LessonRecord) {
                lessons[key] = change(lessons[key] ?: LessonRecord.Empty)
            }

            val absenceTotal = marks.sumOf(JournalMarks::absenceCount)
            val absenceMarks = marks.filter { JournalMarks.absenceCount(it) > 0 }
            val otherMarks = marks.filter { JournalMarks.absenceCount(it) == 0 }

            if (keys.size == 1) {
                val key = keys.single()
                if (absenceTotal > 0) update(key) { it.copy(presence = LessonPresence.ABSENT) }
                if (otherMarks.isNotEmpty()) update(key) { it.copy(grades = it.grades + otherMarks) }
                return
            }

            val shared = ArrayList<String>()
            var absent: Set<LessonKey> = emptySet()

            if (absenceTotal > 0) {
                val unmarked = keys.filterNot { lessons[it]?.presence?.isMarked == true }
                when (absenceTotal) {
                    keys.size -> absent = keys.toSet()
                    unmarked.size -> absent = unmarked.toSet()
                    else -> shared += absenceMarks
                }
            }

            if (otherMarks.isNotEmpty()) {
                val present = keys.filterNot { it in absent }
                if (present.size == 1) {
                    update(present.single()) { it.copy(grades = it.grades + otherMarks) }
                } else {
                    shared += otherMarks
                }
            }

            absent.forEach { key -> update(key) { it.copy(presence = LessonPresence.ABSENT) } }
            if (shared.isNotEmpty()) {
                keys.forEach { key -> update(key) { it.copy(sharedDayMarks = it.sharedDayMarks + shared) } }
            }
        }

        fun startMinute(raw: String): Int? {
            val match = StartPattern.find(raw) ?: return null
            val hour = match.groupValues[1].toInt()
            val minute = match.groupValues[2].toInt()
            return if (hour < 24 && minute < 60) hour * 60 + minute else null
        }
    }
}

class SemesterSubjectMatcher(courses: List<SubjectCourse>) {
    private val byKey = HashMap<String, String>()

    private val byLetters = HashMap<String, String>()
    private val letters = ArrayList<Pair<String, String>>()

    init {
        courses.forEach { course ->
            byKey[course.key] = course.key
            byKey[subjectKey(course.title)] = course.key
            val normalized = letters(course.title)
            if (normalized.isNotEmpty()) {
                byLetters[normalized] = if (byLetters[normalized] == null) course.key else ""
                letters += course.key to normalized
            }
        }
    }

    fun courseKey(subject: String): String? {
        byKey[subjectKey(subject)]?.let { return it }

        val normalized = letters(subject)
        if (normalized.isEmpty()) return null
        byLetters[normalized]?.let { return it.ifEmpty { null } }

        val candidates = letters.mapNotNullTo(HashSet()) { (courseKey, name) ->
            val shorter = minOf(name.length, normalized.length)
            courseKey.takeIf {
                shorter >= MinimumContainmentLength && (name.contains(normalized) || normalized.contains(name))
            }
        }
        return candidates.singleOrNull()
    }

    companion object {
        private const val MinimumContainmentLength = 5

        fun letters(value: String): String = value
            .substringBefore('(')
            .lowercase()
            .replace('ё', 'е')
            .filter { it.isLetterOrDigit() }
    }
}

fun SubjectCourse.lessonsOn(day: LocalDate): Int =
    rows.sumOf { row -> row.occurrences.count { it.toLocalDate() == day } }

private fun LocalDateTime.minuteOfDay(): Int = hour * 60 + minute

private val StartPattern = Regex("""(\d{1,2})[:.](\d{2})""")
