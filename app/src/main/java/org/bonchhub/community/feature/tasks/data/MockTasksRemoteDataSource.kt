package org.bonchhub.community.feature.tasks.data

import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.mock.MockPair
import org.bonchhub.community.core.mock.MockTimetable
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.tasks.domain.TaskDue
import org.bonchhub.community.feature.tasks.domain.TaskItem
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import org.bonchhub.community.feature.tasks.domain.TaskReminder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MockTasksRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val timetable: MockTimetable,
    private val groups: UserPreferencesRepository,
    private val clock: AppClock,
    private val board: dagger.Lazy<org.bonchhub.community.feature.groupboard.data.MockGroupBoardRemoteDataSource>,
) : TasksRemoteDataSource {
    override val isLive: Boolean = false

    private class Row(var task: TaskItem, var seq: Long, var deleted: Boolean = false)

    private val mutex = Mutex()
    private val rows = LinkedHashMap<String, Row>()
    private var seq = 0L
    private var nextId = 100L
    private var seeded = false

    override suspend fun snapshot(since: Long?): TaskSnapshotDto {
        university.simulateNetworkLatency()
        return mutex.withLock {
            seedIfNeeded()
            val from = since?.takeIf { it <= seq }
            val selected = rows.values
                .filter { if (from != null) it.seq > from else !it.deleted }
                .sortedBy(Row::seq)
            TaskSnapshotDto(tasks = selected.map(::dto), cursor = seq, full = from == null)
        }
    }

    override suspend fun create(body: JsonObject): TaskDto {
        university.simulateNetworkLatency()
        return mutex.withLock {
            val clientId = body.string("clientId") ?: throw TasksException.Refused("client_id", null)
            rows[clientId]?.let { return@withLock dto(it) }
            val task = TaskItem(
                clientId = clientId,
                serverId = nextId++,
                title = "",
                notes = null,
                due = TaskDue.None,
                reminder = TaskReminder.None,
                completedAt = null,
                createdAt = clock.instant(),
                version = 1,
            ).applying(body)
            if (task.title.isBlank()) throw TasksException.Refused("title_required", "У задачи должно быть название.")
            val row = Row(task, ++seq)
            rows[clientId] = row
            dto(row)
        }
    }

    override suspend fun update(serverId: Long, body: JsonObject): TaskDto {
        university.simulateNetworkLatency()
        return mutex.withLock {
            val row = rows.values.firstOrNull { it.task.serverId == serverId && !it.deleted }
                ?: throw TasksException.NotFound()
            val applied = row.task.applying(body)
            row.task = row.task.personalEditOf(applied).copy(version = row.task.version + 1)
            row.seq = ++seq
            dto(row)
        }
    }

    override suspend fun delete(serverId: Long): List<TaskDto> {
        university.simulateNetworkLatency()
        var hiddenPost: Long? = null
        val tombstones = mutex.withLock {
            val row = rows.values.firstOrNull { it.task.serverId == serverId && !it.deleted }
                ?: return@withLock emptyList()
            row.deleted = true
            row.task = row.task.copy(version = row.task.version + 1)
            row.seq = ++seq
            hiddenPost = row.task.shared?.postId
            listOf(dto(row))
        }
        hiddenPost?.let { board.get().hideCopy(it) }
        return tombstones
    }

    suspend fun upsertSharedCopy(postId: Long, title: String, notes: String?, lesson: TaskLessonDto, shared: TaskSharedDto) =
        mutex.withLock {
            seedIfNeeded()
            val clientId = "gp-$postId"
            val link = lesson.toDomain(serverStart = null) ?: return@withLock
            val existing = rows[clientId]
            val base = existing?.task?.takeUnless { existing.deleted } ?: TaskItem(
                clientId = clientId,
                serverId = existing?.task?.serverId ?: nextId++,
                title = title,
                notes = notes,
                due = TaskDue.OnLesson(link),
                reminder = TaskReminder.None,
                completedAt = null,
                createdAt = clock.instant(),
                version = existing?.task?.version ?: 0,
            )
            val task = base.copy(
                title = title,
                notes = notes,
                due = TaskDue.OnLesson(link),
                carryOver = false,
                shared = shared.toDomain(),
                version = base.version + 1,
            )
            rows[clientId] = Row(task, ++seq)
        }

    suspend fun removeSharedCopy(postId: Long) = mutex.withLock {
        val row = rows["gp-$postId"]?.takeUnless { it.deleted } ?: return@withLock
        row.deleted = true
        row.task = row.task.copy(version = row.task.version + 1)
        row.seq = ++seq
    }

    suspend fun deleteForSharing(serverId: Long) = mutex.withLock {
        val row = rows.values.firstOrNull { it.task.serverId == serverId && !it.deleted && it.task.shared == null }
            ?: return@withLock
        row.deleted = true
        row.task = row.task.copy(version = row.task.version + 1)
        row.seq = ++seq
    }

    suspend fun upcomingDemoLessons(): List<TaskLessonLink> {
        val now = clock.instant()
        val today = now.atZone(UniversityZone).toLocalDate()
        return groups.selectedGroup.first()?.let { group ->
            val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            (timetable.week(group.id, monday) + timetable.week(group.id, monday.plusWeeks(1)))
                .flatMap { (date, pairs) -> pairs.filterNot(MockPair::isTimeless).map { date to it } }
                .mapNotNull { (date, pair) -> lessonLink(group.id, group.name, date, pair) }
                .filter { it.startsAt > now }
        }.orEmpty()
    }

    private fun TaskItem.applying(body: JsonObject): TaskItem {
        var task = this
        body.string("title")?.let { task = task.copy(title = it.trim()) }
        if ("notes" in body) task = task.copy(notes = body.string("notes")?.trim()?.ifEmpty { null })
        body.string("dueKind")?.let { kind ->
            val due = when (kind) {
                "date" -> parseDay(body.string("dueDate"))?.let(TaskDue::Day)
                "datetime" -> parseMoment(body.string("dueAt"))?.let(TaskDue::Moment)
                "lesson" -> (body["lesson"] as? JsonObject)?.lessonOrNull()?.let(TaskDue::OnLesson)
                else -> null
            }
            task = task.copy(due = due ?: TaskDue.None)
        }
        body.string("reminder")?.let { task = task.copy(reminder = TaskReminder.of(it, parseMoment(body.string("reminderAt")))) }
        body["isCompleted"]?.jsonPrimitive?.booleanOrNull?.let { completed ->
            if (completed != task.isCompleted) task = task.copy(completedAt = if (completed) clock.instant() else null)
        }
        body["carryOver"]?.jsonPrimitive?.booleanOrNull?.let { task = task.copy(carryOver = it) }
        return task.withCarryRule()
    }

    private fun JsonObject.lessonOrNull(): TaskLessonLink? {
        val groupId = this["groupId"]?.jsonPrimitive?.longOrNull ?: return null
        val wire = TaskLessonDto(
            groupId = groupId,
            groupName = string("groupName"),
            date = string("date") ?: return null,
            pairNumber = string("pairNumber"),
            subject = string("subject") ?: return null,
            type = string("type"),
            timeStart = string("timeStart") ?: return null,
            timeEnd = string("timeEnd"),
            room = string("room"),
            teacher = string("teacher"),
        )
        return wire.toDomain(serverStart = null)
    }

    private fun dto(row: Row): TaskDto {
        val task = row.task
        if (row.deleted) return TaskDto(id = task.serverId ?: 0, clientId = task.clientId, version = task.version, seq = row.seq, deleted = true)
        val due = task.due
        return TaskDto(
            id = task.serverId ?: 0,
            clientId = task.clientId,
            title = task.title,
            notes = task.notes,
            dueKind = when (due) {
                TaskDue.None -> "none"
                is TaskDue.Day -> "date"
                is TaskDue.Moment -> "datetime"
                is TaskDue.OnLesson -> "lesson"
            },
            dueDate = (due as? TaskDue.Day)?.date?.toString(),
            dueAt = due.moment(UniversityZone)?.takeUnless { due is TaskDue.Day }?.let(::formatMoment),
            lesson = (due as? TaskDue.OnLesson)?.link?.let { it.toWire().copy(state = it.state.wireName) },
            reminder = task.reminder.wireName,
            reminderAt = (task.reminder as? TaskReminder.At)?.at?.let(::formatMoment),
            carryOver = task.carryOver,
            completedAt = task.completedAt?.let(::formatMoment),
            createdAt = formatMoment(task.createdAt),
            version = task.version,
            seq = row.seq,
            shared = task.shared?.toWire(),
        )
    }

    private suspend fun seedIfNeeded() {
        if (seeded) return
        seeded = true
        val now = clock.instant()
        val today = now.atZone(UniversityZone).toLocalDate()
        val pairs = groups.selectedGroup.first()?.let { group ->
            val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            (timetable.week(group.id, monday) + timetable.week(group.id, monday.plusWeeks(1)))
                .flatMap { (date, pairs) -> pairs.filterNot(MockPair::isTimeless).map { date to it } }
                .mapNotNull { (date, pair) -> lessonLink(group.id, group.name, date, pair) }
                .filter { it.startsAt > now }
        }.orEmpty()

        fun add(task: TaskItem, serverId: Long) {
            rows[task.clientId] = Row(task.copy(serverId = serverId), ++seq)
        }

        fun task(
            title: String,
            due: TaskDue,
            reminder: TaskReminder = TaskReminder.None,
            notes: String? = null,
            completed: Instant? = null,
            carryOver: Boolean = false,
        ) =
            TaskItem(
                clientId = UUID.nameUUIDFromBytes("demo-task:$title".toByteArray()).toString(),
                serverId = null,
                title = title,
                notes = notes,
                due = due,
                reminder = reminder,
                completedAt = completed,
                createdAt = now.minusSeconds(SEED_AGE_SECONDS - rows.size),
                version = 1,
                carryOver = carryOver,
            )

        add(task("Сдать реферат по истории", TaskDue.Day(today.minusDays(1))), serverId = 1)
        add(
            task(
                "Купить тетрадь для лабораторных",
                TaskDue.Moment(today.atTime(EVENING_HOUR, 0).atZone(UniversityZone).toInstant()),
                TaskReminder.HourBefore,
            ),
            serverId = 2,
        )
        pairs.firstOrNull()?.let { link ->
            add(task("Решить задачи 4–9", TaskDue.OnLesson(link), TaskReminder.EveningBefore, notes = "Стр. 112, задачи со звёздочкой — по желанию"), serverId = 3)
        }
        pairs.drop(1).firstOrNull { it.subject != pairs.first().subject }?.let { link ->
            add(task("Подготовить отчёт", TaskDue.OnLesson(link), TaskReminder.Morning, carryOver = true), serverId = 4)
        }
        add(task("Записаться на физкультуру", TaskDue.None), serverId = 5)
        add(task("Скачать методичку", TaskDue.None, completed = now.minusSeconds(COMPLETED_AGO_SECONDS)), serverId = 6)
    }

    private fun lessonLink(groupId: String, groupName: String, date: LocalDate, pair: MockPair): TaskLessonLink? {
        val id = groupId.toLongOrNull() ?: return null
        return TaskLessonDto(
            groupId = id,
            groupName = groupName,
            date = date.toString(),
            pairNumber = pair.slot.number.toString(),
            subject = pair.subject.substringBefore('(').trim(),
            type = pair.type,
            timeStart = pair.slot.printedStart,
            timeEnd = pair.slot.printedEnd,
            room = pair.room,
            teacher = pair.teacher,
        ).toDomain(serverStart = null)
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)
        ?.takeUnless { it is JsonNull }
        ?.contentOrNull

    private companion object {
        const val EVENING_HOUR = 20
        const val SEED_AGE_SECONDS = 86_400L
        const val COMPLETED_AGO_SECONDS = 3_600L
    }
}
