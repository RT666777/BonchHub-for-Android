package org.bonchhub.community.feature.diary.data

import org.bonchhub.community.core.media.StatusEmoji
import org.bonchhub.community.testing.wirePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LeaderboardWireMappingTest {
    private val board = wirePayload(LeaderboardDto.serializer(), "leaderboard.json").toDomain()
    private val entries = board.entries

    @Test
    fun `the ranks the server assigned survive`() {
        assertEquals(listOf(1, 2, 3), entries.map { it.rank })
        assertEquals(listOf(61, 54, 47), entries.map { it.absences })
    }

    @Test
    fun `an anonymised row is kept rather than filtered out`() {
        val hidden = entries[1]

        assertEquals("", hidden.userId)
        assertEquals("Пользователь", hidden.name)
        assertEquals(54, hidden.absences)
    }

    @Test
    fun `a name is joined from the two halves the server sends`() {
        assertEquals("Аркадий Белов", entries.first().name)
    }

    @Test
    fun `a visible row with only half a name keeps the half it has`() {
        assertEquals("Марина", entries[2].name)
    }

    @Test
    fun `nobody matches an anonymised row by accident`() {
        val blankIdMatches = entries.count { it.userId.isEmpty() }

        assertEquals(1, blankIdMatches)
        assertNotEquals("", entries.first().userId)
    }

    @Test
    fun `a blanked avatar is no avatar rather than an empty address`() {
        assertNull(entries[1].avatarUrl)
        assertNull(entries[2].avatarUrl)
        assertEquals("https://example.invalid/media/avatars/3f9c.jpg", entries[0].avatarUrl)
    }

    @Test
    fun `the badge beside a name is read whole`() {
        val badge = entries.first().badges.single()

        assertEquals("absence_champion", badge.id)
        assertEquals("Топ-1 по прогулам", badge.title)
        assertTrue(badge.description.startsWith("Первое место"))
        assertTrue(badge.emoji is StatusEmoji.Custom)
    }

    @Test
    fun `the season is the server's answer and not the phone's calendar`() {
        val season = checkNotNull(board.season)

        assertEquals("2025-2026", season.key)
        assertEquals("2025/26", season.title)
        assertEquals(LocalDate.of(2026, 8, 31), season.endsOn)
        assertTrue(season.isCurrent)
        assertEquals(false, season.isClosed)
    }

    @Test
    fun `a board with no season is still a board`() {
        val legacy = LeaderboardDto(leaderboard = listOf(LeaderboardEntryDto(rank = 1))).toDomain()

        assertNull(legacy.season)
        assertEquals(1, legacy.entries.size)
    }

    @Test
    fun `the season list leads with the one that is running`() {
        val seasons =
            wirePayload(LeaderboardSeasonsDto.serializer(), "leaderboard_seasons.json").toDomain()

        assertEquals(listOf("2025-2026", "2024-2025"), seasons.map { it.season.key })
        assertNull(seasons.first().champion)
        assertEquals(88, seasons[1].champion?.absences)
    }

    @Test
    fun `a champion who hid themselves is named as hidden rather than as nobody`() {
        val seasons =
            wirePayload(LeaderboardSeasonsDto.serializer(), "leaderboard_seasons.json").toDomain()
        val champion = checkNotNull(seasons[1].champion)

        assertEquals(false, champion.isIdentified)
        assertEquals(1, champion.rank)
    }
}
