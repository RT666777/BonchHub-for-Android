package org.bonchhub.community.feature.teachers.domain

import androidx.compose.runtime.Immutable
import java.time.Instant

@Immutable
data class TeacherAiSummary(
    val text: String,
    val reviewsCount: Int,
    val tagsCount: Int,
    val generatedAt: Instant?,
) {
    companion object {
        const val MINIMUM_REVIEWS = 5
    }
}

sealed interface TeacherSummaryBlock {
    data class Summary(val summary: TeacherAiSummary) : TeacherSummaryBlock

    data class NotEnoughReviews(val have: Int) : TeacherSummaryBlock

    data object Hidden : TeacherSummaryBlock
}

fun teacherSummaryBlockOf(summary: TeacherAiSummary?, reviewCount: Int): TeacherSummaryBlock = when {
    summary != null -> TeacherSummaryBlock.Summary(summary)
    reviewCount < TeacherAiSummary.MINIMUM_REVIEWS -> TeacherSummaryBlock.NotEnoughReviews(reviewCount.coerceAtLeast(0))
    else -> TeacherSummaryBlock.Hidden
}
