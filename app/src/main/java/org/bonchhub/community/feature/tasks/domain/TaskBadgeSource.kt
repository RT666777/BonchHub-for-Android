package org.bonchhub.community.feature.tasks.domain

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.Flow

@Immutable
data class TaskBadgeSet(val lessons: Map<TaskLessonKey, LessonTaskBadge>, val menu: MenuTaskBadge)

fun interface TaskBadgeSource {
    fun observe(): Flow<TaskBadgeSet?>
}
