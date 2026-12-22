package org.bonchhub.community.feature.tasks.data

import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.tasks.domain.TaskDue
import org.bonchhub.community.feature.tasks.domain.TaskField
import org.bonchhub.community.feature.tasks.domain.TaskItem
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import org.bonchhub.community.feature.tasks.domain.TaskReminder
import org.bonchhub.community.feature.tasks.domain.lessonTypeOfWire
import org.bonchhub.community.testing.wirePayload
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class TaskWireTest {
    private val snapshot = wirePayload(TaskSnapshotDto.serializer(), "tasks_snapshot.json")

    @Test
    fun `a moved pair is read with where it stood`() {
        val task = snapshot.tasks[0].toDomain()!!
        val link = task.lesson!!
        assertEquals(TaskLessonLink.State.MOVED, link.state)
        assertEquals(TaskLessonLink.Origin(LocalDate.of(2026, 10, 19), "2", "10:45"), link.movedFrom)
        assertEquals(7L, task.serverId)
        assertEquals(3, task.version)
    }

    @Test
    fun `the deadline is the server's dueAt, not the published hour`() {
        assertEquals(Instant.parse("2026-10-21T10:00:00Z"), snapshot.tasks[0].toDomain()!!.dueMoment())
    }

    @Test
    fun `the university's practical classes are practice`() =
        assertEquals(LessonType.PRACTICE, lessonTypeOfWire(snapshot.tasks[0].toDomain()!!.lesson!!.type))

    @Test
    fun `the reminder is read`() = assertEquals(TaskReminder.HourBefore, snapshot.tasks[0].toDomain()!!.reminder)

    @Test
    fun `carrying over is read, and a server that does not send it carries nothing`() {
        assertTrue(snapshot.tasks[0].toDomain()!!.carriesOver)
        assertFalse(snapshot.tasks[3].toDomain()!!.carryOver)
    }

    @Test
    fun `a flag under a deadline that is not a pair is dropped on the way in`() {
        val dto = snapshot.tasks[3].copy(carryOver = true)
        assertFalse(dto.toDomain()!!.carryOver)
    }

    @Test
    fun `a tombstone is no task`() {
        assertTrue(snapshot.tasks[1].deleted)
        assertNull(snapshot.tasks[1].toDomain())
    }

    @Test
    fun `an unknown deadline kind is not shown rather than shown wrong`() = assertNull(snapshot.tasks[2].toDomain())

    @Test
    fun `a day, a custom reminder and a completion with microseconds`() {
        val task = snapshot.tasks[3].toDomain()!!
        assertEquals(TaskDue.Day(LocalDate.of(2026, 10, 22)), task.due)
        assertEquals(TaskReminder.At(Instant.parse("2026-10-21T15:30:00Z")), task.reminder)
        assertEquals(Instant.parse("2026-10-18T08:00:00.123456Z"), task.completedAt)
        assertEquals("Шрифт 14", task.notes)
    }

    @Test
    fun `without the server's start a pair starts at its published hour in Moscow`() {
        val link = TaskLessonDto(groupId = 1, date = "2026-10-19", subject = "Физика", timeStart = "10.45")
            .toDomain(serverStart = null)!!
        assertEquals(LocalDate.of(2026, 10, 19).atTime(LocalTime.of(10, 45)).atZone(UniversityZone).toInstant(), link.startsAt)
        assertEquals(Instant.parse("2026-10-19T07:45:00Z"), link.startsAt)
    }

    private val task = TaskItem(
        clientId = "6F0C-UUID",
        serverId = 42,
        title = "Т",
        notes = null,
        due = TaskDue.None,
        reminder = TaskReminder.None,
        completedAt = null,
        createdAt = Instant.parse("2026-10-17T09:00:00Z"),
        version = 1,
    )

    @Test
    fun `an edit sends only its own field`() {
        assertEquals(setOf("title"), taskBody(task, setOf(TaskField.TITLE), creating = false).keys)
    }

    @Test
    fun `a cleared note is an explicit null and the deadline goes whole`() {
        val body = taskBody(task, setOf(TaskField.NOTES, TaskField.DUE), creating = false)
        assertEquals(JsonNull, body["notes"])
        assertEquals("none", body["dueKind"]?.jsonPrimitive?.content)
        assertEquals(JsonNull, body["dueDate"])
        assertEquals(JsonNull, body["dueAt"])
        assertEquals(JsonNull, body["lesson"])
    }

    @Test
    fun `a reminder goes with its moment, null unless it is its own`() {
        val body = taskBody(task.copy(reminder = TaskReminder.Morning), setOf(TaskField.REMINDER), creating = false)
        assertEquals("morning", body["reminder"]?.jsonPrimitive?.content)
        assertEquals(JsonNull, body["reminderAt"])
        val custom = taskBody(
            task.copy(reminder = TaskReminder.At(Instant.parse("2026-10-21T15:30:00.250Z"))),
            setOf(TaskField.REMINDER),
            creating = false,
        )
        assertEquals("2026-10-21T15:30:00Z", custom["reminderAt"]?.jsonPrimitive?.content)
    }

    @Test
    fun `a creation sends the pair whole and its id, and no tick it does not have`() {
        val link = TaskLessonDto(
            groupId = 55021,
            groupName = "ИКПИ-31",
            date = "2026-10-19",
            pairNumber = "2",
            subject = "Математический анализ",
            type = "Практика",
            timeStart = "10:45",
        ).toDomain(serverStart = null)!!
        val body = taskBody(task.copy(due = TaskDue.OnLesson(link)), TaskField.entries.toSet(), creating = true)
        assertEquals("6F0C-UUID", body["clientId"]?.jsonPrimitive?.content)
        val lesson = body["lesson"] as JsonObject
        assertEquals("10:45", lesson["timeStart"]?.jsonPrimitive?.content)
        assertEquals("2026-10-19", lesson["date"]?.jsonPrimitive?.content)
        assertEquals("55021", lesson["groupId"]?.jsonPrimitive?.content)
        assertFalse("state" in lesson)
        assertFalse("isCompleted" in body)
    }

    @Test
    fun `a creation carries over only when asked, and switching it off is an explicit false`() {
        assertFalse("carryOver" in taskBody(task, TaskField.entries.toSet(), creating = true))
        val carried = taskBody(task.copy(carryOver = true), TaskField.entries.toSet(), creating = true)
        assertEquals("true", carried["carryOver"]?.jsonPrimitive?.content)
        val off = taskBody(task, setOf(TaskField.CARRY_OVER), creating = false)
        assertEquals(setOf("carryOver"), off.keys)
        assertEquals("false", off["carryOver"]?.jsonPrimitive?.content)
    }

    @Test
    fun `an untick is sent as false`() {
        val body = taskBody(task, setOf(TaskField.COMPLETION), creating = false)
        assertEquals("false", body["isCompleted"]?.jsonPrimitive?.content)
    }

    @Test
    fun `a missing task is gone, a rule is quoted, and a server error waits`() {
        assertTrue(tasksFailure(ApiException(404, "task_not_found", "Задача не найдена.")) is TasksException.NotFound)
        val refused = tasksFailure(ApiException(400, "title_too_long", "Название — не длиннее 500 символов."))
        assertTrue(refused is TasksException.Refused && refused.isPermanent)
        assertTrue(tasksFailure(ApiException(503)) is TasksException.Unavailable)
        assertTrue(tasksFailure(IOException("offline")) is TasksException.Unavailable)
        assertTrue(tasksFailure(ApiException(401)) is TasksException.SignInRequired)
        assertFalse((tasksFailure(ApiException(401)) as TasksException).isPermanent)
    }
}
