package org.bonchhub.community.feature.feed.data

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.feature.feed.domain.FeedPageResult
import org.bonchhub.community.feature.feed.domain.FeedPlacementSnapshot
import org.bonchhub.community.feature.feed.domain.FeedPost
import org.bonchhub.community.feature.feed.domain.FeedPostEvent
import org.bonchhub.community.feature.feed.domain.FeedRefresh
import org.bonchhub.community.feature.feed.domain.FeedRepliesPage
import org.bonchhub.community.feature.feed.domain.FeedReply
import org.bonchhub.community.feature.feed.domain.FeedReplyThread
import org.bonchhub.community.feature.feed.domain.FeedScope
import org.bonchhub.community.feature.feed.domain.FeedScopeState
import org.bonchhub.community.feature.feed.domain.FeedViewer
import org.bonchhub.community.feature.feed.domain.FeedWallExtras
import org.bonchhub.community.feature.feed.domain.FeedWallPage
import org.bonchhub.community.feature.feed.domain.FeedWallsState
import org.bonchhub.community.feature.feed.domain.PollIntentBook
import org.bonchhub.community.feature.feed.domain.ReplyRemoval
import org.bonchhub.community.feature.feed.domain.admitsCreatedFrame
import org.bonchhub.community.feature.feed.domain.applyingFramePost
import org.bonchhub.community.feature.feed.domain.missingAfterCounters
import org.bonchhub.community.feature.feed.domain.removing
import org.bonchhub.community.feature.feed.domain.restoring
import org.bonchhub.community.feature.feed.domain.upsertingPost
import org.bonchhub.community.feature.feed.domain.withRepliesCapabilities
import org.bonchhub.community.feature.wall.data.WallPostStore
import org.bonchhub.community.feature.wall.domain.ReactionCatalog
import org.bonchhub.community.feature.wall.domain.ReactionIntentBook
import org.bonchhub.community.feature.wall.domain.ReactionSummary
import org.bonchhub.community.feature.wall.domain.WallException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Immutable
data class FeedStoreState(
    val generation: Long = 0,
    val posts: Map<Long, FeedPost> = emptyMap(),
    val scopes: Map<FeedScope, FeedScopeState> = emptyMap(),
    val threads: Map<Long, FeedReplyThread> = emptyMap(),
    val gone: Set<Long> = emptySet(),
    val wallExtras: Map<Long, FeedWallExtras> = emptyMap(),
    val walls: FeedWallsState = FeedWallsState(),
) {
    fun scope(scope: FeedScope): FeedScopeState = scopes[scope] ?: FeedScopeState()
}

data class FirstPageApplied(val shownBefore: Set<Long>, val newOrder: List<Long>)

sealed interface MoreApplied {
    data object Stale : MoreApplied
    data class Applied(val added: Int) : MoreApplied
}

enum class CommitResult { STALE, UNCHANGED, CHANGED }

@Singleton
class FeedStore @Inject constructor(
    private val repository: FeedRepository,
    private val wallPosts: WallPostStore,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {
    private val lock = Any()

    private val _state = MutableStateFlow(FeedStoreState())
    val state: StateFlow<FeedStoreState> = _state.asStateFlow()

    val generation: Long get() = _state.value.generation

    private val _writeFailures = MutableSharedFlow<Exception>(extraBufferCapacity = 1)

    val writeFailures: SharedFlow<Exception> = _writeFailures.asSharedFlow()

    private var reactionBook = ReactionIntentBook<Long>()

    private var replyBook = ReactionIntentBook<Long>()
    private var pollBook = PollIntentBook()
    private var reactionInFlight = HashSet<Long>()
    private var replyReactionInFlight = HashSet<Long>()
    private var voteInFlight = HashSet<Long>()

    private var replyIndex = HashMap<Long, Long>()

    private var repliesTokens = HashMap<Long, Long>()
    private var lastRepliesToken = 0L

    private var sendingReplies = HashMap<Long, Set<String>>()

    init {
        applicationScope.launch {
            repository.viewer
                .filterNot { it == FeedViewer.Unknown }
                .map { (it as? FeedViewer.SignedIn)?.userId }
                .distinctUntilChanged()
                .drop(1)
                .collect { reset() }
        }
    }

    private fun reset() = synchronized(lock) {
        reactionBook = ReactionIntentBook()
        replyBook = ReactionIntentBook()
        pollBook = PollIntentBook()
        reactionInFlight = HashSet()
        replyReactionInFlight = HashSet()
        voteInFlight = HashSet()
        replyIndex = HashMap()
        repliesTokens = HashMap()
        sendingReplies = HashMap()
        _state.value = FeedStoreState(generation = _state.value.generation + 1)
    }

    fun applyFirstPage(scope: FeedScope, page: FeedPageResult, mode: FeedRefresh, generation: Long): FirstPageApplied? =
        synchronized(lock) {
            val state = _state.value
            if (state.generation != generation) return null
            val current = state.scope(scope)
            val next = current.applyingFirstPage(page, mode)
            _state.value = state.copy(
                posts = upsertedLocked(state.posts, page.items, takesReplyPreview = true),
                scopes = state.scopes + (scope to next),
            )
            FirstPageApplied(shownBefore = current.postIds.toSet(), newOrder = next.postIds)
        }

    fun applyCounters(requested: List<Long>, fresh: List<FeedPost>, generation: Long): Unit = synchronized(lock) {
        val state = _state.value
        if (state.generation != generation) return
        val missing = missingAfterCounters(requested, fresh)
        _state.value = state.copy(
            posts = upsertedLocked(state.posts, fresh, takesReplyPreview = false),
            scopes = state.scopes.mapValues { (_, scope) -> scope.removingIds(missing) },
        )
    }

    fun applyMorePage(scope: FeedScope, page: FeedPageResult, epoch: Long, cursor: String, generation: Long): MoreApplied =
        synchronized(lock) {
            val state = _state.value
            if (state.generation != generation) return MoreApplied.Stale
            val current = state.scope(scope)
            if (!current.acceptsMorePage(epoch, cursor)) return MoreApplied.Stale
            val (next, added) = current.withMorePage(page)
            _state.value = state.copy(
                posts = upsertedLocked(state.posts, page.items, takesReplyPreview = true),
                scopes = state.scopes + (scope to next),
            )
            MoreApplied.Applied(added)
        }

    fun commitPull(
        scope: FeedScope,
        page: FeedPageResult,
        counterIds: List<Long>,
        counters: List<FeedPost>?,
        generation: Long,
    ): CommitResult = synchronized(lock) {
        val state = _state.value
        if (state.generation != generation) return CommitResult.STALE
        val before = state.scope(scope)
        var next = before.applyingFirstPage(page, FeedRefresh.HARD)
        var posts = upsertedLocked(state.posts, page.items, takesReplyPreview = true)
        var scopes = state.scopes
        if (counters != null) {
            posts = upsertedLocked(posts, counters, takesReplyPreview = false)
            val missing = missingAfterCounters(counterIds, counters)
            next = next.removingIds(missing)
            scopes = scopes.mapValues { (_, other) -> other.removingIds(missing) }
        }
        _state.value = state.copy(posts = posts, scopes = scopes + (scope to next))
        if (next.postIds != before.postIds) CommitResult.CHANGED else CommitResult.UNCHANGED
    }

    fun setFailure(scope: FeedScope, error: Exception, generation: Long) =
        updateScope(scope, generation) { it.copy(failure = error) }

    fun markSignedOut(scope: FeedScope) = updateScope(scope, generation) { it.copy(signedOut = true) }

    fun setLoadingMore(scope: FeedScope, loading: Boolean, generation: Long): Boolean =
        updateScope(scope, generation) { it.copy(isLoadingMore = loading) }

    fun setLoadingWalls(loading: Boolean, generation: Long): Boolean =
        updateWalls(generation) { it.copy(isLoadingMore = loading) }

    fun setWallsFailure(error: Exception, generation: Long) =
        updateWalls(generation) { it.copy(failure = error) }

    fun applyFirstWallPage(page: FeedWallPage, generation: Long): CommitResult = synchronized(lock) {
        val state = _state.value
        if (state.generation != generation) return CommitResult.STALE
        val extras = mergedWallsLocked(page)
        val next = state.walls.withFirstPage(page)
        _state.value = state.copy(walls = next, wallExtras = state.wallExtras + extras)
        if (next.postIds != state.walls.postIds) CommitResult.CHANGED else CommitResult.UNCHANGED
    }

    fun applyMoreWallPage(page: FeedWallPage, epoch: Long, beforeId: Long, generation: Long): MoreApplied =
        synchronized(lock) {
            val state = _state.value
            if (state.generation != generation) return MoreApplied.Stale
            if (!state.walls.acceptsMorePage(epoch, beforeId)) return MoreApplied.Stale
            val extras = mergedWallsLocked(page)
            val (next, added) = state.walls.withMorePage(page)
            _state.value = state.copy(walls = next, wallExtras = state.wallExtras + extras)
            MoreApplied.Applied(added)
        }

    fun upsertPost(post: FeedPost, generation: Long, keepsReplyCount: Boolean = false, clearsGone: Boolean = false): Unit =
        synchronized(lock) {
            val state = _state.value
            if (state.generation != generation) return
            _state.value = state.copy(
                posts = upsertedLocked(state.posts, listOf(post), takesReplyPreview = false, keepsReplyCount = keepsReplyCount),
                gone = if (clearsGone) state.gone - post.id else state.gone,
            )
        }

    fun markGone(postId: Long, generation: Long = this.generation): Unit = synchronized(lock) {
        val state = _state.value
        if (state.generation != generation) return
        _state.value = state.copy(
            gone = state.gone + postId,
            scopes = state.scopes.mapValues { (_, scope) -> scope.removingIds(setOf(postId)) },
        )
    }

    fun ungone(postId: Long): Unit = synchronized(lock) {
        val state = _state.value
        if (postId in state.gone) _state.value = state.copy(gone = state.gone - postId)
    }

    fun removePosts(predicate: (FeedPost) -> Boolean, wallAuthor: String? = null): FeedPlacementSnapshot =
        synchronized(lock) {
            val state = _state.value
            val doomed = state.posts.filterValues(predicate)
            val wallIds = wallAuthor?.let { author ->
                wallPosts.posts.value.values.filter { it.author.userId == author }.mapTo(HashSet()) { it.id }
            }.orEmpty()
            val positions = HashMap<FeedScope, List<Pair<Long, Int>>>()
            val scopes = state.scopes.mapValues { (feedScope, scope) ->
                val (next, removed) = scope.removing(doomed.keys)
                if (removed.isNotEmpty()) positions[feedScope] = removed
                next
            }
            val (walls, wallPositions) = state.walls.removing(wallIds)
            _state.value = state.copy(scopes = scopes, walls = walls)
            FeedPlacementSnapshot(doomed, positions, wallPositions)
        }

    fun restore(snapshot: FeedPlacementSnapshot, generation: Long = this.generation): Unit = synchronized(lock) {
        val state = _state.value
        if (state.generation != generation) return
        val returning = snapshot.posts.filterKeys { it !in state.gone && it !in state.posts }
        val scopes = state.scopes.toMutableMap()
        snapshot.positions.forEach { (feedScope, positions) ->
            scopes[feedScope] = state.scope(feedScope).restoring(positions, state.gone)
        }
        _state.value = state.copy(
            posts = state.posts + returning,
            scopes = scopes,
            walls = state.walls.restoring(snapshot.wallPositions),
        )
    }

    fun insertPublished(post: FeedPost, generation: Long = this.generation): Unit = synchronized(lock) {
        val state = _state.value
        if (state.generation != generation) return
        val scopes = state.scopes.toMutableMap()
        FeedScope.entries.forEach { feedScope ->
            val current = state.scope(feedScope)
            val next = current.withPublished(post.id)
            if (next !== current) scopes[feedScope] = next
        }
        _state.value = state.copy(
            posts = upsertedLocked(state.posts, listOf(post), takesReplyPreview = false),
            scopes = scopes,
        )
    }

    fun replaceEdited(post: FeedPost, generation: Long = this.generation) =
        upsertPost(post, generation, keepsReplyCount = false)

    fun forgetPost(postId: Long, generation: Long = this.generation): Unit = synchronized(lock) {
        val state = _state.value
        if (state.generation != generation) return
        reactionBook.forget(postId)
        pollBook.forget(postId)
        _state.value = state.copy(
            posts = state.posts - postId,
            threads = state.threads - postId,
            gone = state.gone + postId,
            scopes = state.scopes.mapValues { (_, scope) -> scope.removingIds(setOf(postId)) },
        )
    }

    fun beginRepliesRequest(postId: Long): Long = synchronized(lock) {
        lastRepliesToken += 1
        repliesTokens[postId] = lastRepliesToken
        lastRepliesToken
    }

    fun applyRepliesFirstPage(page: FeedRepliesPage, token: Long, keepPaged: Boolean): Unit = synchronized(lock) {
        val postId = page.postId
        if (repliesTokens[postId] != token) return
        val state = _state.value
        val drawn = page.copy(threads = page.threads.map(::incomingReplyLocked))
        val thread = state.threads[postId]
        val next = when {
            thread == null -> FeedReplyThread(
                sort = drawn.sort,
                roots = drawn.threads,
                order = drawn.threads.map { it.id },
                nextOffset = drawn.nextOffset,
                sending = sendingReplies[postId].orEmpty(),
            )
            keepPaged -> thread.withRefreshedFirstPage(drawn)
            else -> thread.withFirstPage(drawn)
        }.copy(token = token)
        indexRepliesLocked(postId, next)
        val post = state.posts[postId]?.let { withRepliesCapabilities(it, page) }
        _state.value = state.copy(
            threads = state.threads + (postId to next),
            posts = if (post != null) state.posts + (postId to post) else state.posts,
        )
    }

    fun applyRepliesMorePage(page: FeedRepliesPage, token: Long): Unit = synchronized(lock) {
        val postId = page.postId
        if (repliesTokens[postId] != token) return
        val state = _state.value
        val thread = state.threads[postId] ?: return
        if (thread.sort != page.sort) return
        val next = thread.withMorePage(page.copy(threads = page.threads.map(::incomingReplyLocked)))
        indexRepliesLocked(postId, next)
        val post = state.posts[postId]?.copy(replyCount = page.replyCount)
        _state.value = state.copy(
            threads = state.threads + (postId to next),
            posts = if (post != null) state.posts + (postId to post) else state.posts,
        )
    }

    fun setRepliesLoadingMore(postId: Long, loading: Boolean): Boolean = synchronized(lock) {
        val state = _state.value
        val thread = state.threads[postId] ?: return false
        if (thread.isLoadingMore == loading) return false
        _state.value = state.copy(threads = state.threads + (postId to thread.copy(isLoadingMore = loading)))
        true
    }

    fun beginSending(postId: Long, clientReplyId: String) = updateSending(postId) { it + clientReplyId }

    fun endSending(postId: Long, clientReplyId: String) = updateSending(postId) { it - clientReplyId }

    private fun updateSending(postId: Long, change: (Set<String>) -> Set<String>): Unit = synchronized(lock) {
        val sending = change(sendingReplies[postId].orEmpty())
        if (sending.isEmpty()) sendingReplies.remove(postId) else sendingReplies[postId] = sending
        val state = _state.value
        val thread = state.threads[postId] ?: return
        _state.value = state.copy(threads = state.threads + (postId to thread.copy(sending = sending)))
    }

    fun insertSentReply(postId: Long, reply: FeedReply, generation: Long = this.generation): Unit = synchronized(lock) {
        val state = _state.value
        if (state.generation != generation) return
        val post = state.posts[postId] ?: return
        val thread = state.threads[postId]
        if (thread == null) {
            _state.value = state.copy(posts = state.posts + (postId to post.copy(replyCount = post.replyCount + 1)))
            return
        }
        val (next, count) = thread.inserting(incomingReplyLocked(reply), replyCount = null, post.replyCount)
        commitInsertLocked(state, post, next, count)
    }

    fun removeReply(postId: Long, replyId: Long): ReplyRemoval? = synchronized(lock) {
        val state = _state.value
        val post = state.posts[postId]
        val held = state.threads[postId]?.removing(replyId)
        val removal = held?.second
            ?: ReplyRemoval(postId, null, null, null, null, null, setOf(replyId), null).takeIf {
                post?.topReply?.reply?.id == replyId
            }
            ?: return null
        val preview = post?.topReply?.takeIf { it.reply.id in removal.removedIds }
        _state.value = state.copy(
            threads = if (held != null) state.threads + (postId to held.first) else state.threads,
            posts = if (post != null && preview != null) state.posts + (postId to post.copy(topReply = null)) else state.posts,
        )
        removal.copy(preview = preview)
    }

    fun restoreReply(removal: ReplyRemoval): Unit = synchronized(lock) {
        val state = _state.value
        val postId = removal.postId
        val thread = state.threads[postId]?.restoringReply(removal)
        val post = state.posts[postId]
        val preview = removal.preview
        val restored = if (post != null && preview != null && post.topReply == null) post.copy(topReply = preview) else post
        _state.value = state.copy(
            threads = if (thread != null) state.threads + (postId to thread) else state.threads,
            posts = if (restored != null) state.posts + (postId to restored) else state.posts,
        )
    }

    fun setReplyCount(postId: Long, count: Int): Unit = synchronized(lock) {
        val state = _state.value
        val post = state.posts[postId] ?: return
        if (post.replyCount != count) _state.value = state.copy(posts = state.posts + (postId to post.copy(replyCount = count)))
    }

    fun apply(event: FeedPostEvent, blocked: Set<String>): Unit = synchronized(lock) {
        val state = _state.value
        val postId = event.postId
        val post = state.posts[postId] ?: return
        when (event) {
            is FeedPostEvent.Updated -> {
                val frame = event.post
                reactionBook.apply(frame.reactions, postId)
                frame.poll?.let { pollBook.apply(it, postId, fromFrame = true) }
                val next = applyingFramePost(post, frame).copy(
                    reactions = reactionBook.reactions(postId) ?: post.reactions,
                    poll = pollBook.poll(postId) ?: post.poll,
                )
                _state.value = state.copy(posts = state.posts + (postId to next))
            }
            is FeedPostEvent.Deleted -> markGone(postId)
            is FeedPostEvent.Reactions -> {
                reactionBook.apply(event.reactions, postId)
                refreshReactionsLocked(postId)
            }
            is FeedPostEvent.ReplyCreated -> {
                if (!admitsCreatedFrame(event.reply, sendingReplies[postId].orEmpty(), blocked)) return
                val thread = state.threads[postId]
                if (thread != null) {
                    val (next, _) = thread.inserting(incomingReplyLocked(event.reply), event.replyCount, post.replyCount)
                    commitInsertLocked(state, post, next, event.replyCount ?: post.replyCount)
                } else if (event.replyCount != null) {
                    _state.value = state.copy(posts = state.posts + (postId to post.copy(replyCount = event.replyCount)))
                }
            }
            is FeedPostEvent.ReplyDeleted -> {
                val held = state.threads[postId]?.removing(event.replyId)
                val removedIds = held?.second?.removedIds ?: setOf(event.replyId)
                val next = post.copy(
                    topReply = post.topReply?.takeUnless { it.reply.id in removedIds },
                    replyCount = event.replyCount ?: post.replyCount,
                )
                _state.value = state.copy(
                    posts = state.posts + (postId to next),
                    threads = if (held != null) state.threads + (postId to held.first) else state.threads,
                )
            }
            is FeedPostEvent.ReplyReactions -> {
                replyIndex[event.replyId] = postId
                replyBook.apply(event.reactions, event.replyId)
                refreshReplyReactionsLocked(event.replyId)
            }
            is FeedPostEvent.Poll -> {
                pollBook.apply(event.poll, postId, fromFrame = true)
                refreshPollLocked(postId)
            }
        }
    }

    fun toggleReaction(postId: Long, emoji: String) {
        val canonical = ReactionCatalog.canonical(emoji)
        var gen = 0L
        val shouldStart = synchronized(lock) {
            gen = generation
            val current = reactionBook.mine(postId)
            reactionBook.begin(postId, if (current == canonical) null else canonical)
            refreshReactionsLocked(postId)
            reactionInFlight.add(postId)
        }
        if (shouldStart) {
            applicationScope.launch {
                driveIntents(
                    key = postId,
                    gen = gen,
                    inFlight = { reactionInFlight },
                    desired = { reactionBook.desired(postId) },
                    send = { repository.setReaction(postId, it.emoji) },
                    applyAnswer = { answer -> reactionBook.applyResponse(answer, postId).also { refreshReactionsLocked(postId) } },
                    abandon = {
                        reactionBook.abandon(postId)
                        refreshReactionsLocked(postId)
                    },
                )
            }
        }
    }

    fun toggleReplyReaction(replyId: Long, emoji: String) {
        val canonical = ReactionCatalog.canonical(emoji)
        var gen = 0L
        val shouldStart = synchronized(lock) {
            gen = generation
            val current = replyBook.mine(replyId)
            replyBook.begin(replyId, if (current == canonical) null else canonical)
            refreshReplyReactionsLocked(replyId)
            replyReactionInFlight.add(replyId)
        }
        if (shouldStart) {
            applicationScope.launch {
                driveIntents(
                    key = replyId,
                    gen = gen,
                    inFlight = { replyReactionInFlight },
                    desired = { replyBook.desired(replyId) },
                    send = { repository.setReplyReaction(replyId, it.emoji) },
                    applyAnswer = { answer -> replyBook.applyResponse(answer, replyId).also { refreshReplyReactionsLocked(replyId) } },
                    abandon = {
                        replyBook.abandon(replyId)
                        refreshReplyReactionsLocked(replyId)
                    },
                )
            }
        }
    }

    fun vote(postId: Long, optionId: Long) = changeVote(postId, optionId)

    fun retractVote(postId: Long) = changeVote(postId, null)

    private fun changeVote(postId: Long, optionId: Long?) {
        var gen = 0L
        val shouldStart = synchronized(lock) {
            gen = generation
            pollBook.begin(postId, optionId)
            refreshPollLocked(postId)
            voteInFlight.add(postId)
        }
        if (shouldStart) {
            applicationScope.launch {
                driveIntents(
                    key = postId,
                    gen = gen,
                    inFlight = { voteInFlight },
                    desired = { pollBook.desired(postId) },
                    send = { repository.vote(postId, it.optionId) },
                    applyAnswer = { answer -> pollBook.applyResponse(answer, postId).also { refreshPollLocked(postId) } },
                    abandon = { error ->
                        pollBook.abandon(postId, closed = (error as? WallException.Refused)?.code == "poll_closed")
                        refreshPollLocked(postId)
                    },
                )
            }
        }
    }

    private suspend fun <D : Any, A> driveIntents(
        key: Long,
        gen: Long,
        inFlight: () -> MutableSet<Long>,
        desired: () -> D?,
        send: suspend (D) -> A,
        applyAnswer: (A) -> Boolean,
        abandon: (Exception) -> Unit,
    ) {
        var holdsSlot = true
        try {
            while (true) {
                val wanted = synchronized(lock) {
                    if (generation != gen) return
                    desired().also {
                        if (it == null) {
                            inFlight().remove(key)
                            holdsSlot = false
                        }
                    }
                } ?: return
                val answer = send(wanted)
                synchronized(lock) {
                    if (generation != gen) return
                    if (applyAnswer(answer)) {
                        inFlight().remove(key)
                        holdsSlot = false
                        return
                    }
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            synchronized(lock) {
                if (generation == gen) {
                    abandon(error)
                    inFlight().remove(key)
                    holdsSlot = false
                }
            }
            _writeFailures.tryEmit(error)
        } finally {
            synchronized(lock) { if (holdsSlot && generation == gen) inFlight().remove(key) }
        }
    }

    private fun upsertedLocked(
        posts: Map<Long, FeedPost>,
        incoming: List<FeedPost>,
        takesReplyPreview: Boolean,
        keepsReplyCount: Boolean = false,
    ): Map<Long, FeedPost> {
        if (incoming.isEmpty()) return posts
        val updated = posts.toMutableMap()
        incoming.forEach { post ->
            val merged = upsertingPost(updated[post.id], post, takesReplyPreview, keepsReplyCount)
            reactionBook.apply(post.reactions, post.id)
            post.poll?.let { pollBook.apply(it, post.id, fromFrame = false) }
            post.topReply?.reply?.let { reply ->
                replyIndex[reply.id] = post.id
                applyReplyLocked(reply)
            }
            updated[post.id] = merged.copy(
                reactions = reactionBook.reactions(post.id) ?: merged.reactions,
                poll = merged.poll?.let { pollBook.poll(post.id) ?: it },
                topReply = merged.topReply?.let { it.copy(reply = drawnReplyLocked(it.reply)) },
            )
        }
        return updated
    }

    private fun applyReplyLocked(reply: FeedReply) {
        replyBook.apply(reply.reactions, reply.id)
        reply.children.forEach(::applyReplyLocked)
    }

    private fun drawnReplyLocked(reply: FeedReply): FeedReply = reply.copy(
        reactions = replyBook.reactions(reply.id) ?: reply.reactions,
        children = reply.children.map(::drawnReplyLocked),
    )

    private fun incomingReplyLocked(reply: FeedReply): FeedReply {
        applyReplyLocked(reply)
        return drawnReplyLocked(reply)
    }

    private fun indexRepliesLocked(postId: Long, thread: FeedReplyThread) {
        thread.roots.forEach { root ->
            replyIndex[root.id] = postId
            root.children.forEach { replyIndex[it.id] = postId }
        }
    }

    private fun commitInsertLocked(state: FeedStoreState, post: FeedPost, thread: FeedReplyThread, count: Int) {
        indexRepliesLocked(post.id, thread)
        _state.value = state.copy(
            threads = state.threads + (post.id to thread),
            posts = state.posts + (post.id to post.copy(replyCount = count)),
        )
    }

    private fun refreshReactionsLocked(postId: Long) {
        val state = _state.value
        val post = state.posts[postId] ?: return
        val fresh = reactionBook.reactions(postId) ?: return
        if (fresh != post.reactions) _state.value = state.copy(posts = state.posts + (postId to post.copy(reactions = fresh)))
    }

    private fun refreshPollLocked(postId: Long) {
        val state = _state.value
        val post = state.posts[postId] ?: return
        val fresh = pollBook.poll(postId) ?: return
        if (fresh != post.poll) _state.value = state.copy(posts = state.posts + (postId to post.copy(poll = fresh)))
    }

    private fun refreshReplyReactionsLocked(replyId: Long) {
        val postId = replyIndex[replyId] ?: return
        val fresh = replyBook.reactions(replyId) ?: return
        val state = _state.value
        val post = state.posts[postId]
        val preview = post?.topReply
        val posts = if (post != null && preview != null) {
            state.posts + (postId to post.copy(topReply = preview.copy(reply = preview.reply.withReactions(replyId, fresh))))
        } else {
            state.posts
        }
        val thread = state.threads[postId]
        val threads = if (thread != null) {
            state.threads + (postId to thread.copy(roots = thread.roots.map { it.withReactions(replyId, fresh) }))
        } else {
            state.threads
        }
        _state.value = state.copy(posts = posts, threads = threads)
    }

    private fun FeedReply.withReactions(replyId: Long, fresh: ReactionSummary): FeedReply = copy(
        reactions = if (id == replyId) fresh else reactions,
        children = children.map { it.withReactions(replyId, fresh) },
    )

    private fun mergedWallsLocked(page: FeedWallPage): Map<Long, FeedWallExtras> {
        wallPosts.merge(page.items.map { it.first })
        return page.items.associate { (post, extras) -> post.id to extras }
    }

    private fun updateScope(scope: FeedScope, generation: Long, change: (FeedScopeState) -> FeedScopeState): Boolean =
        synchronized(lock) {
            val state = _state.value
            if (state.generation != generation) return false
            val current = state.scope(scope)
            val next = change(current)
            if (next == current) return false
            _state.value = state.copy(scopes = state.scopes + (scope to next))
            true
        }

    private fun updateWalls(generation: Long, change: (FeedWallsState) -> FeedWallsState): Boolean =
        synchronized(lock) {
            val state = _state.value
            if (state.generation != generation) return false
            val next = change(state.walls)
            if (next == state.walls) return false
            _state.value = state.copy(walls = next)
            true
        }
}
