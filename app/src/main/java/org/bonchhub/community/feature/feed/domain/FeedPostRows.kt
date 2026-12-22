package org.bonchhub.community.feature.feed.domain

sealed interface FeedPostRow {
    val key: String
    val contentType: String

    data object Hero : FeedPostRow {
        override val key = "hero"
        override val contentType = "hero"
    }

    data class Header(val count: Int, val showsSort: Boolean) : FeedPostRow {
        override val key = "replies-header"
        override val contentType = "replies-header"
    }

    data object RepliesLoading : FeedPostRow {
        override val key = "replies-loading"
        override val contentType = "replies-loading"
    }

    data class Note(val text: FeedPostNote) : FeedPostRow {
        override val key = "replies-note"
        override val contentType = "replies-note"
    }

    data class Reply(val reply: FeedReply, val nested: Boolean, val isAuthorOfPost: Boolean) : FeedPostRow {
        override val key = "reply-${reply.id}"
        override val contentType = if (nested) "reply-nested" else "reply"
    }

    data class Toggle(val rootId: Long, val toggle: FeedThreadToggle) : FeedPostRow {
        override val key = "toggle-$rootId"
        override val contentType = "reply-toggle"
    }

    data object LoadingMore : FeedPostRow {
        override val key = "replies-more"
        override val contentType = "spinner"
    }
}

sealed interface FeedPostNote {
    data object Empty : FeedPostNote

    data class EmptyClosed(val denial: String?, val offersSignIn: Boolean) : FeedPostNote
    data class Closed(val denial: String?, val offersSignIn: Boolean) : FeedPostNote

    data class RepliesFailed(val error: Exception) : FeedPostNote
}

fun feedPostRows(
    post: FeedPost,
    thread: FeedReplyThread?,
    shownSort: FeedReplySort,
    expanded: Set<Long>,
    pinned: Set<Long>,
    repliesFailure: Exception?,
    blocked: Set<String>,
): List<FeedPostRow> {
    val rows = ArrayList<FeedPostRow>()
    rows += FeedPostRow.Hero
    rows += FeedPostRow.Header(
        count = post.replyCount,
        showsSort = thread != null && (thread.roots.size > 1 || thread.nextOffset != null),
    )
    if (thread == null) {
        rows += if (repliesFailure != null) FeedPostRow.Note(FeedPostNote.RepliesFailed(repliesFailure)) else FeedPostRow.RepliesLoading
        return rows
    }

    val denial = post.capabilities.replyDenial
    val denialText = denial?.message
    val offersSignIn = denial?.code == SIGN_IN_DENIAL
    when {
        thread.roots.isEmpty() ->
            rows += FeedPostRow.Note(
                if (post.acceptsReplies) FeedPostNote.Empty else FeedPostNote.EmptyClosed(denialText, offersSignIn),
            )
        !post.acceptsReplies -> rows += FeedPostRow.Note(FeedPostNote.Closed(denialText, offersSignIn))
    }

    for (root in orderedRoots(thread, shownSort)) {
        if (root.author.userId in blocked) continue
        val visibleRoot = root.copy(children = root.children.filter { it.author.userId !in blocked })
        val isExpanded = root.id in expanded
        rows += FeedPostRow.Reply(root, nested = false, isAuthorOfPost = root.author.userId == post.author.userId)
        for (child in visibleChildren(visibleRoot, isExpanded, pinned)) {
            rows += FeedPostRow.Reply(child, nested = true, isAuthorOfPost = child.author.userId == post.author.userId)
        }
        threadToggle(visibleRoot, isExpanded, pinned)?.let { rows += FeedPostRow.Toggle(root.id, it) }
    }
    if (thread.isLoadingMore) rows += FeedPostRow.LoadingMore
    return rows
}

private const val SIGN_IN_DENIAL = "sign_in"
