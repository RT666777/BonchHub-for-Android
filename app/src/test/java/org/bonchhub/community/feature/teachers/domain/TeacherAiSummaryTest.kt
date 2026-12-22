package org.bonchhub.community.feature.teachers.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class TeacherAiSummaryTest {
    private val summary = TeacherAiSummary(
        text = "Объясняет понятно.",
        reviewsCount = 12,
        tagsCount = 3,
        generatedAt = Instant.parse("2026-11-28T12:00:00Z"),
    )

    @Test
    fun `a paragraph is shown`() {
        assertEquals(TeacherSummaryBlock.Summary(summary), teacherSummaryBlockOf(summary, reviewCount = 14))
    }

    @Test
    fun `a paragraph outlives the reviews it was built from`() {
        assertEquals(TeacherSummaryBlock.Summary(summary), teacherSummaryBlockOf(summary, reviewCount = 2))
    }

    @Test
    fun `under the minimum the page says how many there are`() {
        assertEquals(TeacherSummaryBlock.NotEnoughReviews(have = 0), teacherSummaryBlockOf(null, reviewCount = 0))
        assertEquals(TeacherSummaryBlock.NotEnoughReviews(have = 4), teacherSummaryBlockOf(null, reviewCount = 4))
    }

    @Test
    fun `enough reviews and no paragraph draws nothing`() {
        assertEquals(TeacherSummaryBlock.Hidden, teacherSummaryBlockOf(null, reviewCount = 5))
        assertEquals(TeacherSummaryBlock.Hidden, teacherSummaryBlockOf(null, reviewCount = 40))
    }

    @Test
    fun `a count below zero is nobody, not a negative number on screen`() {
        assertEquals(TeacherSummaryBlock.NotEnoughReviews(have = 0), teacherSummaryBlockOf(null, reviewCount = -1))
    }
}
