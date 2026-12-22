package org.bonchhub.community.feature.feed.domain

import org.bonchhub.community.feature.wall.domain.PostMediaRef
import org.bonchhub.community.feature.wall.domain.WallException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

data class FeedDraftContent(
    val text: String,
    val photoCount: Int,
    val media: List<PostMediaRef?>,
    val pollOptions: List<String>?,
    val lesson: FeedLesson?,
)

@Serializable
data class FeedFrozenSettings(
    @SerialName("audience") val audience: FeedAudience,
    @SerialName("replyPolicy") val replyPolicy: FeedReplyPolicy,
    @SerialName("pollOptions") val pollOptions: List<String>?,
    @SerialName("pollDuration") val pollDuration: FeedPollDuration,
    @SerialName("lesson") val lesson: FeedLesson?,
)

private fun FeedDraftContent.hasAttachments(): Boolean = photoCount > 0 || pollOptions != null || lesson != null

fun isDraftEmpty(c: FeedDraftContent): Boolean = cleanFeedBody(c.text).isEmpty() && !c.hasAttachments()

fun canPublishNew(c: FeedDraftContent): Boolean =
    !isDraftEmpty(c) &&
        feedBodyProblem(c.text, c.hasAttachments()) != FeedBodyProblem.TOO_LONG &&
        (c.pollOptions == null || pollProblem(c.pollOptions) == null)

fun hasEdits(c: FeedDraftContent, original: FeedPost): Boolean =
    cleanFeedBody(c.text) != original.body || c.media != original.photos.map { it.mediaRef }

fun canSaveEdit(c: FeedDraftContent, original: FeedPost): Boolean {
    val cleaned = cleanFeedBody(c.text)
    return hasEdits(c, original) &&
        feedTextLength(cleaned) <= FEED_POST_MAX_LENGTH &&
        (cleaned.isNotEmpty() || c.photoCount > 0 || original.poll != null || original.lesson != null)
}

fun needsFollowUpEdit(isRetry: Boolean, sentBody: String, sentMedia: List<PostMediaRef>, answered: FeedPost): Boolean =
    isRetry && (cleanFeedBody(answered.body) != sentBody || answered.photos.map { it.mediaRef } != sentMedia)

fun isOutcomeUnknown(error: Exception): Boolean = error is WallException.Unavailable

sealed interface FeedCounterState {
    data object Hidden : FeedCounterState
    data class Ring(val fraction: Float) : FeedCounterState

    data class Warning(val remaining: Int) : FeedCounterState
    data class Over(val excess: Int) : FeedCounterState
}

private const val COUNTER_WARNING_THRESHOLD = 20

fun counterState(text: String): FeedCounterState {
    val used = feedTextLength(cleanFeedBody(text))
    val remaining = FEED_POST_MAX_LENGTH - used
    return when {
        used == 0 -> FeedCounterState.Hidden
        remaining > COUNTER_WARNING_THRESHOLD -> FeedCounterState.Ring(used.toFloat() / FEED_POST_MAX_LENGTH)
        remaining >= 0 -> FeedCounterState.Warning(remaining)
        else -> FeedCounterState.Over(-remaining)
    }
}
