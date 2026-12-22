package org.bonchhub.community.feature.feed.domain

import org.bonchhub.community.feature.wall.domain.PostPhoto
import org.bonchhub.community.feature.wall.domain.ReactionCount
import org.bonchhub.community.feature.wall.domain.ReactionSummary
import org.bonchhub.community.feature.wall.domain.WallAuthor
import org.bonchhub.community.feature.wall.domain.WallCapabilities
import org.bonchhub.community.feature.wall.domain.WallPost
import java.time.Instant

internal val Epoch: Instant = Instant.parse("2026-10-30T12:00:00Z")

internal fun feedAuthor(id: String = "u1", profileVisible: Boolean = true) = FeedAuthor(
    userId = id,
    name = "Автор $id",
    username = null,
    avatarUrl = null,
    group = null,
    isOfficial = false,
    profileVisible = profileVisible,
)

internal fun photo(id: Long) = PostPhoto(id, "u$id", "p$id", 100, 100, null)

internal fun feedPoll(votes: List<Int> = listOf(2, 1), myVote: Long? = null, closesAt: Instant? = null, closed: Boolean = false) =
    FeedPoll(
        options = votes.mapIndexed { index, count -> FeedPollOption(id = index + 1L, title = "Вариант ${index + 1}", votes = count) },
        myVote = myVote,
        closesAt = closesAt,
        isClosedOnServer = closed,
    )

internal fun reactions(total: Int = 0, version: Long = 1) =
    if (total == 0) ReactionSummary.None.copy(version = version)
    else ReactionSummary(listOf(ReactionCount("👍", total)), mine = null, version = version, isMineKnown = true)

internal fun feedPost(
    id: Long,
    author: FeedAuthor = feedAuthor(),
    body: String = "Запись $id",
    capabilities: FeedCapabilities = FeedCapabilities.None,
    readAt: Long = 1,
    replyCount: Int = 0,
    views: Int = 0,
    topReply: FeedTopReply? = null,
    isSeen: Boolean = false,
    photos: List<PostPhoto> = emptyList(),
    poll: FeedPoll? = null,
    lesson: FeedLesson? = null,
    editableUntil: Instant? = null,
) = FeedPost(
    id = id,
    author = author,
    body = body,
    createdAt = Epoch,
    editedAt = null,
    editableUntil = editableUntil,
    clientPostId = null,
    audience = FeedAudience.EVERYONE,
    replyPolicy = FeedReplyPolicy.EVERYONE,
    photos = photos,
    poll = poll,
    lesson = lesson,
    reactions = ReactionSummary.None,
    replyCount = replyCount,
    views = views,
    topReply = topReply,
    isSeen = isSeen,
    capabilities = capabilities,
    readAt = readAt,
)

internal fun feedReply(
    id: Long,
    rootId: Long? = null,
    author: FeedAuthor = feedAuthor(),
    children: List<FeedReply> = emptyList(),
    createdAt: Instant = Epoch.plusSeconds(id),
    likes: Int = 0,
    deleted: Boolean = false,
    clientReplyId: String? = null,
    body: String = if (deleted) "" else "Ответ $id",
    postId: Long = 1,
) = FeedReply(
    id = id,
    postId = postId,
    rootId = rootId,
    author = author,
    body = body,
    createdAt = createdAt,
    isDeleted = deleted,
    replyTo = null,
    clientReplyId = clientReplyId,
    reactions = reactions(likes),
    children = children,
)

internal fun topReply(replyId: Long) = FeedTopReply(feedReply(replyId), childCount = 0, reason = FeedReplyPreviewReason.POPULAR)

internal fun feedPage(
    ids: List<Long>,
    session: String? = null,
    nextCursor: String? = null,
    hasMore: Boolean = false,
    newCount: Int = 0,
    seenBoundary: Long? = null,
    scope: FeedScope = FeedScope.FOR_YOU,
) = FeedPageResult(
    scope = scope,
    session = session,
    items = ids.map { feedPost(it) },
    nextCursor = nextCursor,
    hasMore = hasMore,
    seenBoundaryPostId = seenBoundary,
    newCount = newCount,
    throttled = false,
    refreshAfterSeconds = 10,
)

internal fun repliesPage(
    roots: List<FeedReply>,
    sort: FeedReplySort = FeedReplySort.TOP,
    nextOffset: Int? = null,
    readAt: Long = 1,
    capabilities: FeedCapabilities = FeedCapabilities.None,
    replyCount: Int = roots.size,
) = FeedRepliesPage(
    postId = 1,
    sort = sort,
    threads = roots,
    replyCount = replyCount,
    nextOffset = nextOffset,
    capabilities = capabilities,
    readAt = readAt,
)

internal fun wallPost(id: Long, authorId: String = "w$id", ownerId: String = "owner") = WallPost(
    id = id,
    ownerUserId = ownerId,
    author = WallAuthor(authorId, "Автор", null, null),
    body = "Стена $id",
    createdAt = Epoch,
    editedAt = null,
    editableUntil = null,
    clientPostId = null,
    photos = emptyList(),
    reactions = ReactionSummary.None,
    commentsCount = 0,
    isPinned = false,
)

internal fun wallExtras(ownerId: String = "owner") =
    FeedWallExtras(WallAuthor(ownerId, "Хозяин", null, null), WallCapabilities.Unknown)

internal fun thread(
    roots: List<FeedReply>,
    sort: FeedReplySort = FeedReplySort.TOP,
    nextOffset: Int? = null,
    order: List<Long> = roots.map { it.id },
) = FeedReplyThread(sort = sort, roots = roots, order = order, nextOffset = nextOffset)
