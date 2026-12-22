package org.bonchhub.community.feature.feed.data

import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.feed.domain.FEED_VIEW_FLUSH_MS
import org.bonchhub.community.feature.feed.domain.FeedImpressionLedger
import org.bonchhub.community.feature.feed.domain.FeedImpressionSnapshot
import org.bonchhub.community.feature.feed.domain.FeedViewer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FeedImpressionTracker @Inject constructor(
    private val repository: FeedRepository,
    private val persistence: FeedImpressionPersistence,
    private val clock: AppClock,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val ledgerLock = Any()
    private val flushMutex = Mutex()

    private var ledger = FeedImpressionLedger()
    private val owners = HashMap<String, Map<Long, Int>>()
    private var boundViewer: String? = null
    private var ready = false
    private var epoch = 0L

    private val early = ArrayList<() -> Unit>()

    private var timer: Job? = null
    private var flushJob: Job? = null

    private var waitUntilMs = 0L

    private val persistRequests = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch {
            repository.viewer
                .filterNot { it == FeedViewer.Unknown }
                .map { (it as? FeedViewer.SignedIn)?.userId }
                .distinctUntilChanged()
                .collect { onViewer(it) }
        }
        scope.launch {
            for (request in persistRequests) {
                val (viewer, current) = synchronized(ledgerLock) { boundViewer to epoch }
                if (viewer != null) persist(viewer, current)
            }
        }
    }

    fun setVisible(owner: String, rows: Map<Long, Int>) {
        val nowMs = clock.instant().toEpochMilli()
        var changed = false
        val shouldFlush = synchronized(ledgerLock) {
            if (!ready) {
                early += { applyVisibleLocked(owner, rows, nowMs) }
                return
            }
            changed = applyVisibleLocked(owner, rows, nowMs)
            ledger.hasPending
        }
        if (changed) persistRequests.trySend(Unit)
        if (shouldFlush) scheduleFlush()
    }

    fun endSession(owner: String) {
        setVisible(owner, emptyMap())
        val isWaiting = synchronized(ledgerLock) {
            if (!ready) return
            clock.instant().toEpochMilli() < waitUntilMs
        }
        if (isWaiting) scheduleFlush() else flush()
    }

    fun opened(postId: Long) {
        synchronized(ledgerLock) {
            if (!ready) {
                early += { if (boundViewer != null) ledger.opened(postId) }
                return
            }
            if (boundViewer == null) return
            ledger.opened(postId)
        }
        persistRequests.trySend(Unit)
        scheduleFlush()
    }

    private suspend fun onViewer(id: String?) {
        val isFirstAnswer = synchronized(ledgerLock) { !ready }
        if (isFirstAnswer) adoptFirstViewer(id) else switchViewer(id)
    }

    private suspend fun adoptFirstViewer(id: String?) {
        val restored = persistence.read()
        val hasWork = synchronized(ledgerLock) {
            if (id != null && restored?.viewerId == id) {
                ledger = FeedImpressionLedger(restored.pending, restored.inFlight)
            }
            boundViewer = id
            ready = true
            early.forEach { it() }
            early.clear()
            hasWorkLocked()
        }
        if (restored != null && restored.viewerId != id) persistence.write(null)
        if (hasWork) {
            persistRequests.trySend(Unit)
            scheduleFlush()
        }
    }

    private suspend fun switchViewer(id: String?) {
        synchronized(ledgerLock) {
            epoch += 1
            ledger.clear()
            owners.clear()
            boundViewer = id
            waitUntilMs = 0
            timer?.cancel()
            timer = null
            flushJob?.cancel()
        }
        persistence.write(null)
    }

    private fun applyVisibleLocked(owner: String, rows: Map<Long, Int>, nowMs: Long): Boolean {
        if (boundViewer == null) return false
        val before = owners.values.flatMapTo(HashSet()) { it.keys }
        if (rows.isEmpty()) owners.remove(owner) else owners[owner] = rows
        val after = owners.values.flatMapTo(HashSet()) { it.keys }
        val left = before - after
        left.forEach { ledger.disappeared(it, nowMs) }
        (after - before).forEach { ledger.appeared(it, rows.getValue(it), nowMs) }
        return left.isNotEmpty()
    }

    private fun scheduleFlush() {
        synchronized(ledgerLock) {
            if (timer?.isActive == true) return
            val waitMs = maxOf(FEED_VIEW_FLUSH_MS, waitUntilMs - clock.instant().toEpochMilli())
            timer = scope.launch {
                delay(waitMs)
                synchronized(ledgerLock) { timer = null }
                flush()
            }
        }
    }

    private fun flush() {
        synchronized(ledgerLock) {
            flushJob = scope.launch { flushMutex.withLock { flushOnce() } }
        }
    }

    private suspend fun flushOnce() {
        val (batch, owner, taken) = synchronized(ledgerLock) {
            val viewer = boundViewer ?: return
            val next = ledger.nextBatch { UUID.randomUUID().toString().replace("-", "") } ?: return
            Triple(next, viewer, epoch)
        }
        persist(owner, taken)
        try {
            repository.recordViews(batch)
            settle(batch.batchId, taken)
        } catch (error: ApiException) {
            when {
                error.statusCode == 429 -> {
                    settle(batch.batchId, taken)
                    val retryAt = error.rateLimit?.retryAt?.toEpochMilli()
                    if (retryAt != null) synchronized(ledgerLock) { if (epoch == taken) waitUntilMs = retryAt }
                }
                error.statusCode in 400..499 -> settle(batch.batchId, taken)
                else -> Unit
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
        }
        val hasWork = synchronized(ledgerLock) {
            if (epoch != taken) return
            hasWorkLocked()
        }
        persist(owner, taken)
        if (hasWork) scheduleFlush()
    }

    private fun settle(batchId: String, taken: Long) {
        synchronized(ledgerLock) { if (epoch == taken) ledger.settle(batchId) }
    }

    private suspend fun persist(viewer: String, taken: Long) {
        val snapshot = synchronized(ledgerLock) {
            if (epoch != taken) return
            FeedImpressionSnapshot(viewer, ledger.inFlightBatch(), ledger.pendingRecords())
        }
        persistence.write(snapshot)
    }

    private fun hasWorkLocked(): Boolean = ledger.hasPending || ledger.inFlightBatch() != null
}
