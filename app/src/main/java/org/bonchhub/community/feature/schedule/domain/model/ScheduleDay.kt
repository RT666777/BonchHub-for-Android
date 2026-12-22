package org.bonchhub.community.feature.schedule.domain.model

import java.time.LocalDate

data class ScheduleDay(
    val date: LocalDate,
    val lessons: List<Lesson>,
) {
    val isEmpty: Boolean get() = lessons.isEmpty()

    val hasExams: Boolean get() = lessons.any { it.type.isAssessment }
}
