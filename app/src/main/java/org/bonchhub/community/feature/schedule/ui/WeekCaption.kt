package org.bonchhub.community.feature.schedule.ui

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.time.AcademicWeek
import org.bonchhub.community.core.time.STUDY_DAYS_PER_WEEK
import java.time.LocalDate

@Immutable
data class WeekCaption(
    val dates: String,
    val shortDates: String,
    val week: AcademicWeek?,
) {
    companion object {
        fun of(weekStart: LocalDate): WeekCaption {
            val end = weekStart.plusDays((STUDY_DAYS_PER_WEEK - 1).toLong())
            return WeekCaption(
                dates = formatWeekRange(weekStart, end),
                shortDates = formatShortWeekRange(weekStart, end),
                week = AcademicWeek.containing(weekStart),
            )
        }
    }
}
