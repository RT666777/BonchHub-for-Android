package org.bonchhub.community.feature.feed.domain

import androidx.compose.runtime.Immutable

@Immutable
data class KeysetGap<C>(val index: Int, val cursor: C, val tailCursor: C?, val tailHasMore: Boolean)

@Immutable
data class KeysetOrder<C>(
    val ids: List<Long> = emptyList(),
    val cursor: C? = null,
    val hasMore: Boolean = false,
    val gap: KeysetGap<C>? = null,
) {
    val nextCursor: C? get() = gap?.cursor ?: cursor.takeIf { hasMore }

    fun withFirstPage(page: KeysetPage<C>): KeysetOrder<C> {
        if (ids.isEmpty() || page.ids.isEmpty()) return KeysetOrder(page.ids, page.cursor, page.hasMore)
        val inPage = page.ids.toSet()
        val joinAt = ids.indexOf(page.ids.last())
        if (joinAt >= 0) {
            val tail = ids.drop(joinAt + 1).filterNot { it in inPage }
            val merged = page.ids + tail
            val gap = gap
            if (gap == null) return copy(ids = merged)
            if (gap.index > joinAt) {
                val keptAboveGap = ids.subList(joinAt + 1, minOf(gap.index, ids.size)).count { it !in inPage }
                return copy(ids = merged, gap = gap.copy(index = page.ids.size + keptAboveGap))
            }
            return KeysetOrder(merged, gap.tailCursor, gap.tailHasMore)
        }
        if (!page.hasMore) return KeysetOrder(page.ids, null, false)
        val pageCursor = page.cursor
        if (gap != null || pageCursor == null) return KeysetOrder(page.ids, page.cursor, page.hasMore)
        return KeysetOrder(
            ids = page.ids + ids.filterNot { it in inPage },
            cursor = cursor,
            hasMore = hasMore,
            gap = KeysetGap(index = page.ids.size, cursor = pageCursor, tailCursor = cursor, tailHasMore = hasMore),
        )
    }

    fun withMorePage(page: KeysetPage<C>): Pair<KeysetOrder<C>, Int> {
        val known = ids.toSet()
        val fresh = page.ids.filterNot { it in known }
        val gap = gap
        if (gap == null) {
            return copy(ids = ids + fresh, cursor = page.cursor, hasMore = page.hasMore) to fresh.size
        }
        val inserted = ids.take(gap.index) + fresh + ids.drop(gap.index)
        val metTail = page.ids.any { id -> ids.indexOf(id) >= gap.index }
        val pageCursor = page.cursor
        val next = if (metTail || !page.hasMore || pageCursor == null) {
            KeysetOrder(inserted, gap.tailCursor, gap.tailHasMore)
        } else {
            copy(ids = inserted, gap = gap.copy(index = gap.index + fresh.size, cursor = pageCursor))
        }
        return next to fresh.size
    }

    fun needsMore(lastVisibleIndex: Int, threshold: Int = FEED_LOAD_MORE_THRESHOLD): Boolean {
        val gap = gap
        if (gap != null) return lastVisibleIndex >= gap.index - threshold
        return hasMore && cursor != null && lastVisibleIndex >= ids.size - threshold
    }

    fun without(removed: Set<Long>): KeysetOrder<C> {
        if (removed.isEmpty() || ids.none { it in removed }) return this
        val gap = gap
        val newGap = gap?.copy(index = ids.take(gap.index).count { it !in removed })
        return copy(ids = ids.filterNot { it in removed }, gap = newGap)
    }

    fun withInsertedAt(index: Int, id: Long): KeysetOrder<C> {
        if (id in ids) return this
        val at = index.coerceIn(0, ids.size)
        val newIds = ids.toMutableList().apply { add(at, id) }
        val gap = gap
        return copy(ids = newIds, gap = if (gap != null && at <= gap.index) gap.copy(index = gap.index + 1) else gap)
    }
}

data class KeysetPage<C>(val ids: List<Long>, val cursor: C?, val hasMore: Boolean)
