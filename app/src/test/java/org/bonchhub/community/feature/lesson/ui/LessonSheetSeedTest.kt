package org.bonchhub.community.feature.lesson.ui

import org.bonchhub.community.core.datastore.ScheduleLayout
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.schedule.ui.DayContent
import org.bonchhub.community.feature.schedule.ui.DayLoadStatus
import org.bonchhub.community.feature.schedule.ui.ScheduleUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class LessonSheetSeedTest {
    private val monday: LocalDate = LocalDate.of(2026, 9, 7)

    @Test
    fun `the seed is drawn under the id the sheet was opened with`() {
        val seed = seedLessonState(lesson(id = "mon-1"))

        assertEquals("mon-1", seed.lessonId)
        assertEquals("mon-1", seed.lesson?.id)
    }

    @Test
    fun `the teachers are the names the timetable printed, with nothing attached`() {
        val seed = seedLessonState(lesson(teachers = listOf("Ковалёва Н.А.", "Петров И.И.")))

        assertEquals(listOf("Ковалёва Н.А.", "Петров И.И."), seed.teachers.map { it.name })
        assertTrue(seed.teachers.all { it.profile == null })
    }

    @Test
    fun `nothing that has to be fetched is claimed to be known`() {
        val seed = seedLessonState(lesson())

        assertNull(seed.photos)
        assertEquals(false, seed.isMissing)
        assertEquals(false, seed.noteLoaded)
        assertEquals(false, seed.roomIsOnTheMap)
    }

    @Test
    fun `the card is found anywhere in the window, not only on the day on screen`() {
        val state = scheduleState(
            monday to listOf(lesson(id = "mon-1")),
            monday.plusDays(2) to listOf(lesson(id = "wed-1"), lesson(id = "wed-2")),
        )

        assertEquals("wed-2", state.findLesson("wed-2")?.id)
    }

    @Test
    fun `a lesson the week no longer holds is not invented`() {
        val state = scheduleState(monday to listOf(lesson(id = "mon-1")))

        assertNull(state.findLesson("mon-9"))
    }

    private fun lesson(
        id: String = "mon-1",
        teachers: List<String> = listOf("Ковалёва Н.А."),
    ) = Lesson(
        id = id,
        date = monday,
        pairNumber = "1",
        startTime = LocalTime.of(9, 0),
        endTime = LocalTime.of(10, 35),
        subject = "Теория вероятностей (лек)",
        type = LessonType.LECTURE,
        teachers = teachers,
        rooms = listOf("501", "пр. Большевиков 22/2"),
    )

    private fun scheduleState(vararg days: Pair<LocalDate, List<Lesson>>) = ScheduleUiState(
        selectedGroup = null,
        selectedDate = monday,
        weekStart = monday,
        today = monday,
        weekChips = emptyList(),
        window = days.associate { (date, lessons) ->
            date to DayContent(date, lessons, DayLoadStatus.READY)
        },
        nextLessonId = null,
        lessonPhases = emptyMap(),
        notedLessonIds = emptySet(),
        attendanceBadges = emptyMap(),
        courseStandings = emptyMap(),
        layout = ScheduleLayout.DAY,
        isRefreshing = false,
        isInitialised = true,
    )
}
