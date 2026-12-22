package org.bonchhub.community.feature.awards.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AwardColoursTest {
    private val edges = listOf(
        0xD99A2B, 0xE5822E, 0xE0574A, 0xD63F79, 0x8E2640, 0x9A5BD9, 0x5B5FE0, 0x2F6FD6,
        0x2E9ACB, 0x22A89A, 0x2E9E5B, 0x8FA046, 0x8F5B3B, 0x223A73, 0x3E434C, 0x959DAB,
        0xD9822B, 0x6D48D8, 0x3B7DDB, 0xB5603A,
    )

    private val lightRow = 0xE6E7F5
    private val darkRow = 0x272A34

    @Test
    fun `every edge in the pool reads at body-text contrast on both themes`() {
        edges.forEach { edge ->
            listOf(lightRow, darkRow).forEach { surface ->
                val colour = awardRarityColour(edge, surface)
                assertTrue(
                    "edge ${edge.toString(16)} on ${surface.toString(16)}",
                    contrastRatio(colour, surface) >= MIN_TEXT_CONTRAST,
                )
            }
        }
    }

    @Test
    fun `a colour that already reads is left as it is`() {
        assertEquals(0x223A73, awardRarityColour(0x223A73, lightRow))
    }
}
