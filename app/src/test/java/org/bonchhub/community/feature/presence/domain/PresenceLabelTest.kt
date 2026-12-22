package org.bonchhub.community.feature.presence.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class PresenceLabelTest {
    private val now = Instant.parse("2026-10-13T09:00:00Z")

    @Test
    fun `online is said as such, whatever was last seen`() {
        assertEquals(PresenceLabel.Online, presenceLabel(UserPresence.Online, now))
        assertEquals(
            PresenceLabel.Online,
            presenceLabel(UserPresence(online = true, lastSeen = now.minusSeconds(7200)), now),
        )
    }

    @Test
    fun `nothing known and a hidden status say nothing`() {
        assertNull(presenceLabel(null, now))
        assertNull(presenceLabel(UserPresence(online = false, lastSeen = null), now))
    }

    @Test
    fun `under a minute is just now, and a clock behind the server's is not the future`() {
        assertEquals(PresenceLabel.JustNow, presenceLabel(offline("2026-10-13T08:59:01Z"), now))
        assertEquals(PresenceLabel.JustNow, presenceLabel(offline("2026-10-13T09:00:30Z"), now))
    }

    @Test
    fun `under an hour counts whole minutes, rounded down`() {
        assertEquals(PresenceLabel.MinutesAgo(1), presenceLabel(offline("2026-10-13T08:59:00Z"), now))
        assertEquals(PresenceLabel.MinutesAgo(42), presenceLabel(offline("2026-10-13T08:17:30Z"), now))
        assertEquals(PresenceLabel.MinutesAgo(59), presenceLabel(offline("2026-10-13T08:00:01Z"), now))
    }

    @Test
    fun `from an hour on, today and yesterday are a time of day in Moscow`() {
        assertEquals(
            PresenceLabel.Today(LocalTime.of(10, 5)),
            presenceLabel(offline("2026-10-13T07:05:40Z"), now),
        )
        assertEquals(
            PresenceLabel.Today(LocalTime.of(1, 30)),
            presenceLabel(offline("2026-10-12T22:30:00Z"), now),
        )
        assertEquals(
            PresenceLabel.Yesterday(LocalTime.of(9, 5)),
            presenceLabel(offline("2026-10-12T06:05:00Z"), now),
        )
    }

    @Test
    fun `older than yesterday is the date alone`() {
        assertEquals(
            PresenceLabel.OnDay(LocalDate.of(2026, 10, 3)),
            presenceLabel(offline("2026-10-03T12:00:00Z"), now),
        )
    }

    private fun offline(lastSeen: String) = UserPresence(online = false, lastSeen = Instant.parse(lastSeen))
}
