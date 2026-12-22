package org.bonchhub.community.feature.wall.domain

import androidx.compose.runtime.Immutable

@Immutable
data class WallFeedOrder(
    val postIds: List<Long> = emptyList(),
    val pinnedId: Long? = null,
    val nextBeforeId: Long? = null,
    val hasMore: Boolean = false,
) {
    val ordered: List<Long>
        get() = pinnedId?.let { pinned -> listOf(pinned) + postIds.filter { it != pinned } } ?: postIds

    val canLoadMore: Boolean get() = hasMore && nextBeforeId != null

    fun withFirstPage(page: List<Long>, pinnedId: Long?, nextBeforeId: Long?, hasMore: Boolean): WallFeedOrder {
        val boundary = page.lastOrNull()
        val joinAt = boundary?.let(postIds::indexOf) ?: -1
        return if (joinAt >= 0) {
            val fresh = page.toSet()
            copy(
                postIds = page + postIds.drop(joinAt + 1).filterNot { it in fresh },
                pinnedId = pinnedId,
            )
        } else {
            WallFeedOrder(postIds = page, pinnedId = pinnedId, nextBeforeId = nextBeforeId, hasMore = hasMore)
        }
    }

    fun withOlderPage(page: List<Long>, nextBeforeId: Long?, hasMore: Boolean): WallFeedOrder {
        val known = postIds.toSet()
        return copy(postIds = postIds + page.filterNot { it in known }, nextBeforeId = nextBeforeId, hasMore = hasMore)
    }

    fun withNewPost(id: Long): WallFeedOrder =
        if (id in postIds || id == pinnedId) this else copy(postIds = listOf(id) + postIds)

    fun without(id: Long): WallFeedOrder =
        copy(postIds = postIds - id, pinnedId = pinnedId.takeIf { it != id })

    fun withPinned(id: Long?): WallFeedOrder {
        val previous = pinnedId
        val ids = if (previous != null && previous != id && previous !in postIds) {
            (postIds + previous).sortedDescending()
        } else {
            postIds
        }
        return copy(postIds = ids, pinnedId = id)
    }

    fun visible(ownerUserId: String, blocked: Set<String>, authorOf: (Long) -> String?): List<Long> =
        ordered.filter { id ->
            val author = authorOf(id) ?: return@filter false
            author == ownerUserId || author !in blocked
        }
}
