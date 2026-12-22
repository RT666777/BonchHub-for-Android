package org.bonchhub.community.feature.tasks.domain

import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class TaskRulesTest {
    private val now = at(17, 12)
    private var counter = 0

    private fun at(day: Int, hour: Int, minute: Int = 0): Instant =
        LocalDateTime.of(2026, 10, day, hour, minute).atZone(UniversityZone).toInstant()

    private fun date(day: Int): LocalDate = LocalDate.of(2026, 10, day)

    private fun task(
        title: String,
        due: TaskDue = TaskDue.None,
        completed: Instant? = null,
        created: Instant = now,
        reminder: TaskReminder = TaskReminder.None,
        carryOver: Boolean = false,
    ): TaskItem {
        counter++
        return TaskItem(
            clientId = "c$counter",
            serverId = counter.toLong(),
            title = title,
            notes = null,
            due = due,
            reminder = reminder,
            completedAt = completed,
            createdAt = created.plusSeconds(counter.toLong()),
            version = 1,
            carryOver = carryOver,
        )
    }

    private fun lesson(
        day: Int,
        start: String,
        subject: String = "Математический анализ",
        type: String = "Практика",
        end: String? = null,
    ) = TaskLessonLink(
        groupId = 55021,
        groupName = "ИКПИ-31",
        day = date(day),
        pairNumber = "2",
        subject = subject,
        type = type,
        timeStart = start,
        timeEnd = end,
        room = "337/2",
        teacher = null,
        startsAt = date(day).atTime(LocalTime.parse(start.replace('.', ':'))).atZone(UniversityZone).toInstant(),
        state = TaskLessonLink.State.OK,
        movedFrom = null,
    )

    private val overdue = task("Просроченная", TaskDue.Moment(at(16, 18)))
    private val todayLater = task("Сегодня вечером", TaskDue.Moment(at(17, 18)))
    private val todayDay = task("Сегодня, весь день", TaskDue.Day(date(17)))
    private val yesterdayDay = task("Вчера, весь день", TaskDue.Day(date(16)))
    private val tomorrow = task("Завтра к паре", TaskDue.OnLesson(lesson(18, "10:45")))
    private val sundayNight = task("В воскресенье ночью", TaskDue.Moment(at(18, 23)))
    private val later = task("Позже", TaskDue.Moment(at(25, 9)))
    private val undated = task("Без срока")
    private val done = task("Сделано", TaskDue.Moment(at(16, 9)), completed = at(17, 10))
    private val all = listOf(later, done, undated, sundayNight, tomorrow, yesterdayDay, todayDay, todayLater, overdue)

    private fun List<TaskListSection>.ids(section: TaskSection) = firstOrNull { it.section == section }?.taskIds.orEmpty()

    @Test
    fun `sections come in their order and an empty one is not shown`() {
        val sections = TaskBuckets.sections(all, TaskListOptions(), now)
        assertEquals(
            listOf(
                TaskSection.Overdue,
                TaskSection.Today,
                TaskSection.Tomorrow,
                TaskSection.Later,
                TaskSection.NoDate,
                TaskSection.Completed,
            ),
            sections.map(TaskListSection::section),
        )
    }

    @Test
    fun `a past moment and yesterday's whole day are both overdue`() {
        val ids = TaskBuckets.sections(all, TaskListOptions(), now).ids(TaskSection.Overdue)
        assertEquals(setOf(overdue.clientId, yesterdayDay.clientId), ids.toSet())
    }

    @Test
    fun `a task due today as a whole day is not late until the day is over`() {
        val sections = TaskBuckets.sections(all, TaskListOptions(), now)
        assertTrue(todayDay.clientId in sections.ids(TaskSection.Today))
        assertFalse(TaskBuckets.isOverdue(todayDay, at(17, 23, 59)))
        assertTrue(TaskBuckets.isOverdue(todayDay, at(18, 0, 1)))
    }

    @Test
    fun `tomorrow is ordered by the hour, the pair at 10 45 before 23 00`() {
        assertEquals(
            listOf(tomorrow.clientId, sundayNight.clientId),
            TaskBuckets.sections(all, TaskListOptions(), now).ids(TaskSection.Tomorrow),
        )
    }

    @Test
    fun `a completed task is only under completed, however late it was`() {
        assertEquals(listOf(done.clientId), TaskBuckets.sections(all, TaskListOptions(), now).ids(TaskSection.Completed))
    }

    @Test
    fun `from a tuesday a friday deadline is this week`() {
        val tuesday = at(13, 12)
        val sections = TaskBuckets.sections(listOf(task("Пятница", TaskDue.Moment(at(16, 9)))), TaskListOptions(), tuesday)
        assertEquals(TaskSection.ThisWeek, sections.single().section)
    }

    @Test
    fun `next monday is later rather than this week`() {
        val tuesday = at(13, 12)
        assertEquals(TaskSection.Later, TaskBuckets.section(task("Пн", TaskDue.Moment(at(19, 9))), tuesday))
    }

    @Test
    fun `completed hidden drops the section`() {
        val sections = TaskBuckets.sections(all, TaskListOptions(showsCompleted = false), now)
        assertTrue(sections.none { it.section == TaskSection.Completed })
    }

    @Test
    fun `only lesson tasks keeps the tasks attached to a pair`() {
        val sections = TaskBuckets.sections(all, TaskListOptions(onlyLessonTasks = true), now)
        assertEquals(listOf(tomorrow.clientId), sections.flatMap(TaskListSection::taskIds))
    }

    @Test
    fun `search reads the pair's subject too, whatever the case and the spaces around it`() {
        val sections = TaskBuckets.sections(all, TaskListOptions(), now, searchText = "  МАТЕМАТ ")
        assertEquals(listOf(tomorrow.clientId), sections.flatMap(TaskListSection::taskIds))
    }

    @Test
    fun `by subject the nearest deadline leads, and tasks without a pair follow`() {
        val physics = task("Лаба", TaskDue.OnLesson(lesson(20, "09:00", subject = "Физика (1)", type = "Лабораторная")))
        val sections = TaskBuckets.sections(all + physics, TaskListOptions(grouping = TaskListOptions.Grouping.BY_SUBJECT), now)
        assertEquals(
            listOf(
                TaskSection.Subject("математический анализ", "Математический анализ"),
                TaskSection.Subject("физика", "Физика (1)"),
                TaskSection.NoDate,
                TaskSection.Completed,
            ),
            sections.map(TaskListSection::section),
        )
    }

    @Test
    fun `the order is total and does not depend on the order tasks arrive in`() {
        val twins = listOf(task("Б"), task("А"))
        assertEquals(
            TaskBuckets.sections(twins, TaskListOptions(), now),
            TaskBuckets.sections(twins.reversed(), TaskListOptions(), now),
        )
    }

    @Test
    fun `the next boundary is the nearest deadline today`() {
        assertEquals(at(17, 18), TaskBuckets.nextBoundary(now, all))
    }

    @Test
    fun `with nothing due today the next boundary is midnight`() {
        assertEquals(at(18, 0), TaskBuckets.nextBoundary(now, listOf(later, undated)))
    }

    @Test
    fun `a lesson's badge counts its open tasks and says when one is late`() {
        val link = lesson(16, "09:00")
        val late = task("Опоздала", TaskDue.OnLesson(link))
        val ticked = task("Сделана", TaskDue.OnLesson(link), completed = now)
        val (lessons, menu) = TaskBuckets.badges(listOf(late, ticked, todayLater, overdue, later), now)
        assertEquals(LessonTaskBadge(open = 1, hasOverdue = true), lessons[link.key])
        assertEquals(MenuTaskBadge(dueToday = 1, overdue = 2), menu)
    }

    @Test
    fun `a pair's sheet lists open tasks first, then by creation`() {
        val link = lesson(19, "10:45")
        val first = task("Первая", TaskDue.OnLesson(link), completed = now)
        val second = task("Вторая", TaskDue.OnLesson(link))
        val third = task("Третья", TaskDue.OnLesson(link))
        assertEquals(
            listOf(second, third, first).map(TaskItem::clientId),
            TaskBuckets.lessonTasks(listOf(first, third, second, undated), link.key).map(TaskItem::clientId),
        )
    }

    @Test
    fun `under six hours to a pair the line is a distance and the tone is soon`() {
        val soon = task("Скоро", TaskDue.OnLesson(lesson(17, "14:10")))
        assertEquals(
            TaskDueLabel(TaskDueLabel.Form.Relative(minutes = 130, isLesson = true), TaskDueLabel.Tone.SOON),
            TaskDueLabel.of(soon, TaskSection.Today, now),
        )
    }

    @Test
    fun `exactly six hours away is an hour, without the day the section already said`() {
        assertEquals(
            TaskDueLabel.Form.At(day = null, time = LocalTime.of(18, 0), isLesson = false),
            TaskDueLabel.of(todayLater, TaskSection.Today, now)?.form,
        )
    }

    @Test
    fun `a minute later it is a distance, and an ordinary task does not say pair`() {
        assertEquals(
            TaskDueLabel.Form.Relative(minutes = 359, isLesson = false),
            TaskDueLabel.of(todayLater, TaskSection.Today, now.plusSeconds(60))?.form,
        )
    }

    @Test
    fun `under tomorrow the day is not repeated`() {
        assertEquals(
            TaskDueLabel.Form.At(day = null, time = LocalTime.of(10, 45), isLesson = true),
            TaskDueLabel.of(tomorrow, TaskSection.Tomorrow, now)?.form,
        )
    }

    @Test
    fun `an overdue task says the day and is red, and no longer says pair`() {
        assertEquals(
            TaskDueLabel(TaskDueLabel.Form.At(DayLabel.Yesterday, LocalTime.of(18, 0), isLesson = false), TaskDueLabel.Tone.OVERDUE),
            TaskDueLabel.of(overdue, TaskSection.Overdue, now),
        )
    }

    @Test
    fun `a whole day under today is the whole day`() {
        assertEquals(TaskDueLabel.Form.AllDay(day = null), TaskDueLabel.of(todayDay, TaskSection.Today, now)?.form)
    }

    @Test
    fun `seconds round up to a minute and a moment passed is now`() {
        assertEquals(1L, TaskDueLabel.minutesUntil(now.plusSeconds(30), now))
        assertEquals(0L, TaskDueLabel.minutesUntil(now.minusSeconds(5), now))
    }

    @Test
    fun `a date in another year carries the year`() {
        assertEquals(
            DayLabel.Date(LocalDate.of(2027, 1, 12), showsYear = true),
            TaskDueLabel.dayLabel(LocalDate.of(2027, 1, 12).atStartOfDay(UniversityZone).toInstant(), now, omitNear = false),
        )
    }

    private val lessonDue = TaskDue.OnLesson(lesson(19, "10:45"))

    @Test
    fun `an hour before the pair`() = assertEquals(at(19, 9, 45), TaskReminder.HourBefore.fireAt(lessonDue))

    @Test
    fun `in the morning of the day it is due`() = assertEquals(at(19, 9), TaskReminder.Morning.fireAt(lessonDue))

    @Test
    fun `at six the evening before`() = assertEquals(at(18, 18), TaskReminder.EveningBefore.fireAt(lessonDue))

    @Test
    fun `a whole-day task has no hour before`() =
        assertNull(TaskReminder.HourBefore.fireAt(TaskDue.Day(date(17))))

    @Test
    fun `with no deadline only a moment of its own reminds`() {
        assertNull(TaskReminder.Morning.fireAt(TaskDue.None))
        assertEquals(now, TaskReminder.At(now).fireAt(TaskDue.None))
    }

    @Test
    fun `custom without its moment is no reminder`() = assertEquals(TaskReminder.None, TaskReminder.of("custom", null))

    @Test
    fun `the plan skips completed tasks and lays the alarm for the nearest moment`() {
        val a = task("А", lessonDue, reminder = TaskReminder.HourBefore)
        val b = task("Б", lessonDue, reminder = TaskReminder.EveningBefore)
        val c = task("В", lessonDue, reminder = TaskReminder.Morning, completed = now)
        assertEquals(at(18, 18), TaskReminderPlan.next(listOf(a, b, c), emptyMap(), now))
    }

    @Test
    fun `what is owed is after the last delivery and not after now, once per task`() {
        val a = task("А", lessonDue, reminder = TaskReminder.HourBefore)
        val snoozed = mapOf(a.clientId to at(19, 10, 30))
        val owed = TaskReminderPlan.due(listOf(a), snoozed, since = at(19, 9, 40), now = at(19, 10, 31))
        assertEquals(listOf(TaskReminderMoment(a.clientId, at(19, 10, 30), isSnooze = true)), owed)
        assertTrue(TaskReminderPlan.due(listOf(a), emptyMap(), since = at(19, 9, 45), now = at(19, 10)).isEmpty())
    }

    @Test
    fun `a snooze of a task ticked since reminds of nothing`() {
        val a = task("А", reminder = TaskReminder.None, completed = now)
        assertNull(TaskReminderPlan.next(listOf(a), mapOf(a.clientId to at(17, 13)), now))
    }

    @Test
    fun `a far reminder is approached in halves and the last short leg is laid for the moment itself`() {
        assertEquals(at(18, 9), TaskReminderPlan.alarmAt(target = at(19, 9), now = at(17, 9)))
        assertEquals(at(17, 9, 30), TaskReminderPlan.alarmAt(target = at(17, 10), now = at(17, 9)))
        assertEquals(at(17, 9, 15), TaskReminderPlan.alarmAt(target = at(17, 9, 15), now = at(17, 9)))
    }

    @Test
    fun `no leg can be late past the reminder it leads to`() {
        var now = at(17, 9)
        val target = at(20, 9)
        while (now < target) {
            val laid = TaskReminderPlan.alarmAt(target, now)
            val latest = laid.plus(java.time.Duration.between(now, laid).multipliedBy(3).dividedBy(4))
            if (laid == target) {
                assertTrue(java.time.Duration.between(target, latest) <= java.time.Duration.ofMinutes(12))
                break
            }
            assertTrue(latest < target)
            now = latest
        }
    }

    @Test
    fun `a pair ends at its published end, else 95 minutes after it starts`() {
        assertEquals(at(19, 12, 20), lesson(19, "10:45", end = "12.20").endsAt())
        assertEquals(at(19, 12, 20), lesson(19, "10:45").endsAt())
        assertEquals(at(19, 12, 20), lesson(19, "10:45", end = "09:00").endsAt())
    }

    @Test
    fun `a carried task wakes the alarm after its pair, before a later reminder`() {
        val carried = task("А", TaskDue.OnLesson(lesson(17, "13:00", end = "14:35")), reminder = TaskReminder.EveningBefore, carryOver = true)
        assertEquals(at(17, 14, 38), TaskReminderPlan.next(listOf(carried), emptyMap(), now))
        assertTrue(TaskReminderPlan.carryCheckDue(listOf(carried), since = at(17, 14, 30), now = at(17, 14, 40)))
        assertFalse(TaskReminderPlan.carryCheckDue(listOf(carried), since = at(17, 14, 38), now = at(17, 14, 50)))
    }

    @Test
    fun `a done task, and one without the flag, wake nothing after the pair`() {
        val pair = TaskDue.OnLesson(lesson(17, "13:00", end = "14:35"))
        val done = task("А", pair, completed = now, carryOver = true)
        val plain = task("Б", pair)
        assertNull(TaskReminderPlan.next(listOf(done, plain), emptyMap(), now))
    }

    @Test
    fun `carrying over belongs to a pair, and another deadline drops it`() {
        val carried = task("А", TaskDue.OnLesson(lesson(19, "10:45")), carryOver = true)
        val moved = carried.copy(due = TaskDue.Day(date(20))).withCarryRule()
        assertFalse(moved.carryOver)
        assertEquals(setOf(TaskField.DUE, TaskField.CARRY_OVER), TaskField.changed(carried, moved))
    }

    @Test
    fun `a fresh switch is not undone by an echo, and without an edit queued the server decides`() {
        val local = task("А", TaskDue.OnLesson(lesson(19, "10:45")), carryOver = true)
        val server = local.copy(carryOver = false, version = 9)
        assertEquals(setOf(TaskField.CARRY_OVER), TaskField.changed(server, local))
        assertTrue(TaskField.merge(server, local, keeping = setOf(TaskField.CARRY_OVER)).carryOver)
        assertFalse(TaskField.merge(server, local, keeping = emptySet()).carryOver)
    }

    @Test
    fun `the pair's key does not split subgroups, case, spacing or the kind's two spellings`() {
        val fromLink = lesson(19, "10:45", subject = "Иностранный язык (1)", type = "Практические занятия").key
        val fromSchedule = TaskLessonKey(55021, date(19), " 2", "иностранный  язык", "Практика")
        assertEquals(fromLink, fromSchedule)
    }

    @Test
    fun `a card of the timetable is keyed the way its task is`() {
        val card = org.bonchhub.community.feature.schedule.domain.model.Lesson(
            id = "55021|2026-10-19|2|Иностранный язык (1)",
            date = date(19),
            pairNumber = "2",
            startTime = LocalTime.of(10, 45),
            endTime = LocalTime.of(12, 20),
            subject = "Иностранный язык (1)",
            type = LessonType.PRACTICE,
            teachers = listOf("Смирнова А. В."),
            rooms = listOf("337/2"),
        )
        val task = lesson(19, "10:45", subject = "Иностранный язык", type = "Практическое занятие")
        assertEquals(task.key, TaskLessonKey.of(card, "55021"))
    }

    @Test
    fun `ё is е in a subject`() = assertEquals(subjectKey("Ёмкость сетей"), subjectKey("емкость  СЕТЕЙ"))

    @Test
    fun `the kind is read whoever wrote it`() {
        assertEquals(LessonType.PRACTICE, lessonTypeOfWire("Практика"))
        assertEquals(LessonType.PRACTICE, lessonTypeOfWire("Практические занятия"))
        assertEquals(LessonType.EXAM, lessonTypeOfWire("Зачет/Экзамен"))
        assertEquals(LessonType.LAB, lessonTypeOfWire("Лабораторная работа"))
        assertEquals(LessonType.OTHER, lessonTypeOfWire("Другое"))
    }

    @Test
    fun `every kind this app writes reads back as itself`() {
        LessonType.entries.filterNot { it.isAssessment }
            .forEach { assertEquals(it, lessonTypeOfWire(it.wireName)) }
    }

    @Test
    fun `the three assessments are one kind on the wire, as on iOS`() {
        listOf(LessonType.EXAM, LessonType.CREDIT, LessonType.GRADED_CREDIT)
            .forEach { assertEquals("Зачет/Экзамен", it.wireName) }
    }

    @Test
    fun `the next pair of the same subject and kind, not just the next of the subject`() {
        val current = lesson(19, "10:45")
        val lecture = lesson(20, "09:00", type = "Лекция")
        val practice = lesson(21, "13:00", type = "Практические занятия")
        assertEquals(practice, nextOccurrence(current, listOf(lecture, practice), now))
    }

    @Test
    fun `suggestions are the nearest pair of each subject`() {
        val a = lesson(19, "09:00", subject = "Физика")
        val b = lesson(19, "10:45")
        val c = lesson(20, "09:00", subject = "Физика (2)")
        assertEquals(listOf(a, b), quickTaskLessons(listOf(a, b, c)))
    }

    private fun queueOf(vararg operations: TaskOutboxOperation) =
        operations.fold(emptyList<TaskOutboxOperation>(), TaskOutboxOperation::coalesced)

    @Test
    fun `an edit of a task not sent yet dissolves into its creation`() {
        val queue = queueOf(
            TaskOutboxOperation.Create("a"),
            TaskOutboxOperation.Create("b"),
            TaskOutboxOperation.Patch("b", setOf(TaskField.TITLE)),
        )
        assertEquals(listOf(TaskOutboxOperation.Create("a"), TaskOutboxOperation.Create("b")), queue)
    }

    @Test
    fun `the head may be in flight and is never touched`() {
        val queue = queueOf(TaskOutboxOperation.Create("a"), TaskOutboxOperation.Patch("a", setOf(TaskField.TITLE)))
        assertEquals(TaskOutboxOperation.Patch("a", setOf(TaskField.TITLE)), queue.last())
    }

    @Test
    fun `edits of one task merge into one`() {
        val queue = queueOf(
            TaskOutboxOperation.Create("a"),
            TaskOutboxOperation.Patch("a", setOf(TaskField.TITLE)),
            TaskOutboxOperation.Patch("a", setOf(TaskField.COMPLETION)),
        )
        assertEquals(
            listOf(TaskOutboxOperation.Create("a"), TaskOutboxOperation.Patch("a", setOf(TaskField.TITLE, TaskField.COMPLETION))),
            queue,
        )
    }

    @Test
    fun `deleting a task the server never saw leaves no trace of it`() {
        val queue = queueOf(
            TaskOutboxOperation.Create("a"),
            TaskOutboxOperation.Create("b"),
            TaskOutboxOperation.Delete("b"),
        )
        assertEquals(listOf(TaskOutboxOperation.Create("a")), queue)
    }

    @Test
    fun `deleting the task in flight follows its creation`() {
        val queue = queueOf(
            TaskOutboxOperation.Create("a"),
            TaskOutboxOperation.Patch("a", setOf(TaskField.TITLE)),
            TaskOutboxOperation.Delete("a"),
        )
        assertEquals(listOf(TaskOutboxOperation.Create("a"), TaskOutboxOperation.Delete("a")), queue)
    }

    @Test
    fun `the outbox survives a restart`() {
        val json = Json
        val serializer = ListSerializer(TaskOutboxOperation.serializer())
        val queue = listOf(
            TaskOutboxOperation.Patch("x", setOf(TaskField.DUE, TaskField.NOTES)),
            TaskOutboxOperation.Delete("y"),
        )
        assertEquals(queue, json.decodeFromString(serializer, json.encodeToString(serializer, queue)))
    }

    @Test
    fun `a waiting creation is every field, and the head's own fields are settled by its answer`() {
        val queue = listOf(TaskOutboxOperation.Patch("a", setOf(TaskField.TITLE)), TaskOutboxOperation.Create("b"))
        assertEquals(TaskField.entries.toSet(), TaskOutboxOperation.pendingFields(queue, "b"))
        assertEquals(emptySet<TaskField>(), TaskOutboxOperation.pendingFields(queue, "a", excludingHead = true))
    }

    @Test
    fun `an echo of the old state does not untick a fresh tick, and the rest is the server's`() {
        val local = task("Своё название", TaskDue.Day(date(17)), completed = now)
        val server = local.copy(title = "Название с сервера", completedAt = null, version = 5)
        val merged = TaskField.merge(server, local, keeping = setOf(TaskField.COMPLETION))
        assertEquals(now, merged.completedAt)
        assertEquals("Название с сервера", merged.title)
        assertEquals(5, merged.version)
        assertEquals(setOf(TaskField.TITLE, TaskField.COMPLETION), TaskField.changed(server, local))
    }

    @Test
    fun `a ticked row stays where it stood until the holds are released`() {
        val sections = TaskBuckets.sections(all, TaskListOptions(), now)
        val hold = positionOf(sections, todayLater.clientId)!!
        val ticked = all.map { if (it == todayLater) it.copy(completedAt = now) else it }
        val settled = TaskBuckets.sections(ticked, TaskListOptions(), now)
        val held = applyHolds(settled, mapOf(todayLater.clientId to hold), ticked.map(TaskItem::clientId).toSet())
        assertEquals(sections.ids(TaskSection.Today), held.ids(TaskSection.Today))
        assertFalse(todayLater.clientId in held.ids(TaskSection.Completed))
    }

    @Test
    fun `a held row whose section emptied gets its section back in its place`() {
        val only = task("Одна", TaskDue.Moment(at(18, 9)))
        val sections = TaskBuckets.sections(listOf(only, later), TaskListOptions(), now)
        val hold = positionOf(sections, only.clientId)!!
        val ticked = listOf(only.copy(completedAt = now), later)
        val held = applyHolds(TaskBuckets.sections(ticked, TaskListOptions(), now), mapOf(only.clientId to hold), setOf(only.clientId, later.clientId))
        assertEquals(listOf(TaskSection.Tomorrow, TaskSection.Later, TaskSection.Completed), held.map(TaskListSection::section))
    }

    @Test
    fun `a hold of a task deleted since is dropped`() {
        val sections = TaskBuckets.sections(listOf(later), TaskListOptions(), now)
        val held = applyHolds(sections, mapOf("gone" to TaskHold(TaskSection.Today, 0)), setOf(later.clientId))
        assertEquals(sections, held)
    }
}
