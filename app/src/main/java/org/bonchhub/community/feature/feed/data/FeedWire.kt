package org.bonchhub.community.feature.feed.data

import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.time.parseServerTimestamp
import org.bonchhub.community.core.video.data.VideoMediaDto
import org.bonchhub.community.feature.feed.domain.FeedAudience
import org.bonchhub.community.feature.feed.domain.FeedAuthor
import org.bonchhub.community.feature.feed.domain.FeedCapabilities
import org.bonchhub.community.feature.feed.domain.FeedException
import org.bonchhub.community.feature.feed.domain.FeedLesson
import org.bonchhub.community.feature.feed.domain.FeedMutedAuthor
import org.bonchhub.community.feature.feed.domain.FeedPageResult
import org.bonchhub.community.feature.feed.domain.FeedPoll
import org.bonchhub.community.feature.feed.domain.FeedPollOption
import org.bonchhub.community.feature.feed.domain.FeedPost
import org.bonchhub.community.feature.feed.domain.FeedPostEvent
import org.bonchhub.community.feature.feed.domain.FeedReply
import org.bonchhub.community.feature.feed.domain.FeedReplyAddressee
import org.bonchhub.community.feature.feed.domain.FeedReplyPolicy
import org.bonchhub.community.feature.feed.domain.FeedReplyPreviewReason
import org.bonchhub.community.feature.feed.domain.FeedRepliesPage
import org.bonchhub.community.feature.feed.domain.FeedReplySort
import org.bonchhub.community.feature.feed.domain.FeedScope
import org.bonchhub.community.feature.feed.domain.FeedTopReply
import org.bonchhub.community.feature.feed.domain.FeedWallExtras
import org.bonchhub.community.feature.feed.domain.FeedWallPage
import org.bonchhub.community.feature.wall.data.WallAuthorDto
import org.bonchhub.community.feature.wall.data.WallCapabilitiesDto
import org.bonchhub.community.feature.wall.data.WallDenialDto
import org.bonchhub.community.feature.wall.data.WallPhotoDto
import org.bonchhub.community.feature.wall.data.WallPostDto
import org.bonchhub.community.feature.wall.data.WallReactionDto
import org.bonchhub.community.feature.wall.data.WallReactionRequest
import org.bonchhub.community.feature.wall.data.WallReactionUpdateDto
import org.bonchhub.community.feature.wall.data.WallUploadedPhotoDto
import org.bonchhub.community.feature.wall.data.reactionSummaryOf
import org.bonchhub.community.feature.wall.data.toDomain
import org.bonchhub.community.feature.wall.data.wallFailure
import org.bonchhub.community.feature.wall.domain.PostMediaRef
import org.bonchhub.community.feature.wall.domain.PostPhoto
import org.bonchhub.community.feature.wall.domain.PostVideo
import org.bonchhub.community.feature.wall.domain.ReactionSummary
import org.bonchhub.community.feature.wall.domain.WallDenial
import org.bonchhub.community.feature.wall.domain.WallPost
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import java.time.Instant

interface FeedApi {
    @GET("feed")
    suspend fun page(
        @Query("scope") scope: String,
        @Query("cursor") cursor: String?,
        @Query("refresh") refresh: String,
        @Query("limit") limit: Int,
    ): FeedPageDto

    @GET("feed/walls")
    suspend fun walls(
        @Query("scope") scope: String,
        @Query("beforeId") beforeId: Long?,
        @Query("limit") limit: Int,
    ): FeedWallPageDto

    @GET("feed/posts")
    suspend fun posts(@Query("ids") ids: String): FeedPostsDto

    @GET("feed/posts/{postId}")
    suspend fun post(@Path("postId") postId: Long): FeedPostEnvelopeDto

    @POST("feed/posts")
    suspend fun createPost(@Body request: CreateFeedPostRequest): FeedPostDto

    @PUT("feed/posts/{postId}")
    suspend fun updatePost(@Path("postId") postId: Long, @Body request: UpdateFeedPostRequest): FeedPostDto

    @DELETE("feed/posts/{postId}")
    suspend fun deletePost(@Path("postId") postId: Long)

    @PUT("feed/posts/{postId}/reaction")
    suspend fun setReaction(@Path("postId") postId: Long, @Body request: WallReactionRequest): WallReactionUpdateDto

    @DELETE("feed/posts/{postId}/reaction")
    suspend fun clearReaction(@Path("postId") postId: Long): WallReactionUpdateDto

    @PUT("feed/posts/{postId}/vote")
    suspend fun vote(@Path("postId") postId: Long, @Body request: FeedVoteRequest): FeedVoteAnswerDto

    @DELETE("feed/posts/{postId}/vote")
    suspend fun retractVote(@Path("postId") postId: Long): FeedVoteAnswerDto

    @PUT("feed/posts/{postId}/hidden")
    suspend fun hide(@Path("postId") postId: Long)

    @DELETE("feed/posts/{postId}/hidden")
    suspend fun unhide(@Path("postId") postId: Long)

    @PUT("feed/authors/{userId}/muted")
    suspend fun mute(@Path("userId") userId: String)

    @DELETE("feed/authors/{userId}/muted")
    suspend fun unmute(@Path("userId") userId: String)

    @GET("feed/muted")
    suspend fun muted(): FeedMutedDto

    @GET("feed/posts/{postId}/replies")
    suspend fun replies(
        @Path("postId") postId: Long,
        @Query("sort") sort: String,
        @Query("offset") offset: Int,
        @Query("limit") limit: Int,
    ): FeedRepliesPageDto

    @POST("feed/posts/{postId}/replies")
    suspend fun createReply(@Path("postId") postId: Long, @Body request: CreateFeedReplyRequest): FeedReplyDto

    @DELETE("feed/replies/{replyId}")
    suspend fun deleteReply(@Path("replyId") replyId: Long): FeedReplyDeletionDto

    @PUT("feed/replies/{replyId}/reaction")
    suspend fun setReplyReaction(
        @Path("replyId") replyId: Long,
        @Body request: WallReactionRequest,
    ): WallReactionUpdateDto

    @DELETE("feed/replies/{replyId}/reaction")
    suspend fun clearReplyReaction(@Path("replyId") replyId: Long): WallReactionUpdateDto

    @POST("feed/views")
    suspend fun recordViews(@Body request: FeedViewBatchRequest)

    @Multipart
    @POST("feed/photos")
    suspend fun uploadPhoto(@Part file: MultipartBody.Part): WallUploadedPhotoDto
}

@Serializable
data class FeedAuthorDto(
    @SerialName("userId") val userId: String,
    @SerialName("name") val name: String? = null,
    @SerialName("username") val username: String? = null,
    @SerialName("avatarUrl") val avatarUrl: String? = null,
    @SerialName("group") val group: String? = null,
    @SerialName("isOfficial") val isOfficial: Boolean? = null,
    @SerialName("profileVisible") val profileVisible: Boolean? = null,
)

@Serializable
data class FeedCapabilitiesDto(
    @SerialName("isMine") val isMine: Boolean = false,
    @SerialName("isModerator") val isModerator: Boolean = false,
    @SerialName("canReply") val canReply: Boolean = false,
    @SerialName("replyDenial") val replyDenial: WallDenialDto? = null,
    @SerialName("canReact") val canReact: Boolean = false,
    @SerialName("canDelete") val canDelete: Boolean = false,
    @SerialName("followsAuthor") val followsAuthor: Boolean = false,
)

@Serializable
data class FeedPollOptionDto(
    @SerialName("id") val id: Long,
    @SerialName("title") val title: String = "",
    @SerialName("votes") val votes: Int = 0,
)

@Serializable
data class FeedPollDto(
    @SerialName("options") val options: List<FeedPollOptionDto> = emptyList(),
    @SerialName("totalVotes") val totalVotes: Int? = null,
    @SerialName("myVote") val myVote: Long? = null,
    @SerialName("closesAt") val closesAt: String? = null,
    @SerialName("isClosed") val isClosed: Boolean = false,
)

@Serializable
data class FeedLessonDto(
    @SerialName("subject") val subject: String = "",
    @SerialName("kind") val kind: String = "",
    @SerialName("when") val time: String = "",
    @SerialName("room") val room: String = "",
)

@Serializable
data class FeedReplyTargetDto(
    @SerialName("replyId") val replyId: Long,
    @SerialName("userId") val userId: String,
    @SerialName("name") val name: String? = null,
    @SerialName("username") val username: String? = null,
)

@Serializable
data class FeedReplyDto(
    @SerialName("id") val id: Long,
    @SerialName("postId") val postId: Long? = null,
    @SerialName("rootReplyId") val rootReplyId: Long? = null,
    @SerialName("author") val author: FeedAuthorDto,
    @SerialName("body") val body: String = "",
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("isDeleted") val isDeleted: Boolean = false,
    @SerialName("isMine") val isMine: Boolean = false,
    @SerialName("replyTo") val replyTo: FeedReplyTargetDto? = null,
    @SerialName("clientReplyId") val clientReplyId: String? = null,
    @SerialName("reactions") val reactions: List<WallReactionDto> = emptyList(),
    @SerialName("myReaction") val myReaction: String? = null,
    @SerialName("reactionsVersion") val reactionsVersion: Long = 0,
    @SerialName("children") val children: List<FeedReplyDto> = emptyList(),
    @SerialName("childCount") val childCount: Int = 0,
    @SerialName("reason") val reason: String? = null,
)

@Serializable
data class FeedPostDto(
    @SerialName("id") val id: Long,
    @SerialName("author") val author: FeedAuthorDto,
    @SerialName("body") val body: String = "",
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("editedAt") val editedAt: String? = null,
    @SerialName("editableUntil") val editableUntil: String? = null,
    @SerialName("clientPostId") val clientPostId: String? = null,
    @SerialName("audience") val audience: String? = null,
    @SerialName("replyPolicy") val replyPolicy: String? = null,
    @SerialName("photos") val photos: List<WallPhotoDto> = emptyList(),
    @SerialName("media") val media: List<FeedMediaItemDto>? = null,
    @SerialName("poll") val poll: FeedPollDto? = null,
    @SerialName("lesson") val lesson: FeedLessonDto? = null,
    @SerialName("reactions") val reactions: List<WallReactionDto> = emptyList(),
    @SerialName("myReaction") val myReaction: String? = null,
    @SerialName("reactionsVersion") val reactionsVersion: Long = 0,
    @SerialName("replyCount") val replyCount: Int = 0,
    @SerialName("views") val views: Int = 0,
    @SerialName("topReply") val topReply: FeedReplyDto? = null,
    @SerialName("isSeen") val isSeen: Boolean = false,
    @SerialName("capabilities") val capabilities: FeedCapabilitiesDto = FeedCapabilitiesDto(),
)

@Serializable
data class FeedMediaItemDto(
    @SerialName("type") val type: String? = null,
    @SerialName("id") val id: Long,
    @SerialName("url") val url: String = "",
    @SerialName("previewUrl") val previewUrl: String = "",
    @SerialName("width") val width: Int = 0,
    @SerialName("height") val height: Int = 0,
    @SerialName("placeholder") val placeholder: String? = null,
    @SerialName("posterUrl") val posterUrl: String? = null,
    @SerialName("thumbnailUrl") val thumbnailUrl: String? = null,
    @SerialName("durationMs") val durationMs: Long? = null,
    @SerialName("hasAudio") val hasAudio: Boolean? = null,
)

@Serializable
data class FeedPageDto(
    @SerialName("scope") val scope: String? = null,
    @SerialName("session") val session: String? = null,
    @SerialName("items") val items: List<FeedPostDto> = emptyList(),
    @SerialName("nextCursor") val nextCursor: String? = null,
    @SerialName("hasMore") val hasMore: Boolean = false,
    @SerialName("seenBoundaryPostId") val seenBoundaryPostId: Long? = null,
    @SerialName("newCount") val newCount: Int = 0,
    @SerialName("throttled") val throttled: Boolean = false,
    @SerialName("refreshAfterSeconds") val refreshAfterSeconds: Int = 0,
)

@Serializable
data class FeedPostsDto(@SerialName("items") val items: List<FeedPostDto> = emptyList())

@Serializable
data class FeedPostEnvelopeDto(@SerialName("post") val post: FeedPostDto)

@Serializable
data class FeedWallPageDto(
    @SerialName("items") val items: List<JsonObject> = emptyList(),
    @SerialName("nextBeforeId") val nextBeforeId: Long? = null,
    @SerialName("hasMore") val hasMore: Boolean = false,
)

@Serializable
data class FeedWallExtrasDto(
    @SerialName("owner") val owner: WallAuthorDto,
    @SerialName("capabilities") val capabilities: WallCapabilitiesDto = WallCapabilitiesDto(),
)

@Serializable
data class FeedRepliesPageDto(
    @SerialName("postId") val postId: Long? = null,
    @SerialName("threads") val threads: List<FeedReplyDto> = emptyList(),
    @SerialName("replyCount") val replyCount: Int = 0,
    @SerialName("nextOffset") val nextOffset: Int? = null,
    @SerialName("hasMore") val hasMore: Boolean = false,
    @SerialName("capabilities") val capabilities: FeedCapabilitiesDto = FeedCapabilitiesDto(),
)

@Serializable
data class FeedVoteAnswerDto(
    @SerialName("postId") val postId: Long? = null,
    @SerialName("poll") val poll: FeedPollDto,
)

@Serializable
data class FeedReplyDeletionDto(
    @SerialName("postId") val postId: Long? = null,
    @SerialName("replyId") val replyId: Long? = null,
    @SerialName("replyCount") val replyCount: Int = 0,
)

@Serializable
data class FeedMutedUserDto(
    @SerialName("userId") val userId: String,
    @SerialName("name") val name: String? = null,
    @SerialName("username") val username: String? = null,
    @SerialName("avatarUrl") val avatarUrl: String? = null,
    @SerialName("since") val since: String? = null,
)

@Serializable
data class FeedMutedDto(@SerialName("users") val users: List<FeedMutedUserDto> = emptyList())

@Serializable
data class FeedPollRequest(
    @SerialName("options") val options: List<String>,
    @SerialName("duration") val duration: String,
)

@Serializable
data class FeedLessonRequest(
    @SerialName("subject") val subject: String,
    @SerialName("kind") val kind: String,
    @SerialName("when") val time: String,
    @SerialName("room") val room: String,
)

@Serializable
data class FeedMediaRefRequest(
    @SerialName("type") val type: String,
    @SerialName("id") val id: Long,
)

@Serializable
data class CreateFeedPostRequest(
    @SerialName("body") val body: String,
    @SerialName("photoIds") val photoIds: List<Long>,
    @SerialName("media") val media: List<FeedMediaRefRequest>,
    @SerialName("poll") val poll: FeedPollRequest?,
    @SerialName("lesson") val lesson: FeedLessonRequest?,
    @SerialName("audience") val audience: String,
    @SerialName("replyPolicy") val replyPolicy: String,
    @SerialName("clientPostId") val clientPostId: String,
)

@Serializable
data class UpdateFeedPostRequest(
    @SerialName("body") val body: String,
    @SerialName("photoIds") val photoIds: List<Long>,
    @SerialName("media") val media: List<FeedMediaRefRequest>,
)

@Serializable
data class FeedVoteRequest(@SerialName("optionId") val optionId: Long)

@Serializable
data class CreateFeedReplyRequest(
    @SerialName("body") val body: String,
    @SerialName("replyToId") val replyToId: Long?,
    @SerialName("clientReplyId") val clientReplyId: String,
)

@Serializable
data class FeedViewItemRequest(
    @SerialName("postId") val postId: Long,
    @SerialName("dwellMs") val dwellMs: Long,
    @SerialName("position") val position: Int?,
    @SerialName("opened") val opened: Boolean,
)

@Serializable
data class FeedViewBatchRequest(
    @SerialName("batchId") val batchId: String,
    @SerialName("items") val items: List<FeedViewItemRequest>,
)

@Serializable
data class FeedFrameDto(
    @SerialName("type") val type: String,
    @SerialName("topic") val topic: String? = null,
    @SerialName("postId") val postId: Long? = null,
    @SerialName("post") val post: FeedPostDto? = null,
    @SerialName("reply") val reply: FeedReplyDto? = null,
    @SerialName("replyId") val replyId: Long? = null,
    @SerialName("replyCount") val replyCount: Int? = null,
    @SerialName("reactions") val reactions: List<WallReactionDto>? = null,
    @SerialName("reactionsVersion") val reactionsVersion: Long? = null,
    @SerialName("poll") val poll: FeedPollDto? = null,
)

private const val UNNAMED_AUTHOR = "Студент"

private fun timestamp(raw: String?, fallback: Instant): Instant = parseServerTimestamp(raw) ?: fallback

fun FeedAuthorDto.toDomain() = FeedAuthor(
    userId = userId,
    name = name?.takeIf { it.isNotBlank() } ?: UNNAMED_AUTHOR,
    username = username?.takeIf { it.isNotBlank() },
    avatarUrl = avatarUrl?.takeIf { it.isNotBlank() },
    group = group?.takeIf { it.isNotBlank() },
    isOfficial = isOfficial ?: false,
    profileVisible = profileVisible ?: true,
)

fun FeedCapabilitiesDto.toDomain() = FeedCapabilities(
    isMine = isMine,
    isModerator = isModerator,
    canReply = canReply,
    replyDenial = replyDenial?.let { WallDenial(it.code, it.message) },
    canReact = canReact,
    canDelete = canDelete,
    followsAuthor = followsAuthor,
)

fun FeedPollDto.toDomain(isViewerSpecific: Boolean) = FeedPoll(
    options = options.map { FeedPollOption(it.id, it.title, it.votes.coerceAtLeast(0)) },
    myVote = if (isViewerSpecific) myVote else null,
    closesAt = parseServerTimestamp(closesAt),
    isClosedOnServer = isClosed,
)

fun FeedLessonDto.toDomain() = FeedLesson(subject = subject, kind = kind, time = time, room = room)

fun FeedReplyDto.toDomain(postId: Long, isViewerSpecific: Boolean, receivedAt: Instant): FeedReply = FeedReply(
    id = id,
    postId = this.postId ?: postId,
    rootId = rootReplyId,
    author = author.toDomain().copy(group = null, isOfficial = false, profileVisible = true),
    body = if (isDeleted) "" else body,
    createdAt = timestamp(createdAt, receivedAt),
    isDeleted = isDeleted,
    replyTo = if (isDeleted) null else replyTo?.let {
        FeedReplyAddressee(
            replyId = it.replyId,
            userId = it.userId,
            name = it.name?.takeIf { name -> name.isNotBlank() } ?: UNNAMED_AUTHOR,
            username = it.username?.takeIf { username -> username.isNotBlank() },
        )
    },
    clientReplyId = clientReplyId?.takeIf { it.isNotBlank() },
    reactions = if (isDeleted) {
        ReactionSummary.None.copy(version = reactionsVersion)
    } else {
        reactionSummaryOf(reactions, myReaction, reactionsVersion, isMineKnown = isViewerSpecific)
    },
    children = children.map { it.toDomain(postId, isViewerSpecific, receivedAt) },
)

fun FeedReplyDto.toTopReply(postId: Long, receivedAt: Instant) = FeedTopReply(
    reply = toDomain(postId, isViewerSpecific = true, receivedAt = receivedAt),
    childCount = childCount.coerceAtLeast(0),
    reason = FeedReplyPreviewReason.of(reason),
)

fun FeedPostDto.toDomain(isViewerSpecific: Boolean, receivedAt: Instant, readAt: Long) = FeedPost(
    id = id,
    author = author.toDomain(),
    body = body,
    createdAt = timestamp(createdAt, receivedAt),
    editedAt = parseServerTimestamp(editedAt),
    editableUntil = parseServerTimestamp(editableUntil),
    clientPostId = clientPostId?.takeIf { it.isNotBlank() },
    audience = FeedAudience.of(audience),
    replyPolicy = FeedReplyPolicy.of(replyPolicy),
    photos = media?.mapNotNull { it.toDomain() } ?: photos.mapNotNull { it.toDomain() },
    poll = poll?.toDomain(isViewerSpecific),
    lesson = lesson?.toDomain(),
    reactions = reactionSummaryOf(reactions, myReaction, reactionsVersion, isMineKnown = isViewerSpecific),
    replyCount = replyCount.coerceAtLeast(0),
    views = views.coerceAtLeast(0),
    topReply = topReply?.toTopReply(id, receivedAt),
    isSeen = isSeen,
    capabilities = capabilities.toDomain(),
    readAt = readAt,
)

fun FeedPageDto.toDomain(scope: FeedScope, receivedAt: Instant, readAt: Long) = FeedPageResult(
    scope = scope,
    session = session?.takeIf { it.isNotBlank() },
    items = items.map { it.toDomain(isViewerSpecific = true, receivedAt = receivedAt, readAt = readAt) },
    nextCursor = nextCursor?.takeIf { it.isNotBlank() },
    hasMore = hasMore,
    seenBoundaryPostId = seenBoundaryPostId,
    newCount = newCount.coerceAtLeast(0),
    throttled = throttled,
    refreshAfterSeconds = refreshAfterSeconds.coerceAtLeast(0),
)

fun decodeFeedWallItem(json: Json, item: JsonObject, receivedAt: Instant): Pair<WallPost, FeedWallExtras>? = try {
    val post = json.decodeFromJsonElement(WallPostDto.serializer(), item)
        .toDomain(isViewerSpecific = true, receivedAt = receivedAt)
    val extras = json.decodeFromJsonElement(FeedWallExtrasDto.serializer(), item)
    post to FeedWallExtras(extras.owner.toDomain(), extras.capabilities.toDomain())
} catch (_: SerializationException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

fun FeedWallPageDto.toDomain(json: Json, receivedAt: Instant) = FeedWallPage(
    items = items.mapNotNull { decodeFeedWallItem(json, it, receivedAt) },
    nextBeforeId = if (hasMore) nextBeforeId else null,
    hasMore = hasMore,
)

fun FeedRepliesPageDto.toDomain(postId: Long, sort: FeedReplySort, receivedAt: Instant, readAt: Long) = FeedRepliesPage(
    postId = postId,
    sort = sort,
    threads = threads.map { it.toDomain(postId, isViewerSpecific = true, receivedAt = receivedAt) },
    replyCount = replyCount.coerceAtLeast(0),
    nextOffset = if (hasMore) nextOffset else null,
    capabilities = capabilities.toDomain(),
    readAt = readAt,
)

fun FeedMutedUserDto.toDomain() = FeedMutedAuthor(
    userId = userId,
    name = name?.takeIf { it.isNotBlank() } ?: UNNAMED_AUTHOR,
    username = username?.takeIf { it.isNotBlank() },
    avatarUrl = avatarUrl?.takeIf { it.isNotBlank() },
    since = parseServerTimestamp(since),
)

fun decodeFeedFrame(json: Json, payload: JsonObject): FeedFrameDto? = try {
    json.decodeFromJsonElement(FeedFrameDto.serializer(), payload)
} catch (_: SerializationException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

fun FeedFrameDto.toEvent(postId: Long, receivedAt: Instant, readAt: Long): FeedPostEvent? {
    if (this.postId != postId && post?.id != postId) return null
    return when (type) {
        "feed_post_updated" -> post?.let {
            FeedPostEvent.Updated(postId, it.toDomain(isViewerSpecific = false, receivedAt = receivedAt, readAt = readAt))
        }
        "feed_post_deleted" -> FeedPostEvent.Deleted(postId)
        "feed_post_reactions" -> reactionsVersion?.let {
            FeedPostEvent.Reactions(postId, reactionSummaryOf(reactions, null, it, isMineKnown = false))
        }
        "feed_reply_created" -> reply?.let {
            FeedPostEvent.ReplyCreated(postId, it.toDomain(postId, isViewerSpecific = false, receivedAt = receivedAt), replyCount)
        }
        "feed_reply_deleted" -> replyId?.let { FeedPostEvent.ReplyDeleted(postId, it, replyCount) }
        "feed_reply_reactions" -> if (replyId != null && reactionsVersion != null) {
            FeedPostEvent.ReplyReactions(postId, replyId, reactionSummaryOf(reactions, null, reactionsVersion, isMineKnown = false))
        } else {
            null
        }
        "feed_poll" -> poll?.let { FeedPostEvent.Poll(postId, it.toDomain(isViewerSpecific = false)) }
        else -> null
    }
}

fun feedPostTopic(postId: Long): String = "feed-post:$postId"

fun FeedMediaItemDto.toDomain(): PostPhoto? = when (type) {
    "video" -> videoPostPhoto(id, width, height, placeholder, posterUrl, thumbnailUrl, url, durationMs, hasAudio)
    "photo", null -> WallPhotoDto(id, url, previewUrl, width, height, placeholder).toDomain()
    else -> null
}

fun VideoMediaDto.toPostPhoto(): PostPhoto? =
    videoPostPhoto(id, width, height, placeholder, posterUrl, thumbnailUrl, url, durationMs, hasAudio)

private fun videoPostPhoto(
    id: Long,
    width: Int,
    height: Int,
    placeholder: String?,
    posterUrl: String?,
    thumbnailUrl: String?,
    streamUrl: String?,
    durationMs: Long?,
    hasAudio: Boolean?,
): PostPhoto? {
    val poster = posterUrl?.takeIf { it.isNotBlank() } ?: return null
    if (width <= 0 || height <= 0) return null
    return PostPhoto(
        id = id,
        url = poster,
        previewUrl = thumbnailUrl?.takeIf { it.isNotBlank() } ?: poster,
        width = width,
        height = height,
        placeholder = placeholder?.takeIf { it.isNotBlank() },
        video = PostVideo(
            streamUrl = streamUrl?.takeIf { it.isNotBlank() },
            durationMs = (durationMs ?: 0).coerceAtLeast(0),
            hasAudio = hasAudio ?: true,
        ),
    )
}

fun PostMediaRef.toRequest() = FeedMediaRefRequest(kind.wireName, id)

internal fun feedFailure(error: Exception, isPageRequest: Boolean = false): Exception {
    if (error is FeedException) return error
    if (error is ApiException) {
        val code = error.code
        when {
            code == "feed_session_expired" -> return FeedException.SessionExpired()
            isPageRequest && error.statusCode == 409 && code == null -> return FeedException.SessionExpired()
            error.statusCode == 422 && code == null -> return FeedException.Rejected(error)
            error.statusCode == 429 && !error.isShownAsRateLimitAlert ->
                return FeedException.Throttled(error.rateLimit?.message)
        }
    }
    return wallFailure(error)
}
