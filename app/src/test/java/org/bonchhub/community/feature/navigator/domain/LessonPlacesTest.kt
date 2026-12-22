package org.bonchhub.community.feature.navigator.domain

import org.bonchhub.community.feature.navigator.data.NavigatorAssetsTest
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class LessonPlacesTest {
    private val map = NavigatorAssetsTest.graph
    private val places = NavigatorAssetsTest.directory
    private val locator = ScheduleRoomLocator(map)

    private fun resolve(vararg rooms: String): String? = resolveLessonPlace(rooms.toList(), locator)?.id?.value

    @Test
    fun `a room written with its wing is that room`() {
        assertEquals("k1-401", resolve("401/1"))
        assertEquals("k2-401", resolve("401/2"))
    }

    @Test
    fun `a number that is in both wings resolves to nothing without the wing`() {
        assertNull(resolve("401"))
        val failure = locator.locate("401") as ScheduleRoomLocator.Result.Missing
        assertEquals(ScheduleRoomLocator.Failure.AmbiguousWing, failure.failure)
    }

    @Test
    fun `a wing written apart from the number applies to it`() {
        assertEquals("k1-401", resolve("401", "пр. Большевиков", "22/1"))
    }

    @Test
    fun `a lesson at another address is not on this plan`() {
        assertNull(resolve("наб. реки Мойки 61"))
        assertEquals(
            ScheduleRoomLocator.Failure.OtherCampus,
            (locator.locate("наб. реки Мойки 61") as ScheduleRoomLocator.Result.Missing).failure,
        )
        assertNull(resolve("Спортивные площадки"))
    }

    @Test
    fun `two real rooms in one lesson resolve to neither`() {
        assertNull(resolve("401/1", "501/2"))
    }

    @Test
    fun `one room written twice is still one place`() {
        assertEquals("k2-501", resolve("501/2", "ауд. 501/2"))
    }

    private val today = LocalDate.of(2026, 9, 14)
    private fun at(time: String) = LocalDateTime.of(today, LocalTime.parse(time))

    private fun lesson(id: String, from: String?, to: String?, room: String, date: LocalDate = today) = Lesson(
        id = id,
        date = date,
        pairNumber = "1",
        startTime = from?.let(LocalTime::parse),
        endTime = to?.let(LocalTime::parse),
        subject = "Физика",
        type = LessonType.LECTURE,
        teachers = emptyList(),
        rooms = listOf(room),
    )

    private fun context(lessons: List<Lesson>, now: LocalDateTime) = NavigatorLessonContext.of(lessons, now) { lesson ->
        resolveLessonPlace(lesson.rooms, locator)?.let { places.place(it.id) }
    }

    private val day = listOf(
        lesson("a", "09:00", "10:35", "401/1"),
        lesson("b", "10:45", "12:20", "501/2"),
        lesson("c", "13:00", "14:35", "205/1"),
    )

    @Test
    fun `before the first pair there is a next one and no current one`() {
        val context = context(day, at("08:00"))
        assertNull(context.current)
        assertEquals("k1-401", context.next?.place?.id?.value)
    }

    @Test
    fun `during a pair its room is where the student is, and the next pair is ahead`() {
        val context = context(day, at("09:10"))
        assertEquals("k1-401", context.current?.place?.id?.value)
        assertEquals("k2-501", context.next?.place?.id?.value)
    }

    @Test
    fun `a pair that has only just ended still says where the student is`() {
        assertEquals("k1-401", context(day, at("10:40")).current?.place?.id?.value)
        assertNull(context(day, at("15:00")).current)
    }

    @Test
    fun `a pair with no time, on another day or in no room of the plan is skipped`() {
        val lessons = listOf(
            lesson("x", null, null, "401/1"),
            lesson("y", "12:00", "13:35", "401/1", date = today.plusDays(1)),
            lesson("z", "12:00", "13:35", "401"),
        )
        val context = context(lessons, at("11:00"))
        assertNull(context.current)
        assertNull(context.next)
    }

    @Test
    fun `a room found by the locator is a place of the directory`() {
        assertTrue(listOf("401/1", "501/2", "205/1").all { resolve(it) != null })
    }
}
