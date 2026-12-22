package org.bonchhub.community.feature.tasks.domain

import androidx.compose.runtime.Immutable

@Immutable
data class TaskHold(val section: TaskSection, val index: Int)

fun applyHolds(
    sections: List<TaskListSection>,
    holds: Map<String, TaskHold>,
    existing: Set<String>,
): List<TaskListSection> {
    if (holds.isEmpty()) return sections
    val result = sections
        .map { section -> section.copy(taskIds = section.taskIds.filterNot(holds::containsKey)) }
        .toMutableList()

    holds.entries
        .filter { it.key in existing }
        .sortedBy { it.value.index }
        .forEach { (id, hold) ->
            var index = result.indexOfFirst { it.section == hold.section }
            if (index < 0) {
                val rank = TaskBuckets.rank(hold.section)
                index = result.indexOfFirst { TaskBuckets.rank(it.section) > rank }.takeIf { it >= 0 } ?: result.size
                result.add(index, TaskListSection(hold.section, emptyList()))
            }
            val ids = result[index].taskIds.toMutableList()
            ids.add(hold.index.coerceIn(0, ids.size), id)
            result[index] = result[index].copy(taskIds = ids)
        }

    return result.filter { it.taskIds.isNotEmpty() || it.section == TaskSection.Completed }
}

fun positionOf(sections: List<TaskListSection>, clientId: String): TaskHold? {
    for (section in sections) {
        val index = section.taskIds.indexOf(clientId)
        if (index >= 0) return TaskHold(section.section, index)
    }
    return null
}
