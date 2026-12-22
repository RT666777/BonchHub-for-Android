package org.bonchhub.community.feature.schedule.ui

import org.bonchhub.community.feature.lesson.domain.AttendanceMark
import org.bonchhub.community.feature.lesson.domain.AvailableAttendance
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class ScheduleAttendanceBadgeTest {
    private val monday: LocalDate = LocalDate.of(2026, 9, 7)
    private val tuesday: LocalDate = monday.plusDays(1)

    @Test
    fun `a lesson the student was marked present at carries the mark`() {
        val badges = lessonAttendanceBadges(
            lessons = listOf(lesson()),
            available = emptyList(),
            marks = listOf(mark()),
            today = monday,
        )

        assertEquals(LessonAttendanceBadge.MARKED, badges["1"])
    }

    @Test
    fun `the automatic marker is told apart from the student's own button`() {
        val badges = lessonAttendanceBadges(
            lessons = listOf(lesson()),
            available = emptyList(),
            marks = listOf(mark(isAutomatic = true)),
            today = monday,
        )

        assertEquals(LessonAttendanceBadge.MARKED_AUTOMATICALLY, badges["1"])
    }

    @Test
    fun `a lesson with an open button today is offered one`() {
        val badges = lessonAttendanceBadges(
            lessons = listOf(lesson()),
            available = listOf(open()),
            marks = emptyList(),
            today = monday,
        )

        assertEquals(LessonAttendanceBadge.OPEN, badges["1"])
    }

    @Test
    fun `a lesson nothing is known about is absent from the map`() {
        val badges = lessonAttendanceBadges(
            lessons = listOf(lesson()),
            available = emptyList(),
            marks = emptyList(),
            today = monday,
        )

        assertTrue(badges.isEmpty())
    }

    @Test
    fun `a cabinet that has not been asked yet says nothing rather than nothing-is-open`() {
        val badges = lessonAttendanceBadges(
            lessons = listOf(lesson()),
            available = null,
            marks = null,
            today = monday,
        )

        assertTrue(badges.isEmpty())
    }

    @Test
    fun `an open button is never adopted by the same pair on another day`() {
        val badges = lessonAttendanceBadges(
            lessons = listOf(lesson(date = tuesday)),
            available = listOf(open()),
            marks = emptyList(),
            today = monday,
        )

        assertNull(badges["1"])
    }

    @Test
    fun `each lesson of the window is answered for on its own`() {
        val badges = lessonAttendanceBadges(
            lessons = listOf(
                lesson(id = "1"),
                lesson(id = "2", subject = "Физика", start = LocalTime.of(10, 45), end = LocalTime.of(12, 20)),
                lesson(id = "3", date = tuesday, subject = "Химия"),
            ),
            available = listOf(open(subject = "Физика", time = "10:45-12:20")),
            marks = listOf(mark(), mark(subject = "Химия", lessonDate = tuesday, isAutomatic = true)),
            today = monday,
        )

        assertEquals(
            mapOf(
                "1" to LessonAttendanceBadge.MARKED,
                "2" to LessonAttendanceBadge.OPEN,
                "3" to LessonAttendanceBadge.MARKED_AUTOMATICALLY,
            ),
            badges,
        )
    }

    private fun lesson(
        id: String = "1",
        date: LocalDate = monday,
        subject: String = "Высшая математика (лек)",
        start: LocalTime = LocalTime.of(9, 0),
        end: LocalTime = LocalTime.of(10, 35),
    ) = Lesson(
        id = id,
        date = date,
        pairNumber = "1",
        startTime = start,
        endTime = end,
        subject = subject,
        type = LessonType.LECTURE,
        teachers = listOf("Иванов И. И."),
        rooms = listOf("501"),
    )

    private fun open(
        subject: String = "Высшая математика",
        time: String = "09:00-10:35",
    ) = AvailableAttendance(
        raspId = "104523",
        weekId = "12",
        subject = subject,
        time = time,
        type = "Лекция",
    )

    private fun mark(
        subject: String = "Высшая математика",
        lessonTime: String = "09:00-10:35",
        lessonDate: LocalDate = monday,
        isAutomatic: Boolean = false,
    ) = AttendanceMark(
        raspId = "104523",
        weekId = "12",
        subject = subject,
        lessonTime = lessonTime,
        lessonDate = lessonDate,
        isAutomatic = isAutomatic,
        markedAt = LocalDateTime.of(lessonDate, LocalTime.of(9, 4)),
    )
}
