package org.bonchhub.community.feature.feed.domain

import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedLessonPickTest {
    private fun link(
        day: LocalDate = LocalDate.of(2025, 10, 27),
        timeStart: String = "10:45",
        subject: String = "Физика",
        type: String = "Лекция",
        room: String? = "513/1",
    ) = TaskLessonLink(
        groupId = 1,
        groupName = "ИКПИ-21",
        day = day,
        pairNumber = "2",
        subject = subject,
        type = type,
        timeStart = timeStart,
        timeEnd = null,
        room = room,
        teacher = null,
        startsAt = Instant.EPOCH,
        state = TaskLessonLink.State.OK,
        movedFrom = null,
    )

    @Test
    fun `a Monday in October`() {
        assertEquals("пн, 27 окт., 10:45", lessonWhenText(LocalDate.of(2025, 10, 27), "10:45"))
    }

    @Test
    fun `May is in the genitive, as the format form has it`() {
        assertEquals("пт, 15 мая, 9:00", lessonWhenText(LocalDate.of(2026, 5, 15), "9:00"))
    }

    @Test
    fun `June and September are abbreviated with a dot`() {
        assertEquals("ср, 10 июн., 10:45", lessonWhenText(LocalDate.of(2026, 6, 10), "10:45"))
        assertEquals("чт, 17 сент., 10:45", lessonWhenText(LocalDate.of(2026, 9, 17), "10:45"))
    }

    @Test
    fun `the quoted lesson is the task's pair as text`() {
        assertEquals(
            FeedLesson(subject = "Физика", kind = "Лекция", time = "пн, 27 окт., 10:45", room = "513/1"),
            feedLessonOf(link()),
        )
    }

    @Test
    fun `a lesson with no room has an empty one`() {
        assertEquals("", feedLessonOf(link(room = null)).room)
    }

    @Test
    fun `nine candidates give eight, the soonest`() {
        val links = (1..9).map { link(day = LocalDate.of(2025, 10, 27).plusDays(it.toLong()), subject = "Предмет $it") }
        val picked = upcomingFeedLessons(links)
        assertEquals(8, picked.size)
        assertEquals((1..8).map { "Предмет $it" }, picked.map { it.subject })
    }

    @Test
    fun `fewer candidates are all taken`() {
        assertEquals(2, upcomingFeedLessons(listOf(link(), link(subject = "Химия"))).size)
    }
}
