package org.bonchhub.community.feature.schedule.ui

import androidx.compose.runtime.Immutable
import org.bonchhub.community.feature.tasks.domain.LessonTaskBadge
import org.bonchhub.community.core.datastore.ScheduleLayout
import org.bonchhub.community.core.time.STUDY_DAYS_PER_WEEK
import org.bonchhub.community.feature.schedule.domain.LessonPhase
import org.bonchhub.community.feature.schedule.domain.model.Faculty
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.StudyGroup
import org.bonchhub.community.feature.semester.domain.CourseStanding
import java.time.LocalDate
import java.time.LocalDateTime

enum class DayLoadStatus { LOADING, READY, FAILED }

enum class ScheduleError { NETWORK, UNKNOWN }

@Immutable
data class DayContent(
    val date: LocalDate,
    val lessons: List<Lesson>,
    val status: DayLoadStatus,
)

@Immutable
data class DayChip(
    val date: LocalDate,
    val hasLessons: Boolean,
    val hasExams: Boolean,
    val isToday: Boolean,
    val isSelected: Boolean,
)

@Immutable
data class ScheduleUiState(
    val selectedGroup: StudyGroup?,
    val selectedDate: LocalDate,
    val weekStart: LocalDate,
    val today: LocalDate,
    val weekChips: List<DayChip>,
    val window: Map<LocalDate, DayContent>,
    val nextLessonId: String?,
    val lessonPhases: Map<String, LessonPhase>,
    val notedLessonIds: Set<String>,
    val attendanceBadges: Map<String, LessonAttendanceBadge>,
    val courseStandings: Map<String, CourseStanding>,
    val taskBadges: Map<String, LessonTaskBadge> = emptyMap(),
    val now: LocalDateTime? = null,
    val layout: ScheduleLayout,
    val isRefreshing: Boolean,
    val isInitialised: Boolean,
) {
    val needsGroupSelection: Boolean get() = isInitialised && selectedGroup == null

    val weekEnd: LocalDate get() = weekStart.plusDays((STUDY_DAYS_PER_WEEK - 1).toLong())

    fun contentFor(date: LocalDate): DayContent =
        window[date] ?: DayContent(date, emptyList(), DayLoadStatus.LOADING)

    fun findLesson(lessonId: String): Lesson? = window.values.firstNotNullOfOrNull { day ->
        day.lessons.firstOrNull { it.id == lessonId }
    }
}

@Immutable
data class GroupPickerUiState(
    val query: String = "",
    val faculties: List<Faculty> = emptyList(),
    val favoriteGroups: List<StudyGroup> = emptyList(),
    val recentGroups: List<StudyGroup> = emptyList(),
    val favoriteIds: Set<String> = emptySet(),
    val selectedGroupId: String? = null,
    val isLoading: Boolean = true,
) {
    val hasResults: Boolean get() = faculties.any { it.groups.isNotEmpty() }

    val hasShortcuts: Boolean get() = favoriteGroups.isNotEmpty() || recentGroups.isNotEmpty()
}
