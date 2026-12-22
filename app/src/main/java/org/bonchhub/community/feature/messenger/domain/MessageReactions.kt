package org.bonchhub.community.feature.messenger.domain

import androidx.compose.runtime.Immutable
import java.time.Instant

@Immutable
data class MessageReaction(val emoji: String, val count: Int, val userIds: List<String>)

fun List<MessageReaction>.mineOf(viewer: String?): String? =
    viewer?.let { me -> firstOrNull { me in it.userIds }?.emoji }

fun reactionsShowing(reactions: List<MessageReaction>, viewer: String, desired: String?): List<MessageReaction> {
    if (reactions.mineOf(viewer) == desired) return reactions
    val chips = reactions.mapNotNull { chip ->
        if (viewer !in chip.userIds) {
            chip
        } else {
            val left = chip.userIds - viewer
            if (chip.count <= 1) null else chip.copy(count = chip.count - 1, userIds = left)
        }
    }.toMutableList()
    if (desired != null) {
        val index = chips.indexOfFirst { it.emoji == desired }
        if (index >= 0) {
            val chip = chips[index]
            chips[index] = chip.copy(count = chip.count + 1, userIds = chip.userIds + viewer)
        } else {
            chips += MessageReaction(emoji = desired, count = 1, userIds = listOf(viewer))
        }
    }
    return chips
}

fun showsReactorFaces(chip: MessageReaction, all: List<MessageReaction>, isGroup: Boolean): Boolean {
    if (chip.userIds.size != chip.count || chip.count == 0) return false
    if (chip.count > MAX_REACTOR_FACES) return false
    return !isGroup || all.sumOf { it.count } <= MAX_REACTOR_FACES
}

const val MAX_REACTOR_FACES = 3

val ChatMessage.canBeReactedTo: Boolean get() = canBeRepliedTo

@Immutable
data class UnseenReaction(
    val messageId: Long,
    val userId: String?,
    val emoji: String,
    val reactedAt: Instant?,
    val messageBody: String?,
    val photoCount: Int = 0,
    val isVideo: Boolean = false,
) {
    fun outranks(lastSentAt: Instant?): Boolean =
        lastSentAt == null || (reactedAt != null && !reactedAt.isBefore(lastSentAt))
}
