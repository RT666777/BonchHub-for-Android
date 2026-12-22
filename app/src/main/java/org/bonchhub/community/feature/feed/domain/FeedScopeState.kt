package org.bonchhub.community.feature.feed.domain

import androidx.compose.runtime.Immutable

@Immutable
data class FeedScopeState(
    val order: KeysetOrder<String> = KeysetOrder(),
    val orderEpoch: Long = 0,
    val session: String? = null,
    val seenBoundaryPostId: Long? = null,
    val didLoad: Boolean = false,
    val isLoadingMore: Boolean = false,
    val emptyPagesInRow: Int = 0,
    val failure: Exception? = null,
    val signedOut: Boolean = false,
) {
    val postIds: List<Long> get() = order.ids

    @Suppress("UNUSED_PARAMETER")
    fun applyingFirstPage(page: FeedPageResult, mode: FeedRefresh): FeedScopeState {
        val pageIds = page.items.map { it.id }.distinct()
        val replaced = KeysetOrder(pageIds, page.nextCursor, page.hasMore)
        val next = when {
            !didLoad || postIds.isEmpty() -> replaced
            page.session != null ->
                if (page.session == session) {
                    val inPage = pageIds.toSet()
                    order.copy(
                        ids = pageIds + postIds.filterNot { it in inPage },
                        cursor = order.cursor?.let { shiftedCursor(it, page.newCount) },
                    )
                } else {
                    replaced
                }
            else -> order.withFirstPage(KeysetPage(pageIds, page.nextCursor, page.hasMore))
        }
        return copy(
            order = next,
            orderEpoch = orderEpoch + 1,
            session = page.session,
            seenBoundaryPostId = page.seenBoundaryPostId,
            didLoad = true,
            failure = null,
            signedOut = false,
            emptyPagesInRow = 0,
        )
    }

    fun acceptsMorePage(epoch: Long, cursor: String): Boolean =
        epoch == orderEpoch && order.nextCursor == cursor

    fun withMorePage(page: FeedPageResult): Pair<FeedScopeState, Int> {
        val pageIds = page.items.map { it.id }.distinct()
        val (next, added) = if (page.session != null) {
            val known = postIds.toSet()
            val fresh = pageIds.filterNot { it in known }
            order.copy(ids = postIds + fresh, cursor = page.nextCursor, hasMore = page.hasMore) to fresh.size
        } else {
            order.withMorePage(KeysetPage(pageIds, page.nextCursor, page.hasMore))
        }
        return copy(order = next, emptyPagesInRow = if (added == 0) emptyPagesInRow + 1 else 0) to added
    }

    fun needsMore(lastVisibleOrdinal: Int): Boolean =
        didLoad && !isLoadingMore && emptyPagesInRow < FEED_EMPTY_PAGE_RUN_LIMIT && order.needsMore(lastVisibleOrdinal)

    fun withPublished(postId: Long): FeedScopeState =
        if (didLoad) copy(order = order.withInsertedAt(0, postId)) else this

    fun removingIds(ids: Set<Long>): FeedScopeState = copy(order = order.without(ids))
}

@Immutable
data class FeedWallsState(
    val order: KeysetOrder<Long> = KeysetOrder(),
    val epoch: Long = 0,
    val didLoad: Boolean = false,
    val isLoadingMore: Boolean = false,
    val failure: Exception? = null,
) {
    val postIds: List<Long> get() = order.ids

    fun withFirstPage(page: FeedWallPage): FeedWallsState = copy(
        order = order.withFirstPage(KeysetPage(page.ids(), page.nextBeforeId, page.hasMore)),
        epoch = epoch + 1,
        didLoad = true,
        failure = null,
    )

    fun acceptsMorePage(epoch: Long, beforeId: Long): Boolean =
        epoch == this.epoch && order.nextCursor == beforeId

    fun withMorePage(page: FeedWallPage): Pair<FeedWallsState, Int> {
        val (next, added) = order.withMorePage(KeysetPage(page.ids(), page.nextBeforeId, page.hasMore))
        return copy(order = next) to added
    }

    fun removingIds(ids: Set<Long>): FeedWallsState = copy(order = order.without(ids))

    fun needsMore(lastVisibleOrdinal: Int): Boolean =
        didLoad && !isLoadingMore && order.needsMore(lastVisibleOrdinal)
}

private fun FeedWallPage.ids(): List<Long> = items.map { it.first.id }.distinct()

fun shiftedCursor(cursor: String, by: Int): String {
    if (by <= 0) return cursor
    val parts = cursor.split(':', limit = 2)
    if (parts.size != 2) return cursor
    val offset = parts[1].toLongOrNull() ?: return cursor
    return "${parts[0]}:${offset + by}"
}

fun counterIdsAfterFirstPage(newOrder: List<Long>, shown: Set<Long>, pageIds: Set<Long>): List<Long> =
    newOrder.filter { it in shown && it !in pageIds }.take(FEED_COUNTERS_BATCH)

fun missingAfterCounters(requested: List<Long>, returned: List<FeedPost>): Set<Long> =
    requested.distinct().take(FEED_COUNTERS_BATCH).toSet() - returned.map { it.id }.toSet()
