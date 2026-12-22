package org.bonchhub.community.feature.wall.data

import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.feature.wall.domain.ReactionCatalog
import org.bonchhub.community.feature.wall.domain.ReactionIntentBook
import org.bonchhub.community.feature.wall.domain.ReactionSummary
import org.bonchhub.community.feature.wall.domain.WallPost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WallPostStore @Inject constructor(
    private val repository: WallRepository,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val lock = Any()
    private val book = ReactionIntentBook<Long>()
    private val reactionRequestsInFlight = HashSet<Long>()

    private val _posts = MutableStateFlow<Map<Long, WallPost>>(emptyMap())
    val posts: StateFlow<Map<Long, WallPost>> = _posts.asStateFlow()

    private val _reactionFailures = MutableSharedFlow<Exception>(extraBufferCapacity = 1)

    val reactionFailures: SharedFlow<Exception> = _reactionFailures.asSharedFlow()

    fun post(id: Long): WallPost? = _posts.value[id]

    fun merge(incoming: List<WallPost>) {
        if (incoming.isEmpty()) return
        synchronized(lock) {
            val updated = _posts.value.toMutableMap()
            incoming.forEach { post ->
                book.apply(post.reactions, post.id)
                updated[post.id] = post.copy(reactions = book.reactions(post.id) ?: post.reactions)
            }
            publishLocked(updated)
        }
    }

    fun applyBroadcast(reactions: ReactionSummary, postId: Long) = synchronized(lock) {
        book.apply(reactions, postId)
        refreshReactionsLocked(postId)
    }

    fun applyCommentsCount(count: Int, postId: Long) = synchronized(lock) {
        val post = _posts.value[postId] ?: return@synchronized
        if (post.commentsCount == count) return@synchronized
        publishLocked(_posts.value + (postId to post.copy(commentsCount = count.coerceAtLeast(0))))
    }

    fun applyPinned(pinnedId: Long?, ownerUserId: String) = synchronized(lock) {
        val updated = _posts.value.mapValues { (id, post) ->
            val isPinned = id == pinnedId
            if (post.ownerUserId == ownerUserId && post.isPinned != isPinned) post.copy(isPinned = isPinned) else post
        }
        publishLocked(updated)
    }

    fun remove(postId: Long) = synchronized(lock) {
        if (postId !in _posts.value) return@synchronized
        book.forget(postId)
        publishLocked(_posts.value - postId)
    }

    fun mine(postId: Long): String? = synchronized(lock) { book.mine(postId) }

    fun toggleReaction(emoji: String, postId: Long) {
        val canonical = ReactionCatalog.canonical(emoji)
        val shouldStart = synchronized(lock) {
            val current = book.mine(postId)
            book.begin(postId, if (current == canonical) null else canonical)
            refreshReactionsLocked(postId)
            reactionRequestsInFlight.add(postId)
        }
        if (shouldStart) scope.launch { syncReaction(postId) }
    }

    private suspend fun syncReaction(postId: Long) {
        try {
            while (true) {
                val desired = synchronized(lock) { book.desired(postId) } ?: return
                try {
                    val reactions = repository.setPostReaction(postId, desired.emoji?.let(ReactionCatalog::display))
                    val settled = synchronized(lock) {
                        book.applyResponse(reactions, postId).also { refreshReactionsLocked(postId) }
                    }
                    if (settled) return
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    synchronized(lock) {
                        book.abandon(postId)
                        refreshReactionsLocked(postId)
                    }
                    _reactionFailures.tryEmit(error)
                    return
                }
            }
        } finally {
            synchronized(lock) { reactionRequestsInFlight.remove(postId) }
        }
    }

    private fun refreshReactionsLocked(postId: Long) {
        val post = _posts.value[postId] ?: return
        val fresh = book.reactions(postId) ?: return
        if (fresh == post.reactions) return
        publishLocked(_posts.value + (postId to post.copy(reactions = fresh)))
    }

    private fun publishLocked(updated: Map<Long, WallPost>) {
        if (updated != _posts.value) _posts.value = updated
    }
}
