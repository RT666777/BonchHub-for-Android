package org.bonchhub.community.feature.feed.data

import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.feed.domain.FEED_EMPTY_PAGE_RUN_LIMIT
import org.bonchhub.community.feature.feed.domain.FEED_FIRST_PAGE_INTERVAL
import org.bonchhub.community.feature.feed.domain.FeedException
import org.bonchhub.community.feature.feed.domain.FeedPageResult
import org.bonchhub.community.feature.feed.domain.FeedPost
import org.bonchhub.community.feature.feed.domain.FeedRefresh
import org.bonchhub.community.feature.feed.domain.FeedReplySort
import org.bonchhub.community.feature.feed.domain.FeedScope
import org.bonchhub.community.feature.feed.domain.FeedViewer
import org.bonchhub.community.feature.feed.domain.counterIdsAfterFirstPage
import org.bonchhub.community.feature.wall.domain.WallException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

internal data class Stamped<T>(val generation: Long, val value: T)

@Singleton
class FeedSync @Inject constructor(
    private val store: FeedStore,
    private val repository: FeedRepository,
    private val clock: AppClock,
    @param:ApplicationScope private val appScope: CoroutineScope,
) {
    private val lock = Any()
    private val nextFirstPage = HashMap<FeedScope, Stamped<Instant>>()
    private val loadingFirstPage = HashMap<FeedScope, Long>()
    private var nextWallsFirstPage: Stamped<Instant>? = null
    private var loadingWallsFirstPage: Long? = null

    suspend fun refresh(scope: FeedScope, mode: FeedRefresh) {
        val gen = store.generation
        val now = clock.instant()
        if (!beginFirstPage(scope, gen, now)) return
        try {
            val page = repository.page(scope, cursor = null, mode)
            val applied = store.applyFirstPage(scope, page, mode, gen) ?: return
            val ids = counterIdsAfterFirstPage(applied.newOrder, applied.shownBefore, page.ids())
            if (ids.isNotEmpty()) {
                silently { repository.posts(ids) }?.let { fresh -> store.applyCounters(ids, fresh, gen) }
            }
            throttle(scope, gen, now, page)
        } catch (cancellation: CancellationException) {
            clearThrottleOf(scope, gen)
            throw cancellation
        } catch (error: Exception) {
            store.setFailure(scope, error, gen)
        } finally {
            endFirstPage(scope, gen)
        }
    }

    suspend fun pull(scope: FeedScope): Boolean {
        val gen = store.generation
        val now = clock.instant()
        if (!beginFirstPage(scope, gen, now)) return false
        try {
            val page = repository.page(scope, cursor = null, FeedRefresh.HARD)
            val current = store.state.value.scope(scope)
            val next = current.applyingFirstPage(page, FeedRefresh.HARD)
            val counterIds = counterIdsAfterFirstPage(next.postIds, current.postIds.toSet(), page.ids())
            val counters = if (counterIds.isEmpty()) null else silently { repository.posts(counterIds) }
            val result = store.commitPull(scope, page, counterIds, counters, gen)
            if (result == CommitResult.STALE) return false
            throttle(scope, gen, now, page)
            return result == CommitResult.CHANGED
        } catch (cancellation: CancellationException) {
            clearThrottleOf(scope, gen)
            throw cancellation
        } catch (error: Exception) {
            store.setFailure(scope, error, gen)
            return false
        } finally {
            endFirstPage(scope, gen)
        }
    }

    suspend fun loadMore(scope: FeedScope) {
        val state = store.state.value
        val gen = state.generation
        val initial = state.scope(scope)
        if (!initial.didLoad || initial.order.nextCursor == null || initial.emptyPagesInRow >= FEED_EMPTY_PAGE_RUN_LIMIT) return
        if (synchronized(lock) { loadingFirstPage[scope] == gen }) return
        if (!store.setLoadingMore(scope, true, gen)) return
        try {
            while (true) {
                val before = store.state.value
                if (before.generation != gen) return
                val scoped = before.scope(scope)
                val cursor = scoped.order.nextCursor ?: break
                val page = repository.page(scope, cursor, FeedRefresh.SOFT)
                when (val applied = store.applyMorePage(scope, page, scoped.orderEpoch, cursor, gen)) {
                    MoreApplied.Stale -> return
                    is MoreApplied.Applied -> {
                        val after = store.state.value.scope(scope)
                        val ended = !after.order.hasMore && after.order.gap == null
                        if (applied.added > 0 || ended || after.emptyPagesInRow >= FEED_EMPTY_PAGE_RUN_LIMIT) break
                    }
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: FeedException.SessionExpired) {
            if (store.generation == gen) {
                clearThrottle(scope)
                appScope.launch { refresh(scope, FeedRefresh.HARD) }
            }
        } catch (_: Exception) {
        } finally {
            store.setLoadingMore(scope, false, gen)
        }
    }

    suspend fun refreshWalls() {
        firstWallPage { gen ->
            store.applyFirstWallPage(repository.walls(beforeId = null), gen)
        }
    }

    suspend fun pullWalls(): Boolean =
        firstWallPage { gen -> store.applyFirstWallPage(repository.walls(beforeId = null), gen) } == CommitResult.CHANGED

    suspend fun loadMoreWalls() {
        val state = store.state.value
        val gen = state.generation
        val walls = state.walls
        val beforeId = walls.order.nextCursor ?: return
        if (synchronized(lock) { loadingWallsFirstPage == gen }) return
        if (!store.setLoadingWalls(true, gen)) return
        try {
            silently { repository.walls(beforeId) }?.let { page ->
                store.applyMoreWallPage(page, walls.epoch, beforeId, gen)
            }
        } finally {
            store.setLoadingWalls(false, gen)
        }
    }

    private suspend fun firstWallPage(read: suspend (Long) -> CommitResult): CommitResult? {
        val gen = store.generation
        val now = clock.instant()
        if (repository.viewer.value == FeedViewer.Unknown) return null
        synchronized(lock) {
            if (loadingWallsFirstPage == gen) return null
            val until = nextWallsFirstPage?.takeIf { it.generation == gen }?.value
            if (until != null && now.isBefore(until)) return null
            loadingWallsFirstPage = gen
        }
        try {
            val result = read(gen)
            if (result != CommitResult.STALE) {
                synchronized(lock) { nextWallsFirstPage = Stamped(gen, now.plus(FEED_FIRST_PAGE_INTERVAL)) }
            }
            return result
        } catch (cancellation: CancellationException) {
            synchronized(lock) { if (nextWallsFirstPage?.generation == gen) nextWallsFirstPage = null }
            throw cancellation
        } catch (error: Exception) {
            store.setWallsFailure(error, gen)
            return null
        } finally {
            synchronized(lock) { if (loadingWallsFirstPage == gen) loadingWallsFirstPage = null }
        }
    }

    suspend fun loadPost(postId: Long, keepsReplyCount: Boolean = false): FeedPost {
        val gen = store.generation
        val post = repository.post(postId)
        store.upsertPost(post, gen, keepsReplyCount, clearsGone = true)
        return store.state.value.posts[postId].takeIf { store.generation == gen } ?: post
    }

    suspend fun loadReplies(postId: Long, sort: FeedReplySort, keepPaged: Boolean) {
        val gen = store.generation
        val token = store.beginRepliesRequest(postId)
        val page = try {
            repository.replies(postId, sort, offset = 0)
        } catch (notFound: WallException.NotFound) {
            store.markGone(postId, gen)
            throw notFound
        }
        store.applyRepliesFirstPage(page, token, keepPaged)
    }

    suspend fun loadMoreReplies(postId: Long) {
        val thread = store.state.value.threads[postId] ?: return
        val offset = thread.nextOffset ?: return
        if (thread.isLoadingMore || !store.setRepliesLoadingMore(postId, true)) return
        try {
            silently { repository.replies(postId, thread.sort, offset) }?.let { page ->
                store.applyRepliesMorePage(page, thread.token)
            }
        } finally {
            store.setRepliesLoadingMore(postId, false)
        }
    }

    fun clearThrottle(scope: FeedScope? = null) {
        synchronized(lock) {
            if (scope == null) {
                nextFirstPage.clear()
                nextWallsFirstPage = null
            } else {
                nextFirstPage.remove(scope)
            }
        }
    }

    fun clearWallsThrottle() {
        synchronized(lock) { nextWallsFirstPage = null }
    }

    private fun beginFirstPage(scope: FeedScope, gen: Long, now: Instant): Boolean {
        val viewer = repository.viewer.value
        if (viewer == FeedViewer.Unknown) return false
        if (scope.requiresAccount && viewer == FeedViewer.SignedOut) {
            store.markSignedOut(scope)
            return false
        }
        synchronized(lock) {
            if (loadingFirstPage[scope] == gen) return false
            val until = nextFirstPage[scope]?.takeIf { it.generation == gen }?.value
            if (until != null && now.isBefore(until)) return false
            loadingFirstPage[scope] = gen
            return true
        }
    }

    private fun endFirstPage(scope: FeedScope, gen: Long) {
        synchronized(lock) { if (loadingFirstPage[scope] == gen) loadingFirstPage.remove(scope) }
    }

    private fun throttle(scope: FeedScope, gen: Long, now: Instant, page: FeedPageResult) {
        val asked = if (page.throttled) Duration.ofSeconds(page.refreshAfterSeconds.toLong()) else Duration.ZERO
        val until = now.plus(maxOf(FEED_FIRST_PAGE_INTERVAL, asked))
        synchronized(lock) { nextFirstPage[scope] = Stamped(gen, until) }
    }

    private fun clearThrottleOf(scope: FeedScope, gen: Long) {
        synchronized(lock) { if (nextFirstPage[scope]?.generation == gen) nextFirstPage.remove(scope) }
    }

    private suspend fun <T> silently(block: suspend () -> T): T? = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        null
    }

    private fun FeedPageResult.ids(): Set<Long> = items.mapTo(HashSet()) { it.id }
}
