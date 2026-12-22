package org.bonchhub.community.feature.lesson.domain

import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class LessonTimingTest {
    private val day: LocalDate = LocalDate.of(2026, 9, 7)

    @Test
    fun `a lesson under way is running rather than upcoming`() {
        assertEquals(LessonTiming.Running, timingAt(LocalTime.of(9, 10)))
    }

    @Test
    fun `it starts running on the minute and stops on the minute`() {
        assertEquals(LessonTiming.Running, timingAt(LocalTime.of(9, 0)))
        assertEquals(LessonTiming.Ended, timingAt(LocalTime.of(10, 35)))
    }

    @Test
    fun `within the hour the minutes are the answer`() {
        assertEquals(LessonTiming.StartsIn(25), timingAt(LocalTime.of(8, 36)))
    }

    @Test
    fun `the last seconds do not read as zero minutes`() {
        assertEquals(LessonTiming.StartsIn(1), timingAt(LocalTime.of(8, 59, 30)))
    }

    @Test
    fun `further off than an hour the date says it`() {
        assertEquals(LessonTiming.Upcoming, timingAt(LocalTime.of(7, 0)))
    }

    @Test
    fun `an entry with no slot has nothing to say`() {
        val timing = lessonTiming(
            lesson = lesson(start = null, end = null),
            now = day.atTime(9, 10),
        )

        assertEquals(LessonTiming.Unknown, timing)
    }

    @Test
    fun `a start with no end never becomes a lesson that does not finish`() {
        val timing = lessonTiming(lesson = lesson(end = null), now = day.atTime(9, 10))

        assertEquals(LessonTiming.Unknown, timing)
    }

    private fun timingAt(time: LocalTime) = lessonTiming(lesson = lesson(), now = day.atTime(time))

    private fun lesson(
        start: LocalTime? = LocalTime.of(9, 0),
        end: LocalTime? = LocalTime.of(10, 35),
    ) = Lesson(
        id = "lesson",
        date = day,
        pairNumber = "1",
        startTime = start,
        endTime = end,
        subject = "Высшая математика",
        type = LessonType.LECTURE,
        teachers = emptyList(),
        rooms = listOf("501"),
    )
}
