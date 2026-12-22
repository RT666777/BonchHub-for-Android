package org.bonchhub.community.feature.notificationfeed.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.notificationfeed.domain.FeedSnapshot
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Retrofit
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

private val FRESHNESS = 1.minutes

@Singleton
class NotificationFeedRepository @Inject constructor(
    private val remote: NotificationFeedRemoteDataSource,
    private val cache: DocumentCache,
    private val clock: AppClock,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val lock = Mutex()

    private var tick = 0L
    private val operations = mutableListOf<PendingOp>()

    private class PendingOp(val userId: String, val op: FeedOp) {
        var settledAt: Long? = null
    }

    private val fetchedAt = mutableMapOf<String, Instant>()
    private val inFlight = mutableMapOf<String, Deferred<Unit>>()
    private val loadingMore = mutableSetOf<String>()

    fun observe(userId: String): Flow<FeedSnapshot?> =
        cache.observe(key(userId), FeedDocumentDto.serializer(), FeedDocumentDto::toDomain)

    fun observeUnreadCount(userId: String): Flow<Int> =
        cache.observe(key(userId), FeedDocumentDto.serializer()).map { it?.unreadCount ?: 0 }.distinctUntilChanged()

    suspend fun hasCached(userId: String): Boolean = cache.read(key(userId), FeedDocumentDto.serializer()) { it } != null

    suspend fun refreshIfStale(userId: String) {
        val last = lock.withLock { fetchedAt[userId] }
        if (last != null && last.isAfter(clock.instant().minusSeconds(FRESHNESS.inWholeSeconds))) return
        refresh(userId)
    }

    suspend fun refresh(userId: String) {
        val request = lock.withLock {
            inFlight[userId]?.takeIf { it.isActive } ?: scope.async { fetchFirstPage(userId) }.also { inFlight[userId] = it }
        }
        try {
            request.await()
        } finally {
            lock.withLock { if (inFlight[userId] === request && !request.isActive) inFlight.remove(userId) }
        }
    }

    fun invalidate() {
        scope.launch { lock.withLock { fetchedAt.clear() } }
    }

    private suspend fun fetchFirstPage(userId: String) {
        val departedAt = lock.withLock { ++tick }
        val page = remote.page(FEED_PAGE_SIZE, beforeId = null)
        lock.withLock {
            val now = clock.instant()
            val merged = pendingOver(userId, departedAt).fold(mergeFirstPage(read(userId), page)) { document, op ->
                op.applyTo(document, now)
            }
            write(userId, merged)
            fetchedAt[userId] = now
            operations.removeAll { it.userId == userId && (it.settledAt ?: Long.MAX_VALUE) < departedAt }
        }
    }

    suspend fun loadMore(userId: String): Boolean {
        val beforeId = lock.withLock {
            val document = read(userId) ?: return false
            if (!document.hasMore || userId in loadingMore) return false
            loadingMore += userId
            document.items.lastOrNull()?.id
        } ?: run {
            lock.withLock { loadingMore -= userId }
            return false
        }
        try {
            val page = remote.page(FEED_PAGE_SIZE, beforeId)
            lock.withLock {
                val document = read(userId) ?: return true
                val pending = operations.any { it.userId == userId && it.settledAt == null }
                val now = clock.instant()
                val appended = pendingOver(userId, Long.MAX_VALUE).fold(appendPage(document, page, keepCount = pending)) { doc, op ->
                    op.applyTo(doc, now)
                }
                write(userId, appended)
            }
            return true
        } finally {
            lock.withLock { loadingMore -= userId }
        }
    }

    fun markRead(userId: String, id: Long) = perform(userId, FeedOp.Read(setOf(id))) { remote.markRead(listOf(id), all = false) }

    fun markAllRead(userId: String) {
        scope.launch {
            val through = lock.withLock { read(userId)?.items?.maxOfOrNull { it.id } } ?: Long.MAX_VALUE
            perform(userId, FeedOp.ReadAll(through)) { remote.markRead(emptyList(), all = true) }
        }
    }

    fun dismiss(userId: String, id: Long) = perform(userId, FeedOp.Dismiss(setOf(id))) { remote.dismiss(listOf(id), all = false) }

    fun clear(userId: String) {
        scope.launch {
            val through = lock.withLock { read(userId)?.items?.maxOfOrNull { it.id } } ?: Long.MAX_VALUE
            perform(userId, FeedOp.Clear(through)) { remote.dismiss(emptyList(), all = true) }
        }
    }

    private fun perform(userId: String, op: FeedOp, request: suspend () -> Int) {
        scope.launch {
            val pending = PendingOp(userId, op)
            lock.withLock {
                val document = read(userId) ?: return@launch
                val next = op.applyTo(document, clock.instant())
                if (next == document) return@launch
                operations += pending
                write(userId, next)
            }
            try {
                val serverUnread = request()
                lock.withLock {
                    pending.settledAt = ++tick
                    val othersPending = operations.any { it.userId == userId && it.settledAt == null }
                    if (!othersPending) {
                        read(userId)?.let { document ->
                            if (document.unreadCount != serverUnread) write(userId, document.copy(unreadCount = serverUnread))
                        }
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                lock.withLock {
                    pending.settledAt = ++tick
                    fetchedAt.remove(userId)
                }
            }
        }
    }

    private fun pendingOver(userId: String, departedAt: Long): List<FeedOp> =
        operations.filter { it.userId == userId && (it.settledAt ?: Long.MAX_VALUE) >= departedAt }.map { it.op }

    private suspend fun read(userId: String): FeedDocumentDto? = cache.read(key(userId), FeedDocumentDto.serializer()) { it }

    private suspend fun write(userId: String, document: FeedDocumentDto) =
        cache.write(key(userId), FeedDocumentDto.serializer(), document)

    private fun key(userId: String) = "$KEY_PREFIX:$userId"

    private companion object {
        const val KEY_PREFIX = "notification_feed"
    }
}

@Module
@InstallIn(SingletonComponent::class)
object NotificationFeedDataModule {
    @Provides
    @Singleton
    fun provideNotificationFeedApi(@SessionClient retrofit: Retrofit): NotificationFeedApi =
        retrofit.create(NotificationFeedApi::class.java)

    @Provides
    @Singleton
    fun provideNotificationFeedRemoteDataSource(
        mock: dagger.Lazy<MockNotificationFeedRemoteDataSource>,
        real: dagger.Lazy<RetrofitNotificationFeedRemoteDataSource>,
    ): NotificationFeedRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
