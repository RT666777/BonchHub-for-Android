package org.bonchhub.community.feature.schedule.domain

import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class LessonPhaseTest {
    private val monday = LocalDate.of(2026, 2, 9)
    private val pair = lesson(start = LocalTime.of(9, 0), end = LocalTime.of(10, 35))

    @Test
    fun `before the start the lesson is ahead and its rail is empty`() {
        val phase = lessonPhase(pair, at(8, 59))

        assertEquals(LessonPhase.Upcoming, phase)
        assertEquals(0f, phase!!.filledFraction)
    }

    @Test
    fun `during the lesson the rail fills by the share gone and the minutes left round up`() {
        val phase = lessonPhase(pair, at(9, 52)) as LessonPhase.Ongoing

        assertEquals(43, phase.minutesLeft)
        assertEquals(52f / 95f, phase.progress, 0.0001f)
    }

    @Test
    fun `the start itself is under way, the end itself is over`() {
        assertEquals(95, (lessonPhase(pair, at(9, 0)) as LessonPhase.Ongoing).minutesLeft)
        assertEquals(LessonPhase.Finished, lessonPhase(pair, at(10, 35)))
    }

    @Test
    fun `the last seconds of a lesson still read a minute, never zero`() {
        val phase = lessonPhase(pair, at(10, 34).withSecond(50)) as LessonPhase.Ongoing

        assertEquals(1, phase.minutesLeft)
    }

    @Test
    fun `a part-minute counts as a whole one`() {
        val phase = lessonPhase(pair, at(9, 52).withSecond(30)) as LessonPhase.Ongoing

        assertEquals(43, phase.minutesLeft)
    }

    @Test
    fun `after the end the rail is full`() {
        assertEquals(1f, lessonPhase(pair, at(18, 0))!!.filledFraction)
    }

    @Test
    fun `another day's lesson has no phase, so it looks as it always has`() {
        assertNull(lessonPhase(pair, LocalDateTime.of(monday.plusDays(1), LocalTime.of(9, 30))))
        assertNull(lessonPhase(pair, LocalDateTime.of(monday.minusDays(1), LocalTime.of(9, 30))))
    }

    @Test
    fun `a lesson with no length has no middle to fill`() {
        assertNull(lessonPhase(lesson(start = null, end = null), at(9, 30)))
        assertNull(lessonPhase(lesson(start = LocalTime.of(9, 0), end = null), at(9, 30)))
        assertNull(lessonPhase(lesson(start = LocalTime.of(9, 0), end = LocalTime.of(9, 0)), at(9, 0)))
    }

    @Test
    fun `phases are kept only for today's lessons`() {
        val tomorrow = pair.copy(id = "tomorrow", date = monday.plusDays(1))

        val phases = lessonPhases(listOf(pair, tomorrow), at(9, 30))

        assertEquals(setOf(pair.id), phases.keys)
    }

    private fun at(hour: Int, minute: Int) = LocalDateTime.of(monday, LocalTime.of(hour, minute))

    private fun lesson(start: LocalTime?, end: LocalTime?) = Lesson(
        id = "first",
        date = monday,
        pairNumber = "1",
        startTime = start,
        endTime = end,
        subject = "Сети связи",
        type = LessonType.LECTURE,
        teachers = listOf("Иванов И. И."),
        rooms = listOf("501"),
    )
}
