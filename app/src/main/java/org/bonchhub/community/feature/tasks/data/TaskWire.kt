package org.bonchhub.community.feature.tasks.data

import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.core.time.parseLessonTime
import org.bonchhub.community.feature.groupboard.data.GroupAttachmentDto
import org.bonchhub.community.feature.groupboard.data.toDomain
import org.bonchhub.community.feature.tasks.domain.TaskDue
import org.bonchhub.community.feature.tasks.domain.TaskField
import org.bonchhub.community.feature.tasks.domain.TaskItem
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import org.bonchhub.community.feature.tasks.domain.TaskReminder
import org.bonchhub.community.feature.tasks.domain.TaskShared
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit

interface TasksApi {
    @GET("tasks")
    suspend fun snapshot(@Query("since") since: Long?): TaskSnapshotDto

    @POST("tasks")
    suspend fun create(@Body body: JsonObject): TaskDto

    @PATCH("tasks/{id}")
    suspend fun update(@Path("id") id: Long, @Body body: JsonObject): TaskDto

    @DELETE("tasks/{id}")
    suspend fun delete(@Path("id") id: Long): TaskDeletionDto
}

@Serializable
data class TaskLessonOriginDto(
    val date: String,
    val pairNumber: String? = null,
    val timeStart: String? = null,
)

@Serializable
data class TaskLessonDto(
    val groupId: Long,
    val groupName: String? = null,
    val date: String,
    val pairNumber: String? = null,
    val subject: String,
    val type: String? = null,
    val timeStart: String,
    val timeEnd: String? = null,
    val room: String? = null,
    val teacher: String? = null,
    val state: String? = null,
    val movedFrom: TaskLessonOriginDto? = null,
)

@Serializable
data class TaskDto(
    val id: Long,
    val clientId: String,
    val title: String? = null,
    val notes: String? = null,
    val dueKind: String? = null,
    val dueDate: String? = null,
    val dueAt: String? = null,
    val lesson: TaskLessonDto? = null,
    val reminder: String? = null,
    val reminderAt: String? = null,
    val carryOver: Boolean? = null,
    val completedAt: String? = null,
    val createdAt: String? = null,
    val version: Int,
    val seq: Long = 0,
    val deleted: Boolean = false,
    val shared: TaskSharedDto? = null,
)

@Serializable
data class TaskSharedDto(
    val postId: Long,
    val groupId: Long,
    val authorName: String? = null,
    val authorRole: String? = null,
    val subgroup: Int? = null,
    val attachments: List<GroupAttachmentDto>? = null,
    val canEdit: Boolean? = null,
)

fun TaskSharedDto.toDomain() = TaskShared(
    postId = postId,
    groupId = groupId,
    authorName = authorName?.trim()?.ifEmpty { null },
    authorRole = authorRole,
    subgroup = subgroup?.takeIf { it in 1..MAX_SUBGROUP },
    attachments = attachments.orEmpty().map(GroupAttachmentDto::toDomain),
    canEdit = canEdit == true,
)

fun TaskShared.toWire() = TaskSharedDto(
    postId = postId,
    groupId = groupId,
    authorName = authorName,
    authorRole = authorRole,
    subgroup = subgroup,
    attachments = attachments.map { attachment ->
        GroupAttachmentDto(
            id = attachment.id,
            kind = attachment.kind,
            fileName = attachment.fileName,
            size = attachment.size,
            mimeType = attachment.mimeType,
            url = attachment.url,
            previewUrl = attachment.previewUrl,
            width = attachment.width,
            height = attachment.height,
        )
    },
    canEdit = canEdit,
)

private const val MAX_SUBGROUP = 4

@Serializable
data class TaskSnapshotDto(
    val tasks: List<TaskDto>,
    val cursor: Long,
    val full: Boolean,
)

@Serializable
data class TaskDeletionDto(val deleted: List<TaskDto> = emptyList())

@Serializable
data class TaskFrameDto(val type: String, val task: TaskDto? = null)

fun TaskDto.toDomain(): TaskItem? {
    if (deleted) return null
    val title = title ?: return null
    val due: TaskDue = when (dueKind ?: "none") {
        "none" -> TaskDue.None
        "date" -> TaskDue.Day(parseDay(dueDate) ?: return null)
        "datetime" -> TaskDue.Moment(parseMoment(dueAt) ?: return null)
        "lesson" -> TaskDue.OnLesson(lesson?.toDomain(serverStart = parseMoment(dueAt)) ?: return null)
        else -> return null
    }
    return TaskItem(
        clientId = clientId,
        serverId = id,
        title = title,
        notes = notes,
        due = due,
        reminder = TaskReminder.of(reminder, parseMoment(reminderAt)),
        completedAt = parseMoment(completedAt),
        createdAt = parseMoment(createdAt) ?: Instant.EPOCH,
        version = version,
        carryOver = carryOver == true,
        shared = shared?.toDomain(),
    ).withCarryRule()
}

fun TaskLessonDto.toDomain(serverStart: Instant?): TaskLessonLink? {
    val day = parseDay(date) ?: return null
    return TaskLessonLink(
        groupId = groupId,
        groupName = groupName,
        day = day,
        pairNumber = pairNumber.orEmpty(),
        subject = subject,
        type = type.orEmpty(),
        timeStart = timeStart,
        timeEnd = timeEnd,
        room = room,
        teacher = teacher,
        startsAt = serverStart
            ?: parseLessonTime(timeStart)?.let { day.atTime(it).atZone(UniversityZone).toInstant() }
            ?: day.atStartOfDay(UniversityZone).toInstant(),
        state = TaskLessonLink.State.of(state),
        movedFrom = movedFrom?.let { origin ->
            parseDay(origin.date)?.let { TaskLessonLink.Origin(it, origin.pairNumber.orEmpty(), origin.timeStart) }
        },
    )
}

fun TaskLessonLink.toWire(): TaskLessonDto = TaskLessonDto(
    groupId = groupId,
    groupName = groupName,
    date = day.toString(),
    pairNumber = pairNumber,
    subject = subject,
    type = type,
    timeStart = timeStart,
    timeEnd = timeEnd,
    room = room,
    teacher = teacher,
)

fun taskBody(task: TaskItem, fields: Set<TaskField>, creating: Boolean): JsonObject = buildJsonObject {
    if (creating) put("clientId", task.clientId)
    if (TaskField.TITLE in fields) put("title", task.title)
    if (TaskField.NOTES in fields) put("notes", task.notes)
    if (TaskField.DUE in fields) putDue(task.due)
    if (TaskField.REMINDER in fields) {
        put("reminder", task.reminder.wireName)
        put("reminderAt", (task.reminder as? TaskReminder.At)?.at?.let(::formatMoment))
    }
    if (TaskField.COMPLETION in fields) {
        if (!creating || task.isCompleted) put("isCompleted", task.isCompleted)
    }
    if (TaskField.CARRY_OVER in fields) {
        if (!creating || task.carryOver) put("carryOver", task.carryOver)
    }
}

private fun JsonObjectBuilder.putDue(due: TaskDue) {
    val kind = when (due) {
        TaskDue.None -> "none"
        is TaskDue.Day -> "date"
        is TaskDue.Moment -> "datetime"
        is TaskDue.OnLesson -> "lesson"
    }
    put("dueKind", kind)
    put("dueDate", (due as? TaskDue.Day)?.date?.toString())
    put("dueAt", (due as? TaskDue.Moment)?.at?.let(::formatMoment))
    val lesson = (due as? TaskDue.OnLesson)?.link?.toWire()
    if (lesson == null) {
        put("lesson", JsonNull)
    } else {
        putJsonObject("lesson") {
            put("groupId", lesson.groupId)
            put("groupName", lesson.groupName)
            put("date", lesson.date)
            put("pairNumber", lesson.pairNumber)
            put("subject", lesson.subject)
            put("type", lesson.type)
            put("timeStart", lesson.timeStart)
            put("timeEnd", lesson.timeEnd)
            put("room", lesson.room)
            put("teacher", lesson.teacher)
        }
    }
}

fun formatMoment(moment: Instant): String = moment.truncatedTo(ChronoUnit.SECONDS).toString()

fun parseMoment(raw: String?): Instant? {
    val text = raw?.trim()?.takeIf(String::isNotEmpty) ?: return null
    return try {
        Instant.parse(text)
    } catch (_: DateTimeParseException) {
        try {
            OffsetDateTime.parse(text).toInstant()
        } catch (_: DateTimeParseException) {
            try {
                LocalDateTime.parse(text).toInstant(ZoneOffset.UTC)
            } catch (_: DateTimeParseException) {
                null
            }
        }
    }
}

fun parseDay(raw: String?): LocalDate? = try {
    raw?.trim()?.takeIf(String::isNotEmpty)?.let(LocalDate::parse)
} catch (_: DateTimeParseException) {
    null
}
