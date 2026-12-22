package org.bonchhub.community.feature.wall.domain

import androidx.compose.runtime.Immutable
import java.time.Instant

@Immutable
sealed interface CommentPhoto {
    val width: Int
    val height: Int

    val displayModel: String

    val fullModel: String

    data class Remote(val photo: PostPhoto) : CommentPhoto {
        override val width: Int get() = photo.width
        override val height: Int get() = photo.height
        override val displayModel: String get() = photo.previewUrl
        override val fullModel: String get() = photo.url
    }

    data class Local(val uri: String, override val width: Int, override val height: Int) : CommentPhoto {
        override val displayModel: String get() = uri
        override val fullModel: String get() = uri
    }
}

@Immutable
data class ThreadComment(
    val serverId: Long?,
    val postId: Long,
    val clientCommentId: String?,
    val authorUserId: String,
    val authorName: String,
    val authorAvatarUrl: String?,
    val body: String,
    val createdAt: Instant,
    val isDeleted: Boolean,
    val isMine: Boolean,
    val isPending: Boolean,
    val photo: CommentPhoto?,
    val reactions: ReactionSummary,
) {
    val key: String get() = clientCommentId?.let { "c:$it" } ?: "s:${serverId ?: 0}"

    companion object {
        fun pending(
            postId: Long,
            clientCommentId: String,
            authorUserId: String,
            authorName: String,
            authorAvatarUrl: String?,
            body: String,
            photo: CommentPhoto?,
            now: Instant,
        ) = ThreadComment(
            serverId = null,
            postId = postId,
            clientCommentId = clientCommentId,
            authorUserId = authorUserId,
            authorName = authorName,
            authorAvatarUrl = authorAvatarUrl,
            body = body,
            createdAt = now,
            isDeleted = false,
            isMine = true,
            isPending = true,
            photo = photo,
            reactions = ReactionSummary.None,
        )
    }
}

data class CommentThreadPage(
    val comments: List<ThreadComment>,
    val nextBeforeId: Long?,
    val hasMore: Boolean,
)

data class CommentDeletion(val postId: Long, val commentId: Long, val commentsCount: Int)

data class CommentReactionUpdate(val postId: Long, val commentId: Long, val reactions: ReactionSummary)

sealed interface CommentThreadEvent {
    data class Created(val comment: ThreadComment, val commentsCount: Int) : CommentThreadEvent
    data class Deleted(val commentId: Long, val commentsCount: Int) : CommentThreadEvent
    data class Reactions(val commentId: Long, val reactions: ReactionSummary) : CommentThreadEvent
}

class CommentThreadLedger {
    private var stored: List<ThreadComment> = emptyList()
    private val reactionIntents = HashMap<Long, ReactionIntent>()

    var nextHistoryBeforeId: Long? = null
        private set
    var hasMoreHistory: Boolean = false
        private set

    private class ReactionIntent(var desired: String?, var held: ReactionSummary? = null)

    val comments: List<ThreadComment>
        get() {
            if (reactionIntents.isEmpty()) return stored
            return stored.map { comment ->
                val intent = comment.serverId?.let(reactionIntents::get) ?: return@map comment
                comment.copy(reactions = comment.reactions.showing(intent.desired))
            }
        }

    fun reset(page: CommentThreadPage) {
        stored = sorted(page.comments)
        nextHistoryBeforeId = page.nextBeforeId
        hasMoreHistory = page.hasMore
    }

    fun prependHistory(page: CommentThreadPage) {
        merge(page.comments)
        nextHistoryBeforeId = page.nextBeforeId
        hasMoreHistory = page.hasMore
    }

    fun intersects(incoming: List<ThreadComment>): Boolean {
        if (stored.isEmpty()) return false
        val known = stored.mapTo(HashSet()) { it.key }
        return incoming.any { it.key in known }
    }

    fun merge(incoming: List<ThreadComment>) {
        if (incoming.isEmpty()) return
        val byKey = LinkedHashMap<String, ThreadComment>()
        stored.forEach { byKey[it.key] = it }
        incoming.forEach { comment -> byKey[comment.key] = reconcile(byKey[comment.key], comment) }
        stored = sorted(byKey.values.toList())
    }

    fun upsert(comment: ThreadComment) = merge(listOf(comment))

    fun containsConfirmed(key: String): Boolean = stored.any { it.key == key && !it.isPending }

    fun markDeleted(serverId: Long) {
        stored = stored.map { comment ->
            if (comment.serverId != serverId) {
                comment
            } else {
                comment.copy(isDeleted = true, body = "", photo = null, reactions = ReactionSummary.None)
            }
        }
        reactionIntents.remove(serverId)
    }

    fun removeIfPending(key: String) {
        stored = stored.filterNot { it.key == key && it.isPending }
    }

    fun beginReaction(serverId: Long, desired: String?) {
        val intent = reactionIntents[serverId]
        if (intent == null) reactionIntents[serverId] = ReactionIntent(desired) else intent.desired = desired
    }

    fun desiredReaction(serverId: Long): ReactionIntentBook.Desired? =
        reactionIntents[serverId]?.let { ReactionIntentBook.Desired(it.desired) }

    fun applyReactionResponse(serverId: Long, reactions: ReactionSummary): Boolean {
        apply(reactions, serverId)
        val intent = reactionIntents[serverId] ?: return true
        if (intent.desired != reactions.mine) return false
        reactionIntents.remove(serverId)
        intent.held?.let { apply(it, serverId) }
        return true
    }

    fun abandonReaction(serverId: Long) {
        val intent = reactionIntents.remove(serverId) ?: return
        intent.held?.let { apply(it, serverId) }
    }

    fun applyBroadcastReactions(serverId: Long, reactions: ReactionSummary) {
        val intent = reactionIntents[serverId]
        if (intent != null) {
            if ((intent.held?.version ?: Long.MIN_VALUE) < reactions.version) intent.held = reactions
            return
        }
        apply(reactions, serverId)
    }

    private fun apply(reactions: ReactionSummary, serverId: Long) {
        stored = stored.map { comment ->
            if (comment.serverId != serverId || comment.isDeleted) {
                comment
            } else {
                comment.copy(reactions = comment.reactions.merged(reactions))
            }
        }
    }

    private fun reconcile(existing: ThreadComment?, incoming: ThreadComment): ThreadComment {
        if (existing == null) return incoming
        return incoming.copy(
            isMine = existing.isMine || incoming.isMine,
            reactions = if (incoming.isDeleted) incoming.reactions else existing.reactions.merged(incoming.reactions),
        )
    }

    private fun sorted(comments: List<ThreadComment>): List<ThreadComment> =
        comments.sortedWith(compareBy<ThreadComment> { it.createdAt }.thenBy { it.serverId ?: Long.MAX_VALUE })
}
