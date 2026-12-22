package org.bonchhub.community.feature.wall.domain

import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class WallDateLabelTest {
    private val now = Instant.parse("2026-09-24T21:30:00Z")

    @Test
    fun `today and yesterday are counted in Moscow`() {
        assertTrue(wallDateLabel(Instant.parse("2026-09-24T21:10:00Z"), now) is WallDateLabel.Today)
        assertTrue(wallDateLabel(Instant.parse("2026-09-24T20:50:00Z"), now) is WallDateLabel.Yesterday)
        assertTrue(wallDateLabel(Instant.parse("2026-09-23T20:50:00Z"), now) is WallDateLabel.ThisYear)
    }

    @Test
    fun `last year carries its year`() {
        assertTrue(wallDateLabel(Instant.parse("2025-12-31T10:00:00Z"), now) is WallDateLabel.Earlier)
    }
}
