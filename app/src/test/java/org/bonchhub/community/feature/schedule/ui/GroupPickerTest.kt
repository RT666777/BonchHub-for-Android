package org.bonchhub.community.feature.schedule.ui

import org.bonchhub.community.feature.schedule.domain.model.Faculty
import org.bonchhub.community.feature.schedule.domain.model.StudyGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupPickerTest {
    private val ikt11 = StudyGroup("1", "ИКТ-11")
    private val ikt12 = StudyGroup("2", "ИКТ-12")
    private val ikt13 = StudyGroup("3", "ИКТ-13")
    private val ikt14 = StudyGroup("4", "ИКТ-14")
    private val ikt15 = StudyGroup("5", "ИКТ-15")
    private val faculties = listOf(Faculty("ИКСС", listOf(ikt11, ikt12, ikt13, ikt14, ikt15)))

    @Test
    fun `starred groups lead, in the order they were starred`() {
        val state = picker(favorites = listOf(ikt14, ikt12), recents = emptyList())

        assertEquals(listOf(ikt14, ikt12), state.favoriteGroups)
    }

    @Test
    fun `a starred group is not listed again among the recents, and only a few recents are shown`() {
        val state = picker(favorites = listOf(ikt12), recents = listOf(ikt11, ikt12, ikt13, ikt14, ikt15))

        assertEquals(listOf(ikt11, ikt13, ikt14), state.recentGroups)
        assertEquals(VISIBLE_RECENT_GROUPS, state.recentGroups.size)
    }

    @Test
    fun `while searching the shortcuts step aside but every row keeps its star`() {
        val state = picker(favorites = listOf(ikt12), recents = listOf(ikt11), query = "12")

        assertTrue(state.favoriteGroups.isEmpty())
        assertTrue(state.recentGroups.isEmpty())
        assertEquals(setOf("2"), state.favoriteIds)
        assertEquals(listOf(ikt12), state.faculties.single().groups)
    }

    @Test
    fun `a search that finds nothing is not a catalogue still loading`() {
        val state = picker(favorites = emptyList(), recents = emptyList(), query = "ЗЗЗ")

        assertTrue(!state.isLoading && !state.hasResults && !state.hasShortcuts)
    }

    @Test
    fun `a group is found however its name is spaced, cased or keyed`() {
        for (query in listOf("икт 12", "ИКТ12", "икт-12", " икт  12 ", "brn-12", "ИКТ_12")) {
            val state = picker(favorites = emptyList(), recents = emptyList(), query = query)
            assertEquals(query, listOf(ikt12), state.faculties.single().groups)
        }
    }

    @Test
    fun `the closest name comes first inside a faculty`() {
        val ikt121 = StudyGroup("6", "ИКТ-121")
        val state = groupPickerState(
            faculties = listOf(Faculty("ИКСС", listOf(ikt121, ikt12))),
            favoriteGroups = emptyList(),
            recentGroups = emptyList(),
            selectedGroupId = null,
            query = "икт 12",
        )

        assertEquals(listOf(ikt12, ikt121), state.faculties.single().groups)
    }

    private fun picker(favorites: List<StudyGroup>, recents: List<StudyGroup>, query: String = "") =
        groupPickerState(
            faculties = faculties,
            favoriteGroups = favorites,
            recentGroups = recents,
            selectedGroupId = null,
            query = query,
        )
}
