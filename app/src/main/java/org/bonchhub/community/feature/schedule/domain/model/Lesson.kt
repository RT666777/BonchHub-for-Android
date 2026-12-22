package org.bonchhub.community.feature.schedule.domain.model

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class Lesson(
    val id: String,
    val date: LocalDate,
    val pairNumber: String,
    val startTime: LocalTime?,
    val endTime: LocalTime?,
    val subject: String,
    val type: LessonType,
    val teachers: List<String>,
    val rooms: List<String>,
) {
    val startsAt: LocalDateTime? get() = startTime?.let { LocalDateTime.of(date, it) }

    val endsAt: LocalDateTime? get() = endTime?.let { LocalDateTime.of(date, it) }

    val cleanSubject: String get() = subject.substringBefore('(').trim().ifEmpty { subject }
}
