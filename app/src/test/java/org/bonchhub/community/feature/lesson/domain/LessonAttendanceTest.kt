package org.bonchhub.community.feature.lesson.domain

import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class LessonAttendanceTest {
    private val monday: LocalDate = LocalDate.of(2026, 9, 7)
    private val tuesday: LocalDate = monday.plusDays(1)

    @Test
    fun `the open button in this lesson's slot is this lesson's`() {
        val state = lessonAttendanceState(
            lesson = lesson(),
            available = listOf(open()),
            marks = emptyList(),
            today = monday,
        )

        assertEquals("104523", (state as LessonAttendanceState.Open).attendance.raspId)
    }

    @Test
    fun `a button open in the same slot for another subject is not offered`() {
        val state = lessonAttendanceState(
            lesson = lesson(),
            available = listOf(open(subject = "Физика")),
            marks = emptyList(),
            today = monday,
        )

        assertEquals(LessonAttendanceState.Silent, state)
    }

    @Test
    fun `a subject spelled the timetable's way still matches the cabinet's`() {
        val state = lessonAttendanceState(
            lesson = lesson(subject = "Твёрдотельное моделирование (лаб)"),
            available = listOf(open(subject = "Твердотельное моделирование")),
            marks = emptyList(),
            today = monday,
        )

        assertTrue(state is LessonAttendanceState.Open)
    }

    @Test
    fun `the cabinet's dash is the timetable's dash`() {
        val state = lessonAttendanceState(
            lesson = lesson(),
            available = listOf(open(time = "09:00 – 10:35")),
            marks = emptyList(),
            today = monday,
        )

        assertTrue(state is LessonAttendanceState.Open)
    }

    @Test
    fun `the same pair a week later does not adopt today's open button`() {
        val state = lessonAttendanceState(
            lesson = lesson(date = tuesday),
            available = listOf(open()),
            marks = emptyList(),
            today = monday,
        )

        assertEquals(LessonAttendanceState.Silent, state)
    }

    @Test
    fun `an entry published without a time is never matched`() {
        val state = lessonAttendanceState(
            lesson = lesson(start = null, end = null),
            available = listOf(open()),
            marks = emptyList(),
            today = monday,
        )

        assertEquals(LessonAttendanceState.Silent, state)
    }

    @Test
    fun `a mark outranks an open button`() {
        val state = lessonAttendanceState(
            lesson = lesson(),
            available = listOf(open()),
            marks = listOf(mark()),
            today = monday,
        )

        assertTrue(state is LessonAttendanceState.Marked)
    }

    @Test
    fun `a mark from another day belongs to that day`() {
        val state = lessonAttendanceState(
            lesson = lesson(),
            available = emptyList(),
            marks = listOf(mark(date = tuesday)),
            today = monday,
        )

        assertEquals(LessonAttendanceState.Silent, state)
    }

    @Test
    fun `the exact subject wins over one that merely contains it`() {
        val partial = mark(subject = "Высшая математика и её приложения", automatic = true)
        val exact = mark(subject = "Высшая математика", automatic = false)

        val state = lessonAttendanceState(
            lesson = lesson(),
            available = emptyList(),
            marks = listOf(partial, exact),
            today = monday,
        )

        assertEquals(exact, (state as LessonAttendanceState.Marked).mark)
    }

    @Test
    fun `between equal matches the newer mark stands`() {
        val older = mark(markedAt = monday.atTime(9, 2))
        val newer = mark(markedAt = monday.atTime(9, 20))

        val state = lessonAttendanceState(
            lesson = lesson(),
            available = emptyList(),
            marks = listOf(older, newer),
            today = monday,
        )

        assertEquals(newer, (state as LessonAttendanceState.Marked).mark)
    }

    @Test
    fun `a cabinet that has not been asked is not a cabinet with nothing open`() {
        val state = lessonAttendanceState(
            lesson = lesson(),
            available = null,
            marks = emptyList(),
            today = monday,
        )

        assertEquals(LessonAttendanceState.Unchecked, state)
    }

    @Test
    fun `an unchecked cabinet on another day has nothing to say either way`() {
        val state = lessonAttendanceState(
            lesson = lesson(date = tuesday),
            available = null,
            marks = null,
            today = monday,
        )

        assertEquals(LessonAttendanceState.Silent, state)
    }

    @Test
    fun `a mark on the first pair is claimed, however the cabinet spelled the hour`() {
        val state = lessonAttendanceState(
            lesson = lesson(),
            available = emptyList(),
            marks = listOf(mark(time = "1 (9:00-10:35)")),
            today = monday,
        )

        assertTrue(state is LessonAttendanceState.Marked)
    }

    @Test
    fun `the cabinet's dot is the timetable's colon`() {
        val state = lessonAttendanceState(
            lesson = lesson(),
            available = listOf(open(time = "1 (9.00-10.35)")),
            marks = emptyList(),
            today = monday,
        )

        assertTrue(state is LessonAttendanceState.Open)
    }

    @Test
    fun `a mark stamped with the time it was made claims no lesson`() {
        val state = lessonAttendanceState(
            lesson = lesson(),
            available = emptyList(),
            marks = listOf(mark(time = "08:55")),
            today = monday,
        )

        assertEquals(LessonAttendanceState.Silent, state)
    }

    @Test
    fun `mark_type decides which kind of attendance it was`() {
        assertTrue(isAutomaticMarkType("auto"))
        assertTrue(isAutomaticMarkType("AUTO"))
        assertEquals(false, isAutomaticMarkType("manual"))
        assertEquals(false, isAutomaticMarkType(""))
    }

    private fun lesson(
        date: LocalDate = monday,
        subject: String = "Высшая математика",
        start: LocalTime? = LocalTime.of(9, 0),
        end: LocalTime? = LocalTime.of(10, 35),
    ) = Lesson(
        id = "lesson",
        date = date,
        pairNumber = "1",
        startTime = start,
        endTime = end,
        subject = subject,
        type = LessonType.LECTURE,
        teachers = listOf("Алексеев А.Б."),
        rooms = listOf("501"),
    )

    private fun open(
        subject: String = "Высшая математика",
        time: String = "09:00-10:35",
    ) = AvailableAttendance(
        raspId = "104523",
        weekId = "42",
        subject = subject,
        time = time,
        type = "Лекция",
    )

    private fun mark(
        date: LocalDate = monday,
        subject: String = "Высшая математика",
        automatic: Boolean = false,
        markedAt: LocalDateTime = monday.atTime(9, 5),
        time: String = "09:00-10:35",
    ) = AttendanceMark(
        raspId = "104523",
        weekId = "42",
        subject = subject,
        lessonTime = time,
        lessonDate = date,
        isAutomatic = automatic,
        markedAt = markedAt,
    )
}
