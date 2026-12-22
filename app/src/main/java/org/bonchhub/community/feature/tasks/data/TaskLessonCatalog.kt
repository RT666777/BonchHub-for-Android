package org.bonchhub.community.feature.tasks.data

import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.schedule.domain.ScheduleRepository
import org.bonchhub.community.feature.schedule.domain.model.StudyGroup
import org.bonchhub.community.feature.tasks.domain.TASK_LESSON_HORIZON_WEEKS
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import org.bonchhub.community.feature.tasks.domain.upcomingTaskLessons
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TaskLessonCatalog @Inject constructor(
    private val schedule: ScheduleRepository,
    private val groups: UserPreferencesRepository,
    private val clock: AppClock,
) {
    val group: Flow<StudyGroup?> = groups.selectedGroup.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeUpcoming(): Flow<List<TaskLessonLink>> = group.flatMapLatest { group ->
        if (group == null) {
            flowOf(emptyList())
        } else {
            val today = clock.today()
            schedule.observeLessons(group.id, today, today.plusWeeks(TASK_LESSON_HORIZON_WEEKS))
                .map { lessons -> upcomingTaskLessons(lessons, group, clock.instant()) }
        }
    }
}
