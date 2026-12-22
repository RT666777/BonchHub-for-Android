package org.bonchhub.community.feature.feed.domain

import java.time.Duration
import java.time.Instant

fun FeedPoll.isClosed(now: Instant): Boolean =
    isClosedOnServer || (closesAt != null && !now.isBefore(closesAt))

sealed interface FeedPollDeadline {
    data object None : FeedPollDeadline
    data object Closed : FeedPollDeadline
    data object LessThanHour : FeedPollDeadline
    data class Hours(val n: Int) : FeedPollDeadline
    data class Days(val n: Int) : FeedPollDeadline
}

fun pollDeadline(poll: FeedPoll, now: Instant): FeedPollDeadline {
    val closesAt = poll.closesAt ?: return if (poll.isClosedOnServer) FeedPollDeadline.Closed else FeedPollDeadline.None
    if (poll.isClosed(now)) return FeedPollDeadline.Closed
    val hours = Duration.between(now, closesAt).seconds / 3_600
    return when {
        hours < 1 -> FeedPollDeadline.LessThanHour
        hours < 24 -> FeedPollDeadline.Hours(hours.toInt())
        else -> FeedPollDeadline.Days(((hours + 12) / 24).toInt())
    }
}

fun FeedPoll.share(option: FeedPollOption): Float {
    val total = totalVotes
    return if (total == 0) 0f else option.votes.toFloat() / total
}

fun votingFor(poll: FeedPoll, optionId: Long?): FeedPoll {
    val old = poll.myVote
    if (old == optionId) return poll
    val options = poll.options.map { option ->
        when (option.id) {
            old -> option.copy(votes = maxOf(0, option.votes - 1))
            optionId -> option.copy(votes = option.votes + 1)
            else -> option
        }
    }
    return poll.copy(options = options, myVote = optionId)
}

fun mergedPoll(incoming: FeedPoll, current: FeedPoll?): FeedPoll =
    incoming.copy(
        myVote = current?.myVote,
        isClosedOnServer = incoming.isClosedOnServer || current?.isClosedOnServer == true,
    )

class PollIntentBook {
    private val stored = HashMap<Long, FeedPoll>()
    private val intents = HashMap<Long, Intent>()

    private class Intent(var optionId: Long?, var held: FeedPoll? = null)

    data class Desired(val optionId: Long?)

    fun poll(postId: Long): FeedPoll? {
        val poll = stored[postId] ?: return null
        val intent = intents[postId] ?: return poll
        return votingFor(poll, intent.optionId)
    }

    fun apply(poll: FeedPoll, postId: Long, fromFrame: Boolean) {
        val intent = intents[postId]
        if (intent != null) {
            intent.held = poll
            return
        }
        stored[postId] = incorporated(poll, stored[postId], fromFrame)
    }

    fun begin(postId: Long, optionId: Long?) {
        val intent = intents[postId]
        if (intent == null) intents[postId] = Intent(optionId) else intent.optionId = optionId
    }

    fun desired(postId: Long): Desired? = intents[postId]?.let { Desired(it.optionId) }

    fun applyResponse(poll: FeedPoll, postId: Long): Boolean {
        stored[postId] = poll.copy(isClosedOnServer = poll.isClosedOnServer || stored[postId]?.isClosedOnServer == true)
        val intent = intents[postId] ?: return true
        if (intent.optionId != poll.myVote) return false
        intents.remove(postId)
        return true
    }

    fun abandon(postId: Long, closed: Boolean) {
        val intent = intents.remove(postId)
        val held = intent?.held
        val current = stored[postId]
        val merged = when {
            held == null -> current
            current == null -> held
            else -> mergedPoll(held, current)
        }
        if (merged != null) stored[postId] = if (closed) merged.copy(isClosedOnServer = true) else merged
    }

    fun forget(postId: Long) {
        stored.remove(postId)
        intents.remove(postId)
    }

    private fun incorporated(incoming: FeedPoll, current: FeedPoll?, fromFrame: Boolean): FeedPoll =
        if (fromFrame) {
            mergedPoll(incoming, current)
        } else {
            incoming.copy(isClosedOnServer = incoming.isClosedOnServer || current?.isClosedOnServer == true)
        }
}
