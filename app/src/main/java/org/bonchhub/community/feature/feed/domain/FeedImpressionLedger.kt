package org.bonchhub.community.feature.feed.domain

import org.bonchhub.community.feature.feed.data.FeedViewItemRequest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FeedViewRecord(
    @SerialName("postId") val postId: Long,
    @SerialName("dwellMs") val dwellMs: Long,
    @SerialName("position") val position: Int?,
    @SerialName("opened") val opened: Boolean,
)

@Serializable
data class FeedViewBatch(
    @SerialName("batchId") val batchId: String,
    @SerialName("items") val items: List<FeedViewRecord>,
)

@Serializable
data class FeedImpressionSnapshot(
    @SerialName("viewerId") val viewerId: String,
    @SerialName("inFlight") val inFlight: FeedViewBatch?,
    @SerialName("pending") val pending: List<FeedViewRecord>,
)

class FeedImpressionLedger(
    snapshotPending: List<FeedViewRecord> = emptyList(),
    inFlight: FeedViewBatch? = null,
) {
    private class Sighting(val since: Long, val position: Int)

    private val onScreen = HashMap<Long, Sighting>()
    private val pending = LinkedHashMap<Long, FeedViewRecord>()
    private var inFlight: FeedViewBatch? = inFlight

    init {
        snapshotPending.forEach(::add)
    }

    val visible: Set<Long> get() = onScreen.keys.toSet()

    val hasPending: Boolean get() = pending.isNotEmpty()

    fun appeared(postId: Long, position: Int, nowMs: Long) {
        onScreen.getOrPut(postId) { Sighting(nowMs, position) }
    }

    fun disappeared(postId: Long, nowMs: Long) {
        val sighting = onScreen.remove(postId) ?: return
        val dwell = nowMs - sighting.since
        if (dwell < FEED_VIEW_MIN_DWELL_MS) return
        add(FeedViewRecord(postId, dwell, sighting.position, opened = false))
    }

    fun opened(postId: Long) {
        add(FeedViewRecord(postId, 0, null, opened = true))
    }

    fun nextBatch(newBatchId: () -> String): FeedViewBatch? {
        inFlight?.let { return it }
        if (pending.isEmpty()) return null
        val taken = pending.values.take(FEED_VIEW_BATCH_LIMIT)
        taken.forEach { pending.remove(it.postId) }
        return FeedViewBatch(newBatchId(), taken).also { inFlight = it }
    }

    fun settle(batchId: String) {
        if (inFlight?.batchId == batchId) inFlight = null
    }

    fun clear() {
        onScreen.clear()
        pending.clear()
        inFlight = null
    }

    fun pendingRecords(): List<FeedViewRecord> = pending.values.toList()

    fun inFlightBatch(): FeedViewBatch? = inFlight

    private fun add(record: FeedViewRecord) {
        val existing = pending[record.postId]
        if (existing == null) {
            pending[record.postId] = record
            return
        }
        pending[record.postId] = existing.copy(
            dwellMs = existing.dwellMs + record.dwellMs,
            opened = existing.opened || record.opened,
            position = record.position?.let { minOf(existing.position ?: it, it) } ?: existing.position,
        )
    }
}

fun clampedViewItem(record: FeedViewRecord): FeedViewItemRequest = FeedViewItemRequest(
    postId = record.postId,
    dwellMs = record.dwellMs.coerceIn(0, FEED_VIEW_MAX_DWELL_MS),
    position = record.position?.coerceIn(0, FEED_VIEW_MAX_POSITION),
    opened = record.opened,
)

data class VisibleItem(val key: Any, val offset: Int, val size: Int)

fun visibleFeedPosts(
    items: List<VisibleItem>,
    visibleStart: Int,
    visibleEnd: Int,
    positionOf: (Long) -> Int?,
): Map<Long, Int> {
    val window = visibleEnd - visibleStart
    val result = LinkedHashMap<Long, Int>()
    for (item in items) {
        if (item.size <= 0) continue
        val key = item.key as? String ?: continue
        if (!key.startsWith(FEED_POST_KEY_PREFIX)) continue
        val id = key.substring(FEED_POST_KEY_PREFIX.length).toLongOrNull() ?: continue
        val overlap = minOf(visibleEnd, item.offset + item.size) - maxOf(visibleStart, item.offset)
        if (overlap < 0 || overlap * 2 < minOf(item.size, window)) continue
        val position = positionOf(id) ?: continue
        result[id] = position
    }
    return result
}
