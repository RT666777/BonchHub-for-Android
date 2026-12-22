package org.bonchhub.community.feature.calendarsync.domain

import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class CalendarSyncTest {
    private val monday = LocalDate.of(2026, 11, 23)

    private val words = CalendarEventWords(
        kinds = mapOf(
            LessonType.LECTURE to "лекция",
            LessonType.LAB to "лабораторная",
            LessonType.EXAM to "экзамен",
        ),
        pairNumber = "%1\$s-я пара",
        teacher = "Преподаватель: %1\$s",
        teachers = "Преподаватели: %1\$s",
        group = "Группа: %1\$s",
        note = "Заметка: %1\$s",
        footer = "Календарь ведёт Bonch Hub.",
    )

    private fun context(
        reminder: Int? = null,
        notes: Map<String, String> = emptyMap(),
    ) = CalendarEventContext(
        groupName = "ИКПИ-11",
        reminderMinutes = reminder,
        notes = notes,
        words = words,
        colorOf = { it.ordinal },
        linkOf = { "bonchhub://schedule?date=$it" },
    )

    private fun lesson(
        id: String = "1",
        date: LocalDate = monday,
        start: LocalTime? = LocalTime.of(9, 0),
        end: LocalTime? = LocalTime.of(10, 35),
        subject: String = "Физика (лек)",
        type: LessonType = LessonType.LECTURE,
        teachers: List<String> = listOf("Иванов И.И."),
        pairNumber: String = "1",
    ) = Lesson(
        id = id,
        date = date,
        pairNumber = pairNumber,
        startTime = start,
        endTime = end,
        subject = subject,
        type = type,
        teachers = teachers,
        rooms = listOf("501", "пр. Большевиков 22/2"),
    )

    @Test
    fun `the title is the subject and the kind, and a plain lesson is the subject alone`() {
        assertEquals("Физика · лекция", calendarEventTitle(lesson(), words))
        assertEquals("Физика", calendarEventTitle(lesson(type = LessonType.OTHER), words))
    }

    @Test
    fun `the event carries the pair, the hours, the teachers, the group, the note and the footer`() {
        val event = lesson(teachers = listOf("Иванов И.И.", "Петров П.П."))
            .toCalendarEvent(context(notes = mapOf("1" to "  принести тетрадь ")))

        assertEquals("501/2", event.location)
        assertEquals(
            listOf(
                "1-я пара · 09:00–10:35",
                "Преподаватели: Иванов И.И., Петров П.П.",
                "Группа: ИКПИ-11",
                "",
                "Заметка: принести тетрадь",
                "",
                "Календарь ведёт Bonch Hub.",
            ).joinToString("\n"),
            event.description,
        )
        assertEquals("bonchhub://schedule?date=2026-11-23", event.link)
    }

    @Test
    fun `pair zero is not named and a note of another lesson is not read`() {
        val event = lesson(pairNumber = "0", teachers = emptyList())
            .toCalendarEvent(context(notes = mapOf("2" to "чужое")))

        assertEquals("09:00–10:35\nГруппа: ИКПИ-11\n\nКалендарь ведёт Bonch Hub.", event.description)
    }

    @Test
    fun `a pair with no end lasts an academic pair, and one with no hour is all day`() {
        val open = lesson(end = null).toCalendarEvent(context())
        assertEquals(LocalDateTime.of(monday, LocalTime.of(10, 30)), open.end)

        val backwards = lesson(end = LocalTime.of(8, 0)).toCalendarEvent(context())
        assertEquals(LocalDateTime.of(monday, LocalTime.of(10, 30)), backwards.end)

        val timeless = lesson(start = null, end = null).toCalendarEvent(context())
        assertTrue(timeless.isAllDay)
        assertNull(timeless.end)
    }

    @Test
    fun `equal events have one fingerprint and a changed reminder changes it`() {
        val a = lesson().toCalendarEvent(context(reminder = 15))
        val b = lesson().toCalendarEvent(context(reminder = 15))
        val c = lesson().toCalendarEvent(context(reminder = 30))
        assertEquals(a.fingerprint, b.fingerprint)
        assertNotEquals(a.fingerprint, c.fingerprint)
    }

    @Test
    fun `the calendar is named after the group`() {
        assertEquals("Пары ИКПИ-11", calendarTitle(" ИКПИ-11 ", "Пары"))
        assertEquals("Пары", calendarTitle("", "Пары"))
    }

    @Test
    fun `two weeks at least, the term when it is known, never past the horizon`() {
        assertEquals(listOf(monday, monday.plusWeeks(1)), calendarWeeks(monday, termEnd = null))
        assertEquals(listOf(monday, monday.plusWeeks(1)), calendarWeeks(monday, termEnd = monday.plusDays(3)))

        val term = calendarWeeks(monday, termEnd = LocalDate.of(2027, 1, 31))
        assertEquals(monday, term.first())
        assertEquals(LocalDate.of(2027, 1, 25), term.last())

        val long = calendarWeeks(monday, termEnd = monday.plusYears(2))
        assertEquals(CALENDAR_HORIZON_WEEKS + 1, long.size)
    }

    private val earlier = Instant.parse("2026-11-20T10:00:00Z")
    private val later = Instant.parse("2026-11-21T10:00:00Z")

    @Test
    fun `the cache wins while it is the newer`() {
        val room = listOf(lesson(id = "room"))
        val snapshot = listOf(lesson(id = "snapshot"))
        assertEquals(room, calendarWeekLessons(room, later, snapshot, earlier))
    }

    @Test
    fun `a newer snapshot wins, keeping the cache's assessments it never carries`() {
        val exam = lesson(id = "exam", type = LessonType.EXAM)
        val credit = lesson(id = "credit", type = LessonType.CREDIT)
        val stale = lesson(id = "stale")
        val snapshot = listOf(lesson(id = "snapshot"))

        assertEquals(
            listOf(snapshot.single(), exam, credit),
            calendarWeekLessons(listOf(stale, exam, credit), earlier, snapshot, later),
        )
    }

    @Test
    fun `an empty cache is not a week without lessons unless the snapshot agrees`() {
        assertNull(calendarWeekLessons(emptyList(), later, snapshot = null, snapshotFetchedAt = null))
        assertEquals(emptyList<Lesson>(), calendarWeekLessons(emptyList(), later, emptyList(), earlier))
        assertNull(calendarWeekLessons(room = null, roomFetchedAt = null, snapshot = null, snapshotFetchedAt = null))
        assertEquals(listOf(lesson()), calendarWeekLessons(null, null, listOf(lesson()), later))
    }

    private fun plan(vararg weeks: Pair<LocalDate, List<Lesson>?>) = planCalendar(weeks.toList(), context())

    private fun existing(id: Long, draft: CalendarEventDraft) = ExistingCalendarEvent(id, draft.date, draft.fingerprint)

    @Test
    fun `a pass with nothing changed writes nothing`() {
        val plan = plan(monday to listOf(lesson()))
        val written = plan.events.mapIndexed { index, draft -> existing(index.toLong(), draft) }

        assertTrue(reconcileCalendar(written, plan, monday, groupChanged = false).isEmpty)
    }

    @Test
    fun `a moved lesson is deleted and written again`() {
        val before = lesson().toCalendarEvent(context())
        val plan = plan(monday to listOf(lesson(start = LocalTime.of(10, 45), end = LocalTime.of(12, 20))))

        val changes = reconcileCalendar(listOf(existing(1, before)), plan, monday, groupChanged = false)

        assertEquals(listOf(1L), changes.deletions)
        assertEquals(plan.events, changes.insertions)
    }

    @Test
    fun `a week nothing is known about keeps what it had`() {
        val nextWeek = lesson(date = monday.plusWeeks(1)).toCalendarEvent(context())
        val plan = plan(monday to emptyList(), monday.plusWeeks(1) to null)

        val changes = reconcileCalendar(listOf(existing(1, nextWeek)), plan, monday, groupChanged = false)

        assertTrue(changes.isEmpty)
    }

    @Test
    fun `the past is never touched`() {
        val lastWeek = lesson(date = monday.minusDays(2)).toCalendarEvent(context())
        val plan = plan(monday to emptyList())

        assertTrue(reconcileCalendar(listOf(existing(1, lastWeek)), plan, monday, groupChanged = false).isEmpty)
    }

    @Test
    fun `another group's lessons go from every week, even an unknown one`() {
        val same = lesson().toCalendarEvent(context())
        val farAway = lesson(date = monday.plusWeeks(5)).toCalendarEvent(context())
        val plan = plan(monday to listOf(lesson()))

        val changes = reconcileCalendar(listOf(existing(1, same), existing(2, farAway)), plan, monday, groupChanged = true)

        assertEquals(listOf(1L, 2L), changes.deletions)
        assertEquals(plan.events, changes.insertions)
    }

    @Test
    fun `a duplicate is removed and a missing copy is added`() {
        val draft = lesson().toCalendarEvent(context())
        val twice = plan(monday to listOf(lesson(), lesson(id = "2", subject = "Химия")))

        val changes = reconcileCalendar(
            listOf(existing(1, draft), existing(2, draft), ExistingCalendarEvent(3, monday, fingerprint = null)),
            twice,
            monday,
            groupChanged = false,
        )

        assertEquals(listOf(2L, 3L), changes.deletions)
        assertEquals(listOf("Химия · лекция"), changes.insertions.map { it.title })
    }
}
