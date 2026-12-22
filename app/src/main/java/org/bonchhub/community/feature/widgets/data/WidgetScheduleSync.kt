package org.bonchhub.community.feature.widgets.data

import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.lesson.domain.AttendanceRegistry
import org.bonchhub.community.feature.schedule.domain.ScheduleRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WidgetScheduleSync @Inject constructor(
    private val preferences: UserPreferencesRepository,
    private val schedule: ScheduleRepository,
    private val attendance: AttendanceRegistry,
    private val clock: AppClock,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun refreshIfStale(week: LocalDate) {
        withContext(ioDispatcher) {
            runCatching {
                val group = preferences.selectedGroup.first() ?: return@runCatching
                val fetchedAt = schedule.observeWeekFreshness(group.id).first()[week]
                val stale = fetchedAt == null ||
                    Duration.between(fetchedAt, clock.instant()) > STALE_AFTER
                if (stale) schedule.refreshWeek(group.id, week)
            }
        }
    }

    suspend fun refreshAttendanceIfStale(weekStart: LocalDate, includeOpenButton: Boolean) {
        withContext(ioDispatcher) {
            runCatching { attendance.refresh(weekStart, includeOpenButton) }
        }
    }

    private companion object {
        val STALE_AFTER: Duration = Duration.ofHours(3)
    }
}
