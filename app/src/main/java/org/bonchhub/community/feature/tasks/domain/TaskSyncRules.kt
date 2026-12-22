package org.bonchhub.community.feature.tasks.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class TaskField {
    @SerialName("title") TITLE,
    @SerialName("notes") NOTES,
    @SerialName("due") DUE,
    @SerialName("reminder") REMINDER,
    @SerialName("completion") COMPLETION,
    @SerialName("carryOver") CARRY_OVER,
    ;

    companion object {
        fun changed(old: TaskItem, new: TaskItem): Set<TaskField> = buildSet {
            if (old.title != new.title) add(TITLE)
            if (old.notes != new.notes) add(NOTES)
            if (old.due != new.due) add(DUE)
            if (old.reminder != new.reminder) add(REMINDER)
            if (old.isCompleted != new.isCompleted) add(COMPLETION)
            if (old.carryOver != new.carryOver) add(CARRY_OVER)
        }

        fun merge(server: TaskItem, local: TaskItem, keeping: Set<TaskField>): TaskItem = server.copy(
            title = if (TITLE in keeping) local.title else server.title,
            notes = if (NOTES in keeping) local.notes else server.notes,
            due = if (DUE in keeping) local.due else server.due,
            reminder = if (REMINDER in keeping) local.reminder else server.reminder,
            completedAt = if (COMPLETION in keeping) local.completedAt else server.completedAt,
            carryOver = if (CARRY_OVER in keeping) local.carryOver else server.carryOver,
        ).withCarryRule()
    }
}

@Serializable
sealed interface TaskOutboxOperation {
    val clientId: String

    @Serializable
    @SerialName("create")
    data class Create(override val clientId: String) : TaskOutboxOperation

    @Serializable
    @SerialName("patch")
    data class Patch(override val clientId: String, val fields: Set<TaskField>) : TaskOutboxOperation

    @Serializable
    @SerialName("delete")
    data class Delete(override val clientId: String) : TaskOutboxOperation

    companion object {
        fun coalesced(queue: List<TaskOutboxOperation>, operation: TaskOutboxOperation): List<TaskOutboxOperation> {
            val id = operation.clientId
            fun isMutable(index: Int) = index != 0

            return when (operation) {
                is Create -> queue + operation

                is Patch -> {
                    val pendingCreate = queue.indices.any { queue[it] == Create(id) && isMutable(it) }
                    if (pendingCreate) return queue
                    val index = queue.indices.lastOrNull { i ->
                        val item = queue[i]
                        item is Patch && item.clientId == id && isMutable(i)
                    }
                    if (index == null) {
                        queue + operation
                    } else {
                        val existing = queue[index] as Patch
                        queue.toMutableList().also {
                            it[index] = Patch(id, existing.fields + operation.fields)
                        }
                    }
                }

                is Delete -> {
                    val pendingCreate = queue.indices.any { queue[it] == Create(id) && isMutable(it) }
                    val kept = queue.filterIndexed { index, item -> item.clientId != id || !isMutable(index) }
                    if (pendingCreate) kept else kept + operation
                }
            }
        }

        fun pendingFields(
            queue: List<TaskOutboxOperation>,
            clientId: String,
            excludingHead: Boolean = false,
        ): Set<TaskField> {
            val operations = if (excludingHead) queue.drop(1) else queue
            return buildSet {
                operations.filter { it.clientId == clientId }.forEach { operation ->
                    when (operation) {
                        is Create -> addAll(TaskField.entries)
                        is Patch -> addAll(operation.fields)
                        is Delete -> Unit
                    }
                }
            }
        }
    }
}
