package org.bonchhub.community.feature.schedule.domain

import org.bonchhub.community.core.time.startOfStudyWeek
import org.bonchhub.community.feature.schedule.domain.model.ScheduleDay
import java.time.LocalDateTime

fun List<ScheduleDay>.findNextLessonId(now: LocalDateTime): String? {
    val weekStart = firstOrNull()?.date?.startOfStudyWeek() ?: return null
    if (now.toLocalDate().startOfStudyWeek() != weekStart) return null

    return flatMap { it.lessons }
        .mapNotNull { lesson -> lesson.startsAt?.let { start -> lesson to start } }
        .filter { (_, start) -> start.isAfter(now) }
        .minByOrNull { (_, start) -> start }
        ?.first
        ?.id
}
