package org.bonchhub.community.core.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class InstantOrderingTest {
    private val converters = Converters()

    private fun stored(instant: Instant): String =
        checkNotNull(converters.instantToString(instant))

    private fun stored(isoText: String): String = stored(Instant.parse(isoText))

    @Test
    fun `the fraction is always written, whether the instant has one or not`() {
        assertEquals("2026-08-17T18:05:00.000Z", stored("2026-08-17T18:05:00Z"))
        assertEquals("2026-08-17T18:05:00.250Z", stored("2026-08-17T18:05:00.250Z"))
    }

    @Test
    fun `a whole second sorts before a fraction of the same second`() {
        assertTrue(stored("2026-08-17T18:05:00Z") < stored("2026-08-17T18:05:00.001Z"))
        assertTrue(
            Instant.parse("2026-08-17T18:05:00Z").toString() >
                Instant.parse("2026-08-17T18:05:00.001Z").toString(),
        )
    }

    @Test
    fun `text order is instant order across seconds, minutes and years`() {
        val instants = listOf(
            "2025-12-31T23:59:59.999Z",
            "2026-08-17T18:04:59.500Z",
            "2026-08-17T18:05:00Z",
            "2026-08-17T18:05:00.001Z",
            "2026-08-17T18:05:07Z",
        ).map(Instant::parse)

        assertEquals(
            instants.sorted().map { stored(it) },
            instants.map { stored(it) }.sorted(),
        )
    }

    @Test
    fun `sub-millisecond precision is dropped rather than making the width vary`() {
        assertEquals("2026-08-17T18:05:00.000Z", stored("2026-08-17T18:05:00.000000123Z"))
    }

    @Test
    fun `what was written is what is read back`() {
        val instant = Instant.parse("2026-08-17T18:05:00.250Z")
        assertEquals(instant, converters.stringToInstant(converters.instantToString(instant)))
    }

    @Test
    fun `rows written by an older build are still readable`() {
        assertEquals(
            Instant.parse("2026-08-17T18:05:00Z"),
            converters.stringToInstant("2026-08-17T18:05:00Z"),
        )
    }
}
