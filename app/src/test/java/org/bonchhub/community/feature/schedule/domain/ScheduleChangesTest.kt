package org.bonchhub.community.feature.schedule.domain

import org.bonchhub.community.feature.schedule.domain.model.ChangedLesson
import org.bonchhub.community.feature.schedule.domain.model.LessonField
import org.bonchhub.community.feature.schedule.domain.model.LessonSlot
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.schedule.domain.model.ScheduleChange
import org.bonchhub.community.feature.schedule.domain.model.ScheduleChangeKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ScheduleChangesTest {
    private val monday = LocalDate.of(2026, 3, 2)
    private val detected = Instant.parse("2026-03-01T11:20:33Z")

    private val firstRun = Instant.parse("2026-02-27T09:00:00Z")
    private val secondRun = Instant.parse("2026-03-01T14:30:00Z")

    @Test
    fun `one departure and one arrival in the same slot are a substitution`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(date = monday, pair = "2", subject = "Матанализ", room = "501"),
                addition(date = monday, pair = "2", subject = "Матанализ", room = "305"),
            ),
        )

        val change = merged.single()
        assertEquals(ScheduleChangeKind.REPLACED, change.kind)
        assertEquals("501", change.before?.room)
        assertEquals("305", change.after?.room)
    }

    @Test
    fun `a substitution names only the fields that moved`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(date = monday, pair = "2", subject = "Матанализ", room = "501"),
                addition(
                    date = monday,
                    pair = "2",
                    subject = "Матанализ",
                    room = "305",
                    teacher = "Петрова А.С.",
                ),
            ),
        )

        assertEquals(
            listOf(LessonField.TEACHER, LessonField.ROOM),
            merged.single().diffs.map { it.field },
        )
    }

    @Test
    fun `two arrivals in one slot are not paired with the one departure`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(date = monday, pair = "3", subject = "Схемотехника", room = "118"),
                addition(date = monday, pair = "3", subject = "Схемотехника", room = "120"),
                addition(date = monday, pair = "3", subject = "Схемотехника", room = "122"),
            ),
        )

        assertEquals(3, merged.size)
        assertEquals(0, merged.count { it.kind == ScheduleChangeKind.REPLACED })
        assertEquals(0, merged.count { it.kind == ScheduleChangeKind.MOVED })
    }

    @Test
    fun `the same slot of two different days is two slots`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(date = monday, pair = "2", subject = "Матанализ", room = "501"),
                addition(date = monday.plusWeeks(1), pair = "2", subject = "Матанализ", room = "305"),
            ),
        )

        assertEquals(2, merged.size)
    }

    @Test
    fun `changes the server could not date are never merged`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(date = null, pair = "2", subject = "Матанализ", room = "501"),
                addition(date = null, pair = "2", subject = "Матанализ", room = "305"),
            ),
        )

        assertEquals(2, merged.size)
    }

    @Test
    fun `a slot holding an unrecognised change is left as the server stated it`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(date = monday, pair = "2", subject = "Матанализ", room = "501"),
                addition(date = monday, pair = "2", subject = "Матанализ", room = "305"),
                other(date = monday, pair = "2", subject = "Матанализ"),
            ),
        )

        assertEquals(3, merged.size)
    }

    @Test
    fun `a substitution keeps an end time only one of its halves carried`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(date = monday, pair = "2", subject = "Матанализ", room = "501"),
                addition(date = monday, pair = "2", subject = "Матанализ", room = "305")
                    .copy(timeEnd = ""),
            ),
        )

        assertEquals("10:35", merged.single().timeEnd)
    }

    @Test
    fun `a pair re-published in different words is not a change`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(
                    date = monday,
                    pair = "2",
                    subject = "МАТЕМАТИЧЕСКИЙ АНАЛИЗ",
                    room = "305; 307",
                    teacher = "Иванов Иван Иванович",
                    rawType = "Практические занятия",
                ),
                addition(
                    date = monday,
                    pair = "2",
                    subject = "Математический анализ",
                    room = "307, 305",
                    teacher = "Иванов И.И.",
                    rawType = "Практическое занятие",
                ),
            ),
        )

        assertEquals(emptyList<ScheduleChange>(), merged)
    }

    @Test
    fun `a list of teachers in another order is not a change`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(
                    date = monday,
                    pair = "1",
                    subject = "Элективные дисциплины по физической культуре",
                    room = "Динамит; Ч13В",
                    teacher = "Семенова С.С., Асеев В.В., Цирульников Н.Н.",
                ),
                addition(
                    date = monday,
                    pair = "1",
                    subject = "Элективные дисциплины по физической культуре",
                    room = "Ч13В; Динамит",
                    teacher = "Цирульников Н.Н., Асеев В.В., Семенова С.С.",
                ),
            ),
        )

        assertEquals(emptyList<ScheduleChange>(), merged)
    }

    @Test
    fun `two spellings of one hour are one slot`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(date = monday, pair = "1", subject = "Физика", room = "212")
                    .copy(timeStart = "09.00"),
                addition(date = monday, pair = "1", subject = "Физика", room = "301")
                    .copy(timeStart = "09:00"),
            ),
        )

        assertEquals(ScheduleChangeKind.REPLACED, merged.single().kind)
    }

    @Test
    fun `a modified row that says nothing is dropped`() {
        val merged = reconcileScheduleChanges(
            listOf(
                change(
                    date = monday,
                    pair = "1",
                    kind = ScheduleChangeKind.REPLACED,
                    before = lesson(subject = "Физика", room = "212", teacher = "Соколов В.П."),
                    after = lesson(subject = "Физика", room = "212", teacher = "Соколов Виктор Павлович"),
                ),
            ),
        )

        assertEquals(emptyList<ScheduleChange>(), merged)
    }

    @Test
    fun `an unrecognised kind that says nothing is still shown`() {
        val merged = reconcileScheduleChanges(
            listOf(
                change(
                    date = monday,
                    pair = "1",
                    kind = ScheduleChangeKind.OTHER,
                    before = lesson(subject = "Физика", room = "212"),
                    after = lesson(subject = "Физика", room = "212"),
                ),
            ),
        )

        assertEquals(ScheduleChangeKind.OTHER, merged.single().kind)
    }

    @Test
    fun `a slot described twice is the state it was left in`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(date = monday, pair = "2", subject = "Матанализ", room = "501", at = firstRun),
                addition(date = monday, pair = "2", subject = "Матанализ", room = "305", at = firstRun),
                removal(date = monday, pair = "2", subject = "Матанализ", room = "305", at = secondRun),
                addition(date = monday, pair = "2", subject = "Матанализ", room = "410", at = secondRun),
            ),
        )

        val change = merged.single()
        assertEquals(ScheduleChangeKind.REPLACED, change.kind)
        assertEquals("501", change.before?.room)
        assertEquals("410", change.after?.room)
        assertEquals(secondRun, change.detectedAt)
    }

    @Test
    fun `a slot that ends where it started announces nothing`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(date = monday, pair = "2", subject = "Матанализ", room = "501", at = firstRun),
                addition(date = monday, pair = "2", subject = "Матанализ", room = "501", at = secondRun),
            ),
        )

        assertEquals(emptyList<ScheduleChange>(), merged)
    }

    @Test
    fun `a pair cancelled after it was moved is a cancellation`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(date = monday, pair = "2", subject = "Матанализ", room = "501", at = firstRun),
                addition(date = monday, pair = "2", subject = "Матанализ", room = "305", at = firstRun),
                removal(date = monday, pair = "2", subject = "Матанализ", room = "305", at = secondRun),
            ),
        )

        val change = merged.single()
        assertEquals(ScheduleChangeKind.REMOVED, change.kind)
        assertEquals("501", change.before?.room)
    }

    @Test
    fun `a subgroup split in one run leaves the whole slot alone`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(date = monday, pair = "3", subject = "Схемотехника", room = "118", at = firstRun),
                addition(date = monday, pair = "3", subject = "Схемотехника", room = "120", at = secondRun),
                addition(date = monday, pair = "3", subject = "Схемотехника", room = "122", at = secondRun),
            ),
        )

        assertEquals(3, merged.size)
    }

    @Test
    fun `a pair that left one day and arrived on another is one move`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(date = monday, pair = "1", subject = "Физика", room = "212"),
                addition(date = monday.plusDays(2), pair = "3", subject = "Физика", room = "301"),
            ),
        )

        val move = merged.single()
        assertEquals(ScheduleChangeKind.MOVED, move.kind)
        assertEquals(monday.plusDays(2), move.date)
        assertEquals(LessonSlot(monday, "1", "09:00"), move.origin)
        assertEquals(listOf(LessonField.ROOM), move.diffs.map { it.field })
    }

    @Test
    fun `a move takes the nearest slot the lesson reappeared in`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(date = monday, pair = "1", subject = "Физика", room = "212"),
                addition(date = monday, pair = "4", subject = "Физика", room = "301"),
                addition(date = monday.plusDays(4), pair = "1", subject = "Физика", room = "410"),
            ),
        )

        val move = merged.single { it.kind == ScheduleChangeKind.MOVED }
        assertEquals(monday, move.date)
        assertEquals("4", move.pairNumber)
        assertEquals(ScheduleChangeKind.ADDED, merged.single { it !== move }.kind)
    }

    @Test
    fun `an arrival answers one departure only`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(date = monday, pair = "1", subject = "Физика", room = "212"),
                removal(date = monday.plusDays(1), pair = "1", subject = "Физика", room = "212"),
                addition(date = monday, pair = "4", subject = "Физика", room = "301"),
            ),
        )

        assertEquals(1, merged.count { it.kind == ScheduleChangeKind.MOVED })
        assertEquals(1, merged.count { it.kind == ScheduleChangeKind.REMOVED })
    }

    @Test
    fun `a lesson that reappeared in another week is not a move`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(date = monday, pair = "1", subject = "Физика", room = "212"),
                addition(date = monday.plusWeeks(1), pair = "3", subject = "Физика", room = "301"),
            ),
        )

        assertEquals(
            listOf(ScheduleChangeKind.ADDED, ScheduleChangeKind.REMOVED),
            merged.map { it.kind }.sortedBy { it.name },
        )
    }

    @Test
    fun `a departure and an arrival of different lessons stay apart`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(date = monday, pair = "1", subject = "Физика", room = "212"),
                addition(date = monday, pair = "4", subject = "Философия", room = "410"),
            ),
        )

        assertEquals(
            listOf(ScheduleChangeKind.ADDED, ScheduleChangeKind.REMOVED),
            merged.map { it.kind }.sortedBy { it.name },
        )
    }

    @Test
    fun `a move is matched on the lesson however the university spelled it`() {
        val merged = reconcileScheduleChanges(
            listOf(
                removal(date = monday, pair = "1", subject = "ФИЗИКА.", room = "212"),
                addition(date = monday, pair = "4", subject = "Физика", room = "212"),
            ),
        )

        val move = merged.single()
        assertEquals(ScheduleChangeKind.MOVED, move.kind)
        assertTrue(move.diffs.isEmpty())
    }

    @Test
    fun `a day already lived through is no longer news`() {
        val ahead = scheduleChangesStillAhead(
            listOf(
                addition(date = monday.minusDays(1), pair = "1", subject = "Химия", room = "111"),
                addition(date = monday, pair = "2", subject = "Физика", room = "212"),
                addition(date = monday.plusDays(1), pair = "1", subject = "Философия", room = "410"),
            ),
            today = monday,
        )

        assertEquals(listOf("Физика", "Философия"), ahead.map { it.subject })
    }

    @Test
    fun `today is kept whole, hour by hour it is not`() {
        val friday = monday.plusDays(4)
        val ahead = scheduleChangesStillAhead(
            listOf(
                addition(date = monday, pair = "1", subject = "Физика", room = "212"),
                addition(date = friday, pair = "1", subject = "Химия", room = "111"),
            ),
            today = friday,
        )

        assertEquals(listOf("Химия"), ahead.map { it.subject })
    }

    @Test
    fun `an undated change is kept, having no day to be behind`() {
        val ahead = scheduleChangesStillAhead(
            listOf(addition(date = null, pair = "1", subject = "Консультация", room = "307")),
            today = monday,
        )

        assertEquals(1, ahead.size)
    }

    @Test
    fun `the days still ahead come first, in the order they will happen`() {
        val days = groupScheduleChanges(
            listOf(
                addition(date = monday.plusDays(3), pair = "1", subject = "Физика", room = "212"),
                addition(date = monday.plusDays(1), pair = "1", subject = "Философия", room = "410"),
            ),
            today = monday,
        )

        assertEquals(listOf(monday.plusDays(1), monday.plusDays(3)), days.map { it.date })
    }

    @Test
    fun `days already past follow, most recent first`() {
        val days = groupScheduleChanges(
            listOf(
                addition(date = monday.plusDays(1), pair = "1", subject = "Физика", room = "212"),
                addition(date = monday.minusDays(9), pair = "1", subject = "Химия", room = "111"),
                addition(date = monday.minusDays(2), pair = "1", subject = "Философия", room = "410"),
            ),
            today = monday,
        )

        assertEquals(
            listOf(monday.plusDays(1), monday.minusDays(2), monday.minusDays(9)),
            days.map { it.date },
        )
    }

    @Test
    fun `today is still ahead of itself`() {
        val days = groupScheduleChanges(
            listOf(
                addition(date = monday, pair = "1", subject = "Физика", room = "212"),
                addition(date = monday.minusDays(1), pair = "1", subject = "Химия", room = "111"),
            ),
            today = monday,
        )

        assertEquals(listOf(monday, monday.minusDays(1)), days.map { it.date })
    }

    @Test
    fun `an undated change sorts last, under a heading of its own`() {
        val days = groupScheduleChanges(
            listOf(
                addition(date = null, pair = "1", subject = "Консультация", room = "307"),
                addition(date = monday.minusDays(4), pair = "1", subject = "Химия", room = "111"),
            ),
            today = monday,
        )

        assertEquals(listOf(monday.minusDays(4), null), days.map { it.date })
    }

    @Test
    fun `a day is read in the order the pairs happen`() {
        val day = groupScheduleChanges(
            listOf(
                addition(date = monday, pair = "10", subject = "Физика", room = "212"),
                addition(date = monday, pair = "2", subject = "Химия", room = "111"),
                addition(date = monday, pair = "", subject = "Консультация", room = "307"),
            ),
            today = monday,
        ).single()

        assertEquals(
            listOf("Химия", "Физика", "Консультация"),
            day.changes.map { it.subject },
        )
    }

    private fun removal(
        date: LocalDate?,
        pair: String,
        subject: String,
        room: String,
        teacher: String = "Иванов И.И.",
        rawType: String = "Лекция",
        at: Instant = detected,
    ) = change(
        date = date,
        pair = pair,
        kind = ScheduleChangeKind.REMOVED,
        before = lesson(subject, room, teacher, rawType),
        at = at,
    )

    private fun addition(
        date: LocalDate?,
        pair: String,
        subject: String,
        room: String,
        teacher: String = "Иванов И.И.",
        rawType: String = "Лекция",
        at: Instant = detected,
    ) = change(
        date = date,
        pair = pair,
        kind = ScheduleChangeKind.ADDED,
        after = lesson(subject, room, teacher, rawType),
        at = at,
    )

    private fun other(date: LocalDate?, pair: String, subject: String) =
        change(date, pair, ScheduleChangeKind.OTHER, before = lesson(subject, "501"))

    private fun change(
        date: LocalDate?,
        pair: String,
        kind: ScheduleChangeKind,
        before: ChangedLesson? = null,
        after: ChangedLesson? = null,
        at: Instant = detected,
    ) = ScheduleChange(
        id = "$date|$pair|$kind|$at|${before?.room}|${after?.room}|${before?.teacher}|${after?.teacher}",
        date = date,
        pairNumber = pair,
        timeStart = "09:00",
        timeEnd = "10:35",
        kind = kind,
        before = before,
        after = after,
        detectedAt = at,
    )

    private fun lesson(
        subject: String,
        room: String,
        teacher: String = "Иванов И.И.",
        rawType: String = "Лекция",
    ) = ChangedLesson(
        subject = subject,
        teacher = teacher,
        room = room,
        type = LessonType.fromRawServerType(rawType),
        rawType = rawType,
    )
}
