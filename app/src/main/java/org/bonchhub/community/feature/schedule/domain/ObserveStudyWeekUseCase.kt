package org.bonchhub.community.feature.schedule.domain

import org.bonchhub.community.core.time.STUDY_DAYS_PER_WEEK
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.ScheduleDay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

class ObserveStudyWeekUseCase @Inject constructor(
    private val repository: ScheduleRepository,
) {
    operator fun invoke(groupId: String, weekStart: LocalDate): Flow<List<ScheduleDay>> {
        val weekEnd = weekStart.plusDays((STUDY_DAYS_PER_WEEK - 1).toLong())
        return repository.observeLessons(groupId, weekStart, weekEnd).map { lessons ->
            val byDate = lessons.groupBy { it.date }
            List(STUDY_DAYS_PER_WEEK) { offset ->
                val date = weekStart.plusDays(offset.toLong())
                ScheduleDay(date = date, lessons = byDate[date].orEmpty().sortedBySlot())
            }
        }
    }
}

private fun List<Lesson>.sortedBySlot(): List<Lesson> = sortedWith(
    compareBy(
        { it.startTime == null },
        { it.startTime },
        { it.pairNumber.toIntOrNull() ?: Int.MAX_VALUE },
    ),
)
