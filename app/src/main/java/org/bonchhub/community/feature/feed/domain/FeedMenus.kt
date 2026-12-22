package org.bonchhub.community.feature.feed.domain

import org.bonchhub.community.feature.wall.domain.WallPost
import java.time.Instant

enum class FeedPostAction { REPLY, COPY, NOT_INTERESTED, MUTE, EDIT, DELETE, REPORT }

fun feedPostMenu(post: FeedPost, isSignedIn: Boolean, now: Instant, onPostScreen: Boolean): List<FeedPostAction> =
    buildList {
        val capabilities = post.capabilities
        if (capabilities.canReply) add(FeedPostAction.REPLY)
        if (post.body.isNotEmpty()) add(FeedPostAction.COPY)
        if (isSignedIn && !capabilities.isMine && !onPostScreen) {
            add(FeedPostAction.NOT_INTERESTED)
            add(FeedPostAction.MUTE)
        }
        if (post.isEditable(now)) add(FeedPostAction.EDIT)
        if (capabilities.canDelete) add(FeedPostAction.DELETE)
        if (isSignedIn && !capabilities.isMine) add(FeedPostAction.REPORT)
    }

enum class FeedReplyAction { REPLY, COPY, DELETE, REPORT }

fun feedReplyMenu(reply: FeedReply, post: FeedPost, viewerId: String?): List<FeedReplyAction> = buildList {
    if (post.acceptsReplies && !reply.isDeleted) add(FeedReplyAction.REPLY)
    if (reply.body.isNotEmpty()) add(FeedReplyAction.COPY)
    if (canDeleteReply(reply, viewerId, post.capabilities)) add(FeedReplyAction.DELETE)
    if (viewerId != null && reply.author.userId != viewerId && !reply.isDeleted) add(FeedReplyAction.REPORT)
}

enum class FeedWallAction { COPY, MUTE, REPORT }

fun feedWallMenu(post: WallPost, viewerId: String?): List<FeedWallAction> = buildList {
    if (post.body.isNotBlank()) add(FeedWallAction.COPY)
    if (viewerId != null && post.author.userId != viewerId) {
        add(FeedWallAction.MUTE)
        add(FeedWallAction.REPORT)
    }
}

fun showsFollow(post: FeedPost, viewerId: String?): Boolean =
    post.author.userId != viewerId &&
        !post.capabilities.isMine &&
        (post.author.profileVisible || post.capabilities.followsAuthor)
