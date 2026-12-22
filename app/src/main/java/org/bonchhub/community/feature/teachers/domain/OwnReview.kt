package org.bonchhub.community.feature.teachers.domain

import androidx.compose.runtime.Immutable
import java.time.Instant
import java.time.LocalDate

@Immutable
data class ReviewContent(
    val text: String,
    val rating: Int,
    val isAnonymous: Boolean,
) {
    fun normalized(): ReviewContent = copy(text = text.trim())
}

@Immutable
data class OwnTeacherReview(
    val id: Int,
    val teacherId: Int,
    val content: ReviewContent,
    val authorName: String,
    val createdOn: LocalDate?,
    val isEdited: Boolean,
)

enum class CreateBlockReason {
    RECENTLY_DELETED,

    DAILY_LIMIT,
}

@Immutable
data class CreateBlock(val reason: CreateBlockReason, val availableAt: Instant)

@Immutable
data class ReviewLimits(
    val editsPerDay: Int,
    val editsLeft: Int,
    val editAvailableAt: Instant?,
    val createBlock: CreateBlock?,
    val recreateCooldownHours: Int,
) {
    fun canEdit(now: Instant): Boolean =
        editsLeft > 0 || (editAvailableAt != null && !editAvailableAt.isAfter(now))

    fun activeCreateBlock(now: Instant): CreateBlock? = createBlock?.takeIf { it.availableAt.isAfter(now) }

    companion object {
        val Unknown = ReviewLimits(
            editsPerDay = 0,
            editsLeft = 1,
            editAvailableAt = null,
            createBlock = null,
            recreateCooldownHours = 24,
        )
    }
}

fun OwnTeacherReview.asListed(listedOn: LocalDate?, fallbackDate: LocalDate) = TeacherReview(
    id = id,
    authorName = authorName,
    rating = content.rating,
    date = createdOn ?: listedOn ?: fallbackDate,
    text = content.text,
    isEdited = isEdited,
)

fun List<TeacherReview>.withOwnFirst(own: OwnTeacherReview?, fallbackDate: LocalDate): List<TeacherReview> {
    if (own == null) return this
    val listed = firstOrNull { it.id == own.id }
    return listOf(own.asListed(listed?.date, fallbackDate)) + filterNot { it.id == own.id }
}

@Immutable
data class OwnReviewSnapshot(
    val teacherId: Int,
    val review: OwnTeacherReview?,
    val limits: ReviewLimits,
)

sealed interface ReviewRefusal {
    data class AlreadyReviewed(val reviewId: Int?) : ReviewRefusal
    data class EditLimit(val limit: Int?, val availableAt: Instant?) : ReviewRefusal
    data class CreateLimit(val limit: Int?, val availableAt: Instant?) : ReviewRefusal
    data class RecentlyDeleted(val availableAt: Instant?) : ReviewRefusal
    data object NotFound : ReviewRefusal
    data object NotAuthor : ReviewRefusal
    data object SignInRequired : ReviewRefusal
    data class Refused(val message: String) : ReviewRefusal
    data object Unavailable : ReviewRefusal
}

class ReviewRefusedException(val refusal: ReviewRefusal) : Exception(refusal.toString())

fun CreateBlock.asRefusal(): ReviewRefusal = when (reason) {
    CreateBlockReason.RECENTLY_DELETED -> ReviewRefusal.RecentlyDeleted(availableAt)
    CreateBlockReason.DAILY_LIMIT -> ReviewRefusal.CreateLimit(limit = null, availableAt = availableAt)
}
