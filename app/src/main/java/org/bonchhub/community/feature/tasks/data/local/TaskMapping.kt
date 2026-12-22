package org.bonchhub.community.feature.tasks.data.local

import org.bonchhub.community.feature.tasks.data.TaskLessonDto
import org.bonchhub.community.feature.tasks.data.TaskLessonOriginDto
import org.bonchhub.community.feature.tasks.data.TaskSharedDto
import org.bonchhub.community.feature.tasks.data.formatMoment
import org.bonchhub.community.feature.tasks.data.parseMoment
import org.bonchhub.community.feature.tasks.data.toDomain
import org.bonchhub.community.feature.tasks.data.toWire
import org.bonchhub.community.feature.tasks.domain.TaskDue
import org.bonchhub.community.feature.tasks.domain.TaskItem
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import org.bonchhub.community.feature.tasks.domain.TaskOutboxOperation
import org.bonchhub.community.feature.tasks.domain.TaskReminder
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

@Serializable
internal data class StoredTaskLesson(val lesson: TaskLessonDto, val startsAt: String)

internal fun TaskEntity.toDomain(json: Json): TaskItem? {
    val due: TaskDue = when (dueKind) {
        "none" -> TaskDue.None
        "date" -> TaskDue.Day(dueDate ?: return null)
        "datetime" -> TaskDue.Moment(dueAt ?: return null)
        "lesson" -> {
            val stored = lesson?.let { runCatching { json.decodeFromString(StoredTaskLesson.serializer(), it) }.getOrNull() }
                ?: return null
            TaskDue.OnLesson(stored.lesson.toDomain(serverStart = parseMoment(stored.startsAt)) ?: return null)
        }
        else -> return null
    }
    return TaskItem(
        clientId = clientId,
        serverId = serverId,
        title = title,
        notes = notes,
        due = due,
        reminder = TaskReminder.of(reminder, reminderAt),
        completedAt = completedAt,
        createdAt = createdAt,
        version = version,
        carryOver = carryOver,
        shared = shared?.let { raw ->
            runCatching { json.decodeFromString(TaskSharedDto.serializer(), raw) }.getOrNull()?.toDomain()
        },
    )
}

internal fun TaskItem.toEntity(owner: String, json: Json, snoozedUntil: java.time.Instant? = null): TaskEntity {
    val due = due
    return TaskEntity(
        ownerUserId = owner,
        clientId = clientId,
        serverId = serverId,
        title = title,
        notes = notes,
        dueKind = when (due) {
            TaskDue.None -> "none"
            is TaskDue.Day -> "date"
            is TaskDue.Moment -> "datetime"
            is TaskDue.OnLesson -> "lesson"
        },
        dueDate = (due as? TaskDue.Day)?.date,
        dueAt = (due as? TaskDue.Moment)?.at,
        lesson = (due as? TaskDue.OnLesson)?.link?.let { json.encodeToString(StoredTaskLesson.serializer(), it.toStored()) },
        reminder = reminder.wireName,
        reminderAt = (reminder as? TaskReminder.At)?.at,
        completedAt = completedAt,
        createdAt = createdAt,
        version = version,
        carryOver = carryOver,
        snoozedUntil = snoozedUntil,
        shared = shared?.let { json.encodeToString(TaskSharedDto.serializer(), it.toWire()) },
    )
}

private fun TaskLessonLink.toStored() = StoredTaskLesson(
    lesson = toWire().copy(
        state = state.wireName,
        movedFrom = movedFrom?.let { TaskLessonOriginDto(it.day.toString(), it.pairNumber, it.timeStart) },
    ),
    startsAt = formatMoment(startsAt),
)

internal class TaskSyncCodec(private val json: Json) {
    private val outboxSerializer = ListSerializer(TaskOutboxOperation.serializer())
    private val idsSerializer = MapSerializer(String.serializer(), Long.serializer())

    fun outbox(raw: String?): List<TaskOutboxOperation> =
        raw?.let { runCatching { json.decodeFromString(outboxSerializer, it) }.getOrNull() }.orEmpty()

    fun outbox(value: List<TaskOutboxOperation>): String = json.encodeToString(outboxSerializer, value)

    fun serverIds(raw: String?): Map<String, Long> =
        raw?.let { runCatching { json.decodeFromString(idsSerializer, it) }.getOrNull() }.orEmpty()

    fun serverIds(value: Map<String, Long>): String = json.encodeToString(idsSerializer, value)
}
