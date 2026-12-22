package org.bonchhub.community.feature.tasks.data

import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.tasks.domain.TaskBuckets
import org.bonchhub.community.feature.tasks.domain.TaskBadgeSet
import org.bonchhub.community.feature.tasks.domain.TaskBadgeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TaskBadges @Inject constructor(
    private val repository: TasksRepository,
    private val clock: AppClock,
) : TaskBadgeSource {
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observe(): Flow<TaskBadgeSet?> = repository.observe()
        .flatMapLatest { snapshot ->
            if (snapshot == null) {
                flowOf<TaskBadgeSet?>(null)
            } else {
                flow<TaskBadgeSet?> {
                    while (true) {
                        val now = clock.instant()
                        val (lessons, menu) = TaskBuckets.badges(snapshot.tasks, now)
                        emit(TaskBadgeSet(lessons, menu))
                        val boundary = TaskBuckets.nextBoundary(now, snapshot.tasks)
                        delay(Duration.between(now, boundary).toMillis().coerceAtLeast(0) + BOUNDARY_SLACK_MILLIS)
                    }
                }
            }
        }
        .distinctUntilChanged()

    private companion object {
        const val BOUNDARY_SLACK_MILLIS = 1_000L
    }
}
