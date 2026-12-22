package org.bonchhub.community.feature.navigator.data

import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.navigator.domain.CampusContent
import org.bonchhub.community.feature.navigator.domain.NavigatorLessonContext
import org.bonchhub.community.feature.navigator.domain.resolveLessonPlace
import org.bonchhub.community.feature.schedule.domain.ScheduleRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

class LessonContextSource @Inject constructor(
    private val schedule: ScheduleRepository,
    private val preferences: UserPreferencesRepository,
    private val repository: CampusMapRepository,
    private val clock: AppClock,
) {
    suspend fun read(content: CampusContent): NavigatorLessonContext {
        val group = preferences.selectedGroup.first() ?: return NavigatorLessonContext.Empty
        val today = clock.today()
        val lessons = runCatching { schedule.observeLessons(group.id, from = today, to = today).first() }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?: return NavigatorLessonContext.Empty

        val locator = repository.roomLocator()
        return NavigatorLessonContext.of(lessons, clock.now()) { lesson ->
            resolveLessonPlace(lesson.rooms, locator)?.let { content.places.place(it.id) }
        }
    }
}
