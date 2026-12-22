package org.bonchhub.community.feature.feed.domain

fun upsertingPost(
    existing: FeedPost?,
    incoming: FeedPost,
    takesReplyPreview: Boolean,
    keepsReplyCount: Boolean = false,
): FeedPost {
    if (existing == null) return incoming
    var merged = if (takesReplyPreview) {
        incoming
    } else {
        incoming.copy(
            isSeen = existing.isSeen,
            topReply = if (incoming.topReply?.reply?.id == existing.topReply?.reply?.id) incoming.topReply else existing.topReply,
        )
    }
    if (keepsReplyCount) merged = merged.copy(replyCount = existing.replyCount)
    if (incoming.readAt < existing.readAt) {
        merged = merged.copy(capabilities = existing.capabilities, readAt = existing.readAt)
    }
    return merged
}

fun withRepliesCapabilities(post: FeedPost, page: FeedRepliesPage): FeedPost {
    val counted = post.copy(replyCount = page.replyCount)
    return if (page.readAt >= post.readAt) counted.copy(capabilities = page.capabilities, readAt = page.readAt) else counted
}

fun applyingFramePost(current: FeedPost, frame: FeedPost): FeedPost =
    current.copy(
        body = frame.body,
        editedAt = frame.editedAt,
        editableUntil = frame.editableUntil,
        photos = frame.photos,
        views = maxOf(current.views, frame.views),
    )

data class FeedPlacementSnapshot(
    val posts: Map<Long, FeedPost>,
    val positions: Map<FeedScope, List<Pair<Long, Int>>>,
    val wallPositions: List<Pair<Long, Int>> = emptyList(),
)

fun FeedScopeState.removing(ids: Set<Long>): Pair<FeedScopeState, List<Pair<Long, Int>>> =
    removingIds(ids) to order.ids.positionsOf(ids)

fun FeedWallsState.removing(ids: Set<Long>): Pair<FeedWallsState, List<Pair<Long, Int>>> =
    removingIds(ids) to order.ids.positionsOf(ids)

private fun List<Long>.positionsOf(ids: Set<Long>): List<Pair<Long, Int>> =
    withIndex().filter { it.value in ids }.map { it.value to it.index }

fun FeedScopeState.restoring(positions: List<Pair<Long, Int>>, gone: Set<Long>): FeedScopeState =
    copy(order = order.restoring(positions, gone))

fun FeedWallsState.restoring(positions: List<Pair<Long, Int>>): FeedWallsState =
    copy(order = order.restoring(positions, emptySet()))

private fun <C> KeysetOrder<C>.restoring(positions: List<Pair<Long, Int>>, gone: Set<Long>): KeysetOrder<C> {
    var restored = this
    for ((id, index) in positions.sortedBy { it.second }) {
        if (id in gone) continue
        restored = restored.withInsertedAt(minOf(index, restored.ids.size), id)
    }
    return restored
}
