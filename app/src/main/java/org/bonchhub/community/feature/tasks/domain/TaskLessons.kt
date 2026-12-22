package org.bonchhub.community.feature.tasks.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.schedule.domain.formatRooms
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.schedule.domain.model.StudyGroup
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Immutable
data class TaskLessonKey private constructor(
    val groupId: Long,
    val day: LocalDate,
    val pairNumber: String,
    val subject: String,
    val type: String,
) {
    companion object {
        operator fun invoke(groupId: Long, day: LocalDate, pairNumber: String, subject: String, type: String) =
            TaskLessonKey(groupId, day, pairNumber.trim(), subjectKey(subject), typeKey(type))

        fun of(lesson: Lesson, groupId: String): TaskLessonKey? = groupId.toLongOrNull()?.let {
            invoke(it, lesson.date, lesson.pairNumber, lesson.subject, lesson.type.wireName)
        }
    }
}

fun subjectKey(raw: String): String =
    raw.substringBefore('(')
        .lowercase()
        .replace('ё', 'е')
        .split(Whitespace)
        .filter(String::isNotEmpty)
        .joinToString(" ")

fun typeKey(raw: String): String {
    val value = raw.lowercase().replace('ё', 'е')
    return TypeStems.firstOrNull { (stem, _) -> value.contains(stem) }?.second ?: value.trim()
}

fun lessonTypeOfWire(raw: String): LessonType = when (typeKey(raw)) {
    "lecture" -> LessonType.LECTURE
    "practice" -> LessonType.PRACTICE
    "lab" -> LessonType.LAB
    "exam" -> LessonType.EXAM
    "consultation" -> LessonType.CONSULTATION
    else -> LessonType.OTHER
}

val LessonType.wireName: String
    get() = when (this) {
        LessonType.LECTURE -> "Лекция"
        LessonType.PRACTICE -> "Практика"
        LessonType.LAB -> "Лабораторная"
        LessonType.EXAM, LessonType.CREDIT, LessonType.GRADED_CREDIT -> "Зачет/Экзамен"
        LessonType.CONSULTATION -> "Консультация"
        LessonType.OTHER -> "Другое"
    }

fun taskLessonLink(lesson: Lesson, group: StudyGroup): TaskLessonLink? {
    val groupId = group.id.toLongOrNull() ?: return null
    val start = lesson.startTime ?: return null
    return TaskLessonLink(
        groupId = groupId,
        groupName = group.name,
        day = lesson.date,
        pairNumber = lesson.pairNumber,
        subject = lesson.cleanSubject,
        type = lesson.type.wireName,
        timeStart = start.format(WireTime),
        timeEnd = lesson.endTime?.format(WireTime),
        room = formatRooms(lesson.rooms).ifEmpty { null },
        teacher = lesson.teachers.joinToString(", ").ifEmpty { null },
        startsAt = lesson.date.atTime(start).atZone(UniversityZone).toInstant(),
        state = TaskLessonLink.State.OK,
        movedFrom = null,
    )
}

fun upcomingTaskLessons(lessons: List<Lesson>, group: StudyGroup, now: Instant): List<TaskLessonLink> {
    val seen = HashSet<TaskLessonKey>()
    return lessons
        .mapNotNull { taskLessonLink(it, group) }
        .filter { it.startsAt > now && seen.add(it.key) }
        .sortedBy(TaskLessonLink::startsAt)
}

fun nextOccurrence(lesson: TaskLessonLink, upcoming: List<TaskLessonLink>, now: Instant): TaskLessonLink? {
    val subject = subjectKey(lesson.subject)
    val type = typeKey(lesson.type)
    val after = maxOf(lesson.startsAt, now)
    return upcoming.firstOrNull {
        it.startsAt > after && subjectKey(it.subject) == subject && typeKey(it.type) == type
    }
}

fun quickTaskLessons(upcoming: List<TaskLessonLink>, limit: Int = QUICK_LESSON_LIMIT): List<TaskLessonLink> {
    val seen = HashSet<String>()
    return upcoming.filter { seen.add(subjectKey(it.subject)) }.take(limit)
}

const val TASK_LESSON_HORIZON_WEEKS = 5L

private const val QUICK_LESSON_LIMIT = 4

private val WireTime: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private val Whitespace = Regex("\\s+")

private val TypeStems = listOf(
    "лекц" to "lecture",
    "практ" to "practice",
    "лаб" to "lab",
    "зачет" to "exam",
    "экзам" to "exam",
    "консул" to "consultation",
)
