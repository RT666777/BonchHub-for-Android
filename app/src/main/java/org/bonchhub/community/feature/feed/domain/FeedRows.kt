package org.bonchhub.community.feature.feed.domain

import org.bonchhub.community.feature.wall.domain.WallPost

const val FEED_POST_KEY_PREFIX = "feed-post-"

sealed interface FeedRow {
    val key: String
    val contentType: String

    data class Post(val post: FeedPost) : FeedRow {
        override val key = "$FEED_POST_KEY_PREFIX${post.id}"
        override val contentType = "post"
    }

    data object SeenBoundary : FeedRow {
        override val key = "feed-seen-boundary"
        override val contentType = "boundary"
    }

    data object LoadingMore : FeedRow {
        override val key = "feed-loading-more"
        override val contentType = "spinner"
    }

    data object Gap : FeedRow {
        override val key = "feed-gap"
        override val contentType = "spinner"
    }

    data class Wall(val post: WallPost, val extras: FeedWallExtras?) : FeedRow {
        override val key = "feed-wall-${post.id}"
        override val contentType = "wall"
    }

    data object WallsLoadingMore : FeedRow {
        override val key = "feed-walls-loading"
        override val contentType = "spinner"
    }
}

fun feedRows(state: FeedScopeState, posts: Map<Long, FeedPost>): List<FeedRow> {
    val rows = ArrayList<FeedRow>()
    val gap = state.order.gap
    val seen = HashSet<Long>()
    var gapDrawn = false
    state.postIds.forEachIndexed { index, id ->
        if (gap != null && index == gap.index) {
            rows += FeedRow.Gap
            gapDrawn = true
        }
        val post = posts[id] ?: return@forEachIndexed
        if (!seen.add(id)) return@forEachIndexed
        if (id == state.seenBoundaryPostId) rows += FeedRow.SeenBoundary
        rows += FeedRow.Post(post)
    }
    if (gap != null && !gapDrawn) rows += FeedRow.Gap
    if (state.isLoadingMore && gap == null) rows += FeedRow.LoadingMore
    return rows
}

fun wallRows(
    state: FeedWallsState,
    walls: Map<Long, WallPost>,
    extras: Map<Long, FeedWallExtras>,
    blocked: Set<String>,
): List<FeedRow> {
    val rows = ArrayList<FeedRow>()
    val gap = state.order.gap
    val visible = visibleWallIds(state.postIds, walls, extras, blocked).toSet()
    val seen = HashSet<Long>()
    var gapDrawn = false
    state.postIds.forEachIndexed { index, id ->
        if (gap != null && index == gap.index) {
            rows += FeedRow.Gap
            gapDrawn = true
        }
        if (id in visible && seen.add(id)) rows += FeedRow.Wall(walls.getValue(id), extras[id])
    }
    if (gap != null && !gapDrawn) rows += FeedRow.Gap
    if (state.isLoadingMore && gap == null) rows += FeedRow.WallsLoadingMore
    return rows
}

fun visibleWallIds(
    wallIds: List<Long>,
    walls: Map<Long, WallPost>,
    extras: Map<Long, FeedWallExtras>,
    blocked: Set<String>,
): List<Long> = wallIds.distinct().filter { id ->
    val post = walls[id] ?: return@filter false
    val owner = extras[id]?.owner?.userId ?: post.ownerUserId
    post.author.userId !in blocked && owner !in blocked
}
