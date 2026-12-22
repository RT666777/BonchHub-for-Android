package org.bonchhub.community.feature.feed.domain

import androidx.compose.runtime.Immutable

@Immutable
data class FeedReplyThread(
    val sort: FeedReplySort,
    val roots: List<FeedReply>,
    val order: List<Long>,
    val nextOffset: Int?,
    val isLoadingMore: Boolean = false,
    val sending: Set<String> = emptySet(),
    val token: Long = 0,
) {
    fun withFirstPage(page: FeedRepliesPage): FeedReplyThread = copy(
        sort = page.sort,
        roots = page.threads,
        order = page.threads.map { it.id },
        nextOffset = page.nextOffset,
    )

    fun withRefreshedFirstPage(page: FeedRepliesPage): FeedReplyThread {
        if (sort != page.sort) return withFirstPage(page)
        val fresh = page.threads.associateBy { it.id }
        val replaced = roots.map { fresh[it.id] ?: it }
        val known = roots.mapTo(HashSet()) { it.id }
        val pageIds = page.threads.map { it.id }
        val inPage = pageIds.toSet()
        return copy(
            roots = replaced + page.threads.filter { it.id !in known },
            order = pageIds + order.filterNot { it in inPage },
            nextOffset = if (roots.isEmpty()) page.nextOffset else nextOffset,
        )
    }

    fun withMorePage(page: FeedRepliesPage): FeedReplyThread {
        if (page.sort != sort) return this
        val known = roots.mapTo(HashSet()) { it.id }
        val added = page.threads.filter { it.id !in known }
        return copy(
            roots = roots + added,
            order = order + added.map { it.id },
            nextOffset = page.nextOffset,
            isLoadingMore = false,
        )
    }

    fun inserting(reply: FeedReply, replyCount: Int?, currentCount: Int): Pair<FeedReplyThread, Int> {
        val rootId = reply.rootId
        if (rootId != null) {
            val parent = roots.firstOrNull { it.id == rootId } ?: return this to (replyCount ?: currentCount)
            val isNew = parent.children.none { it.id == reply.id }
            val thread = if (isNew) {
                copy(roots = roots.map { if (it.id == rootId) it.copy(children = it.children + reply) else it })
            } else {
                this
            }
            return thread to (replyCount ?: if (isNew) currentCount + 1 else currentCount)
        }
        val isNew = roots.none { it.id == reply.id }
        val thread = if (isNew) copy(roots = roots + reply) else this
        return thread to (replyCount ?: if (isNew) currentCount + 1 else currentCount)
    }

    fun removing(replyId: Long): Pair<FeedReplyThread, ReplyRemoval>? {
        val rootIndex = roots.indexOfFirst { it.id == replyId }
        if (rootIndex >= 0) {
            val root = roots[rootIndex]
            val removal = ReplyRemoval(
                postId = root.postId,
                root = root,
                rootIndex = rootIndex,
                child = null,
                parentId = null,
                childIndex = null,
                removedIds = setOf(root.id) + root.children.map { it.id },
                preview = null,
            )
            return copy(roots = roots.filterIndexed { index, _ -> index != rootIndex }) to removal
        }
        val parent = roots.firstOrNull { root -> root.children.any { it.id == replyId } } ?: return null
        val childIndex = parent.children.indexOfFirst { it.id == replyId }
        val child = parent.children[childIndex]
        val removal = ReplyRemoval(
            postId = child.postId,
            root = null,
            rootIndex = null,
            child = child,
            parentId = parent.id,
            childIndex = childIndex,
            removedIds = setOf(child.id),
            preview = null,
        )
        val thread = copy(
            roots = roots.map { root ->
                if (root.id == parent.id) root.copy(children = root.children.filterIndexed { index, _ -> index != childIndex }) else root
            },
        )
        return thread to removal
    }

    fun restoringReply(removal: ReplyRemoval): FeedReplyThread {
        removal.root?.let { root ->
            if (roots.any { it.id == root.id }) return this
            val at = minOf(removal.rootIndex ?: roots.size, roots.size)
            return copy(roots = roots.toMutableList().apply { add(at, root) })
        }
        val child = removal.child ?: return this
        val parentId = removal.parentId ?: return this
        return copy(
            roots = roots.map { root ->
                if (root.id != parentId || root.children.any { it.id == child.id }) {
                    root
                } else {
                    val at = minOf(removal.childIndex ?: root.children.size, root.children.size)
                    root.copy(children = root.children.toMutableList().apply { add(at, child) })
                }
            },
        )
    }
}

@Immutable
data class ReplyRemoval(
    val postId: Long,
    val root: FeedReply?,
    val rootIndex: Int?,
    val child: FeedReply?,
    val parentId: Long?,
    val childIndex: Int?,
    val removedIds: Set<Long>,
    val preview: FeedTopReply?,
)

sealed interface FeedThreadToggle {
    data class ShowMore(val hidden: Int) : FeedThreadToggle
    data object Collapse : FeedThreadToggle
}

fun sortedRoots(roots: List<FeedReply>, sort: FeedReplySort): List<FeedReply> = when (sort) {
    FeedReplySort.TOP -> roots.sortedWith(compareByDescending<FeedReply> { it.reactionsTotal }.thenBy { it.id })
    FeedReplySort.RECENT -> roots.sortedByDescending { it.id }
}

fun orderedRoots(thread: FeedReplyThread, shownSort: FeedReplySort): List<FeedReply> {
    if (thread.sort != shownSort) return sortedRoots(thread.roots, shownSort)
    val byId = thread.roots.associateBy { it.id }
    val frozen = thread.order.toSet()
    val fresh = thread.roots
        .filter { it.id !in frozen }
        .sortedWith(compareByDescending<FeedReply> { it.createdAt }.thenByDescending { it.id })
    return fresh + thread.order.mapNotNull(byId::get)
}

fun visibleChildren(root: FeedReply, expanded: Boolean, pinned: Set<Long>): List<FeedReply> =
    if (expanded) {
        root.children
    } else {
        root.children.filterIndexed { index, child -> index < FEED_COLLAPSED_CHILDREN || child.id in pinned }
    }

fun threadToggle(root: FeedReply, expanded: Boolean, pinned: Set<Long>): FeedThreadToggle? {
    val hidden = root.children.size - visibleChildren(root, expanded, pinned).size
    return when {
        hidden > 0 -> FeedThreadToggle.ShowMore(hidden)
        expanded && root.children.size > FEED_COLLAPSED_CHILDREN -> FeedThreadToggle.Collapse
        else -> null
    }
}

fun admitsCreatedFrame(reply: FeedReply, sending: Set<String>, blocked: Set<String>): Boolean =
    reply.clientReplyId?.let { it in sending } != true && reply.author.userId !in blocked

fun canDeleteReply(reply: FeedReply, viewerId: String?, capabilities: FeedCapabilities): Boolean =
    !reply.isDeleted && (reply.author.userId == viewerId || capabilities.isMine || capabilities.isModerator)

fun liveReplyTarget(target: FeedReply?, thread: FeedReplyThread?): FeedReply? {
    if (target == null || thread == null) return target
    val found = thread.roots.firstNotNullOfOrNull { root ->
        if (root.id == target.id) root else root.children.firstOrNull { it.id == target.id }
    }
    return found?.takeUnless { it.isDeleted }
}
