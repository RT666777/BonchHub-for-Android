package org.bonchhub.community.feature.schedule.data

import org.bonchhub.community.core.time.parseLessonTime
import org.bonchhub.community.feature.schedule.data.local.LessonEntity
import org.bonchhub.community.feature.schedule.data.local.StudyGroupEntity
import org.bonchhub.community.feature.schedule.data.remote.FacultyDto
import org.bonchhub.community.feature.schedule.data.remote.PairDto
import org.bonchhub.community.feature.schedule.data.remote.ScheduleDayDto
import org.bonchhub.community.feature.schedule.domain.model.Faculty
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.schedule.domain.model.StudyGroup
import java.time.LocalDate

private const val LIST_SEPARATOR = ";"

fun ScheduleDayDto.toEntities(groupId: String): List<LessonEntity> {
    val date = runCatching { LocalDate.parse(date) }.getOrNull() ?: return emptyList()
    return pairs.map { it.toEntity(groupId, date) }
}

private fun PairDto.toEntity(groupId: String, date: LocalDate): LessonEntity {
    val teachers = teacher.splitAndTrim()
    val rooms = room.splitAndTrim()
    return LessonEntity(
        id = listOf(groupId, date.toString(), pairNumber, subject, type, teacher, room)
            .joinToString("|"),
        groupId = groupId,
        date = date,
        pairNumber = pairNumber.trim(),
        startTime = parseLessonTime(timeStart),
        endTime = parseLessonTime(timeEnd),
        subject = subject.trim(),
        type = LessonType.fromRawServerType(type).name,
        teachers = teachers.joinToString(LIST_SEPARATOR),
        rooms = rooms.joinToString(LIST_SEPARATOR),
    )
}

fun LessonEntity.toDomain(): Lesson = Lesson(
    id = id,
    date = date,
    pairNumber = pairNumber,
    startTime = startTime,
    endTime = endTime,
    subject = subject,
    type = runCatching { LessonType.valueOf(type) }.getOrDefault(LessonType.OTHER),
    teachers = teachers.splitAndTrim(),
    rooms = rooms.splitAndTrim(),
)

fun List<FacultyDto>.toEntities(): List<StudyGroupEntity> {
    var sortIndex = 0
    return flatMap { faculty ->
        faculty.groups.map { group ->
            StudyGroupEntity(
                id = group.id,
                name = group.name,
                facultyName = faculty.name,
                sortIndex = sortIndex++,
            )
        }
    }
}

fun List<StudyGroupEntity>.toFaculties(): List<Faculty> =
    groupBy { it.facultyName }.map { (facultyName, groups) ->
        Faculty(
            name = facultyName,
            groups = groups.map { StudyGroup(id = it.id, name = it.name) },
        )
    }

private fun String.splitAndTrim(): List<String> =
    split(LIST_SEPARATOR, ",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
