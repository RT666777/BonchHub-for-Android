package org.bonchhub.community.feature.diary.ui

import org.bonchhub.community.feature.diary.data.LeaderboardEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LeaderboardSelfTest {
    private fun entry(rank: Int, userId: String) = LeaderboardEntry(
        rank = rank,
        userId = userId,
        name = "Студент $rank",
        avatarUrl = null,
        emoji = null,
        badges = emptyList(),
        absences = 60 - rank,
    )

    private val ranking = listOf(entry(1, "a"), entry(2, "b"), entry(3, "c"))

    @Test
    fun `finds the student's own row in the ranking`() {
        val state = LeaderboardUiState(entries = ranking, selfUserId = "b")

        assertEquals(2, state.selfEntry?.rank)
        assertFalse(state.isSelfUnranked)
    }

    @Test
    fun `an unlinked student is neither ranked nor unranked`() {
        val state = LeaderboardUiState(entries = ranking, selfUserId = null)

        assertNull(state.selfEntry)
        assertFalse(state.isSelfUnranked)
    }

    @Test
    fun `an account missing from the ranking is unranked`() {
        val state = LeaderboardUiState(entries = ranking, selfUserId = "zzz")

        assertNull(state.selfEntry)
        assertTrue(state.isSelfUnranked)
    }

    @Test
    fun `a ranking that has not arrived yet is not an answer`() {
        val state = LeaderboardUiState(entries = null, selfUserId = "b")

        assertNull(state.selfEntry)
        assertFalse(state.isSelfUnranked)
    }
}
