package org.bonchhub.community.feature.feed.data

import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.feed.domain.FeedException
import org.bonchhub.community.feature.feed.domain.FeedPlacementSnapshot
import org.bonchhub.community.feature.feed.domain.FeedPost
import org.bonchhub.community.feature.feed.domain.FeedReply
import org.bonchhub.community.feature.feed.domain.FeedToggleBook
import org.bonchhub.community.feature.feed.domain.needsFollowUpEdit
import org.bonchhub.community.feature.wall.data.WallReports
import org.bonchhub.community.feature.wall.domain.PostMediaRef
import org.bonchhub.community.feature.wall.domain.WallException
import org.bonchhub.community.feature.wall.domain.WallPost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private const val REPLY_INSERT_DELAY_MS = 450L

@Singleton
class FeedWriter @Inject constructor(
    private val store: FeedStore,
    private val sync: FeedSync,
    private val repository: FeedRepository,
    private val reports: FeedReports,
    private val wallReports: WallReports,
    private val notices: FeedNotices,
    private val clock: AppClock,
    @param:ApplicationScope private val appScope: CoroutineScope,
) {
    private val lock = Any()
    private var book = Stamped(store.generation, FeedToggleBook<String>())
    private val kept = HashMap<String, Stamped<FeedPlacementSnapshot>>()
    private val loops = HashMap<String, Stamped<Deferred<Exception?>>>()

    private val awaited = HashSet<String>()

    private class Toggle(
        val key: String,
        val send: suspend (Boolean) -> Unit,
        val removeRows: () -> FeedPlacementSnapshot,
        val postId: Long? = null,
    )

    private fun hideToggle(postId: Long) = Toggle(
        key = "hide:$postId",
        send = { hidden -> repository.setHidden(postId, hidden) },
        removeRows = { store.removePosts({ it.id == postId }) },
        postId = postId,
    )

    private fun muteToggle(userId: String) = Toggle(
        key = "mute:$userId",
        send = { muted -> repository.setMuted(userId, muted) },
        removeRows = { store.removePosts({ it.author.userId == userId }, wallAuthor = userId) },
    )

    fun hide(post: FeedPost) {
        val gen = store.generation
        val toggle = hideToggle(post.id)
        takeOff(toggle, gen)
        notices.post(FeedNotice.Hidden(post.id, nowMs(), undo = { if (store.generation == gen) unhide(post.id) }))
        settle(toggle, gen, wanted = true)
    }

    fun unhide(postId: Long) {
        val gen = store.generation
        val toggle = hideToggle(postId)
        putBack(toggle, gen)
        settle(toggle, gen, wanted = false)
    }

    fun mute(userId: String, name: String) {
        val gen = store.generation
        val toggle = muteToggle(userId)
        takeOff(toggle, gen)
        notices.post(FeedNotice.Muted(name, nowMs(), undo = { if (store.generation == gen) unmute(userId) }))
        settle(toggle, gen, wanted = true)
    }

    fun unmute(userId: String) {
        val gen = store.generation
        val toggle = muteToggle(userId)
        putBack(toggle, gen)
        settle(toggle, gen, wanted = false)
    }

    suspend fun unmuteAwaiting(userId: String) {
        val gen = store.generation
        val toggle = muteToggle(userId)
        putBack(toggle, gen)
        val running = synchronized(lock) {
            awaited += toggle.key
            settle(toggle, gen, wanted = false)
        }
        running?.await()?.let { throw it }
    }

    private fun takeOff(toggle: Toggle, gen: Long) = synchronized(lock) {
        val snapshot = toggle.removeRows()
        val removed = snapshot.positions.isNotEmpty() || snapshot.wallPositions.isNotEmpty()
        if (removed) kept[toggle.key] = Stamped(gen, snapshot)
    }

    private fun putBack(toggle: Toggle, gen: Long) = synchronized(lock) {
        keptLocked(toggle.key, gen)?.let { store.restore(it, gen) }
    }

    private fun keptLocked(key: String, gen: Long): FeedPlacementSnapshot? {
        val entry = kept[key] ?: return null
        if (entry.generation == gen) return entry.value
        kept.remove(key)
        return null
    }

    private fun bookLocked(gen: Long): FeedToggleBook<String> {
        if (book.generation != gen) book = Stamped(gen, FeedToggleBook())
        return book.value
    }

    private fun settle(toggle: Toggle, gen: Long, wanted: Boolean): Deferred<Exception?>? = synchronized(lock) {
        val held = bookLocked(gen)
        if (held.set(toggle.key, wanted)) {
            val loop = appScope.async { runToggle(toggle, gen, held) }
            loops[toggle.key] = Stamped(gen, loop)
            loop
        } else {
            loops[toggle.key]?.takeIf { it.generation == gen }?.value
        }
    }

    private suspend fun runToggle(toggle: Toggle, gen: Long, held: FeedToggleBook<String>): Exception? {
        var settled = true
        while (true) {
            val value = synchronized(lock) {
                if (store.generation != gen) return null
                held.next(toggle.key).also { next ->
                    if (next == null) {
                        settled = held.finish(toggle.key)
                        forgetLoopLocked(toggle.key, gen)
                        if (!settled) kept.remove(toggle.key)
                    }
                }
            } ?: break
            try {
                toggle.send(value)
                synchronized(lock) { held.confirmed(toggle.key, value) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                return failed(toggle, gen, held, value, error)
            }
        }
        if (!settled) sync.clearThrottle(null)
        return null
    }

    private fun failed(toggle: Toggle, gen: Long, held: FeedToggleBook<String>, sent: Boolean, error: Exception): Exception? {
        val report = synchronized(lock) {
            if (store.generation != gen) return error
            val wanted = held.failed(toggle.key)
            val isAwaited = forgetLoopLocked(toggle.key, gen)
            if (wanted != sent) {
                if (!wanted) kept.remove(toggle.key)
                return null
            }
            val snapshot = keptLocked(toggle.key, gen)
            kept.remove(toggle.key)
            when {
                wanted && error is WallException.NotFound && toggle.postId != null -> {
                    store.markGone(toggle.postId, gen)
                    false
                }
                wanted -> {
                    snapshot?.let { store.restore(it, gen) }
                    !isAwaited
                }
                else -> {
                    toggle.removeRows()
                    !isAwaited
                }
            }
        }
        if (report) reportFailure(error)
        return error
    }

    private fun forgetLoopLocked(key: String, gen: Long): Boolean {
        if (loops[key]?.generation == gen) loops.remove(key)
        return awaited.remove(key)
    }

    suspend fun deletePost(postId: Long) {
        val gen = store.generation
        val snapshot = store.removePosts({ it.id == postId })
        try {
            repository.deletePost(postId)
            store.forgetPost(postId, gen)
        } catch (_: WallException.NotFound) {
            store.forgetPost(postId, gen)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            store.restore(snapshot, gen)
            throw error
        }
    }

    suspend fun deleteReply(postId: Long, replyId: Long) {
        val removal = store.removeReply(postId, replyId)
        try {
            val count = repository.deleteReply(replyId)
            store.setReplyCount(postId, count)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            removal?.let(store::restoreReply)
            throw error
        }
    }

    suspend fun sendReply(postId: Long, body: String, replyToId: Long?): FeedReply {
        val gen = store.generation
        val sentAt = clock.instant()
        val clientReplyId = UUID.randomUUID().toString()
        store.beginSending(postId, clientReplyId)
        try {
            val reply = repository.createReply(postId, body, replyToId, clientReplyId)
            val waited = Duration.between(sentAt, clock.instant()).toMillis()
            delay((REPLY_INSERT_DELAY_MS - waited).coerceAtLeast(0))
            store.insertSentReply(postId, reply, gen)
            return reply
        } finally {
            store.endSending(postId, clientReplyId)
        }
    }

    suspend fun publish(draft: FeedPostDraft, isRetry: Boolean): FeedPost {
        val gen = store.generation
        var post = repository.createPost(draft)
        if (needsFollowUpEdit(isRetry, draft.body, draft.media, post)) {
            if (!post.isEditable(clock.instant())) {
                store.insertPublished(post, gen)
                throw FeedException.AlreadyPublished()
            }
            post = try {
                repository.updatePost(post.id, draft.body, draft.media)
            } catch (refused: WallException.Refused) {
                if (refused.code != "edit_window_closed") throw refused
                store.insertPublished(post, gen)
                throw FeedException.AlreadyPublished()
            }
        }
        store.insertPublished(post, gen)
        return post
    }

    suspend fun edit(postId: Long, body: String, media: List<PostMediaRef>): FeedPost {
        val gen = store.generation
        val post = repository.updatePost(postId, body, media)
        store.replaceEdited(post, gen)
        return post
    }

    fun reportPost(post: FeedPost, description: String) = report(isReply = false) { reports.reportPost(post, description) }

    fun reportReply(postId: Long, reply: FeedReply, description: String) =
        report(isReply = true) { reports.reportReply(postId, reply, description) }

    fun reportWall(post: WallPost, description: String) =
        report(isReply = false) { wallReports.reportPost(post, description) }

    private fun report(isReply: Boolean, send: suspend () -> Unit) {
        appScope.launch {
            try {
                send()
                notices.post(FeedNotice.Reported(isReply, nowMs()))
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                reportFailure(error)
            }
        }
    }

    private fun reportFailure(error: Exception) {
        if (!error.isShownAsRateLimitAlert) notices.post(FeedNotice.Failed(error, nowMs()))
    }

    private fun nowMs(): Long = clock.instant().toEpochMilli()
}
