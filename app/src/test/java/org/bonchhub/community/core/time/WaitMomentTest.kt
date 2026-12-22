package org.bonchhub.community.core.time

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class WaitMomentTest {
    private val now = Instant.parse("2026-09-19T09:00:00Z")

    @Test
    fun `under a minute is counted in seconds, never zero`() {
        assertEquals(WaitMoment.InSeconds(42), waitMoment(now.plusSeconds(42), now))
        assertEquals(WaitMoment.InSeconds(1), waitMoment(now.plusMillis(200), now))
        assertEquals(WaitMoment.InSeconds(1), waitMoment(now.minusSeconds(30), now))
    }

    @Test
    fun `59 and a half seconds is a minute, not «60 секунд»`() {
        assertEquals(WaitMoment.InMinutes(1), waitMoment(now.plusMillis(59_500), now))
        assertEquals(WaitMoment.InMinutes(1), waitMoment(now.plusSeconds(60), now))
    }

    @Test
    fun `minutes round up and stop at 59`() {
        assertEquals(WaitMoment.InMinutes(2), waitMoment(now.plusSeconds(61), now))
        assertEquals(WaitMoment.InMinutes(59), waitMoment(now.plusSeconds(59 * 60), now))
        assertEquals(WaitMoment.Today(LocalTime.of(12, 59)), waitMoment(now.plusSeconds(59 * 60 + 30), now))
    }

    @Test
    fun `a longer wait is an hour on a named day in Moscow`() {
        assertEquals(WaitMoment.Today(LocalTime.of(14, 5)), waitMoment(Instant.parse("2026-09-19T11:05:30Z"), now))
        assertEquals(WaitMoment.Tomorrow(LocalTime.of(0, 30)), waitMoment(Instant.parse("2026-09-19T21:30:00Z"), now))
        assertEquals(
            WaitMoment.OnDay(LocalDate.of(2026, 9, 21), LocalTime.of(9, 0)),
            waitMoment(Instant.parse("2026-09-21T06:00:00Z"), now),
        )
    }
}
