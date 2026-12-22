package org.bonchhub.community.feature.wall.data

import org.bonchhub.community.core.time.parseServerTimestamp
import org.bonchhub.community.feature.wall.domain.CommentDeletion
import org.bonchhub.community.feature.wall.domain.CommentPhoto
import org.bonchhub.community.feature.wall.domain.CommentReactionUpdate
import org.bonchhub.community.feature.wall.domain.CommentThreadEvent
import org.bonchhub.community.feature.wall.domain.CommentThreadPage
import org.bonchhub.community.feature.wall.domain.PostPhoto
import org.bonchhub.community.feature.wall.domain.ReactionCatalog
import org.bonchhub.community.feature.wall.domain.ReactionCount
import org.bonchhub.community.feature.wall.domain.ReactionSummary
import org.bonchhub.community.feature.wall.domain.ThreadComment
import org.bonchhub.community.feature.wall.domain.WallAudience
import org.bonchhub.community.feature.wall.domain.WallAuthor
import org.bonchhub.community.feature.wall.domain.WallCapabilities
import org.bonchhub.community.feature.wall.domain.WallDenial
import org.bonchhub.community.feature.wall.domain.WallEvent
import org.bonchhub.community.feature.wall.domain.WallPage
import org.bonchhub.community.feature.wall.domain.WallPost
import org.bonchhub.community.feature.wall.domain.WallPostThreadEvent
import org.bonchhub.community.feature.wall.domain.WallSettings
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

interface WallApi {
    @GET("wall/users/{userId}")
    suspend fun wall(
        @Path("userId") userId: String,
        @Query("beforeId") beforeId: Long?,
        @Query("limit") limit: Int,
    ): WallPageDto

    @POST("wall/users/{userId}/posts")
    suspend fun createPost(@Path("userId") userId: String, @Body request: CreateWallPostRequest): WallPostDto

    @GET("wall/posts/{postId}")
    suspend fun post(@Path("postId") postId: Long): WallPostResponseDto

    @PUT("wall/posts/{postId}")
    suspend fun updatePost(@Path("postId") postId: Long, @Body request: WallPostContentRequest): WallPostDto

    @DELETE("wall/posts/{postId}")
    suspend fun deletePost(@Path("postId") postId: Long): WallPostDeletionDto

    @PUT("wall/posts/{postId}/pin")
    suspend fun pin(@Path("postId") postId: Long): WallPinDto

    @DELETE("wall/posts/{postId}/pin")
    suspend fun unpin(@Path("postId") postId: Long): WallPinDto

    @PUT("wall/posts/{postId}/reaction")
    suspend fun setPostReaction(@Path("postId") postId: Long, @Body request: WallReactionRequest): WallReactionUpdateDto

    @DELETE("wall/posts/{postId}/reaction")
    suspend fun clearPostReaction(@Path("postId") postId: Long): WallReactionUpdateDto

    @GET("wall/posts/{postId}/comments")
    suspend fun comments(
        @Path("postId") postId: Long,
        @Query("beforeId") beforeId: Long?,
        @Query("limit") limit: Int,
    ): WallCommentsPageDto

    @POST("wall/posts/{postId}/comments")
    suspend fun createComment(@Path("postId") postId: Long, @Body request: CreateWallCommentRequest): WallCommentDto

    @DELETE("wall/comments/{commentId}")
    suspend fun deleteComment(@Path("commentId") commentId: Long): WallCommentDeletionDto

    @PUT("wall/comments/{commentId}/reaction")
    suspend fun setCommentReaction(
        @Path("commentId") commentId: Long,
        @Body request: WallReactionRequest,
    ): WallReactionUpdateDto

    @DELETE("wall/comments/{commentId}/reaction")
    suspend fun clearCommentReaction(@Path("commentId") commentId: Long): WallReactionUpdateDto

    @Multipart
    @POST("wall/photos")
    suspend fun uploadPostPhoto(@Part file: MultipartBody.Part): WallUploadedPhotoDto

    @Multipart
    @POST("wall/comment_photos")
    suspend fun uploadCommentPhoto(@Part file: MultipartBody.Part): WallUploadedPhotoDto

    @GET("wall/settings")
    suspend fun settings(): WallSettingsDto

    @PUT("wall/settings")
    suspend fun updateSettings(@Body request: WallSettingsDto): WallSettingsDto
}

@Serializable
data class WallAuthorDto(
    val userId: String,
    val name: String? = null,
    val avatarUrl: String? = null,
    val username: String? = null,
)

@Serializable
data class WallReactionDto(val emoji: String, val count: Int)

@Serializable
data class WallPhotoDto(
    val id: Long,
    val url: String = "",
    val previewUrl: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val placeholder: String? = null,
)

@Serializable
data class WallPostDto(
    val id: Long,
    val ownerUserId: String,
    val author: WallAuthorDto,
    val body: String = "",
    val createdAt: String? = null,
    val editedAt: String? = null,
    val editableUntil: String? = null,
    val clientPostId: String? = null,
    val photos: List<WallPhotoDto> = emptyList(),
    val reactions: List<WallReactionDto> = emptyList(),
    val myReaction: String? = null,
    val reactionsVersion: Long = 0,
    val commentsCount: Int = 0,
    val isPinned: Boolean = false,
)

@Serializable
data class WallDenialDto(val code: String, val message: String)

@Serializable
data class WallCapabilitiesDto(
    val isOwner: Boolean = false,
    val isModerator: Boolean = false,
    val canPost: Boolean = false,
    val postDenial: WallDenialDto? = null,
    val canComment: Boolean = false,
    val commentDenial: WallDenialDto? = null,
    val canReact: Boolean = false,
)

@Serializable
data class WallSettingsDto(
    val whoCanPost: String,
    val whoCanComment: String,
)

@Serializable
data class WallPageDto(
    val ownerUserId: String,
    val capabilities: WallCapabilitiesDto,
    val settings: WallSettingsDto? = null,
    val pinned: WallPostDto? = null,
    val posts: List<WallPostDto> = emptyList(),
    val postsCount: Int? = null,
    val nextBeforeId: Long? = null,
    val hasMore: Boolean = false,
)

@Serializable
data class WallPostResponseDto(val post: WallPostDto, val capabilities: WallCapabilitiesDto)

@Serializable
data class WallPostDeletionDto(val postId: Long, val postsCount: Int)

@Serializable
data class WallPinDto(val pinnedPostId: Long? = null)

@Serializable
data class WallReactionUpdateDto(
    val reactions: List<WallReactionDto> = emptyList(),
    val myReaction: String? = null,
    val reactionsVersion: Long,
    val postId: Long? = null,
    val commentId: Long? = null,
)

@Serializable
data class WallCommentDto(
    val id: Long,
    val postId: Long,
    val body: String = "",
    val createdAt: String? = null,
    val isDeleted: Boolean = false,
    val clientCommentId: String? = null,
    val author: WallAuthorDto,
    val isMine: Boolean = false,
    val photo: WallPhotoDto? = null,
    val reactions: List<WallReactionDto> = emptyList(),
    val myReaction: String? = null,
    val reactionsVersion: Long = 0,
)

@Serializable
data class WallCommentsPageDto(
    val comments: List<WallCommentDto> = emptyList(),
    val nextBeforeId: Long? = null,
    val hasMore: Boolean = false,
    val capabilities: WallCapabilitiesDto,
)

@Serializable
data class WallCommentDeletionDto(val postId: Long, val commentId: Long, val commentsCount: Int)

@Serializable
data class WallUploadedPhotoDto(val photoId: Long, val photo: WallPhotoDto)

@Serializable
data class CreateWallPostRequest(val body: String, val photoIds: List<Long>, val clientPostId: String)

@Serializable
data class WallPostContentRequest(val body: String, val photoIds: List<Long>)

@Serializable
data class CreateWallCommentRequest(val body: String, val photoId: Long?, val clientCommentId: String)

@Serializable
data class WallReactionRequest(val emoji: String)

@Serializable
data class WallFrameDto(
    val type: String,
    val ownerUserId: String? = null,
    val post: WallPostDto? = null,
    val postId: Long? = null,
    val postsCount: Int? = null,
    val pinnedPostId: Long? = null,
    val reactions: List<WallReactionDto>? = null,
    val reactionsVersion: Long? = null,
    val commentsCount: Int? = null,
    val comment: WallCommentDto? = null,
    val commentId: Long? = null,
)

private const val UNNAMED_AUTHOR = "Студент"

fun WallAuthorDto.toDomain() = WallAuthor(
    userId = userId,
    name = name?.takeIf { it.isNotBlank() } ?: UNNAMED_AUTHOR,
    avatarUrl = avatarUrl?.takeIf { it.isNotBlank() },
    username = username?.takeIf { it.isNotBlank() },
)

fun WallPhotoDto.toDomain(): PostPhoto? =
    if (url.isBlank() || previewUrl.isBlank() || width <= 0 || height <= 0) {
        null
    } else {
        PostPhoto(id, url, previewUrl, width, height, placeholder?.takeIf { it.isNotBlank() })
    }

fun reactionSummaryOf(
    counts: List<WallReactionDto>?,
    mine: String?,
    version: Long?,
    isMineKnown: Boolean,
) = ReactionSummary(
    counts = counts.orEmpty()
        .filter { it.count > 0 }
        .map { ReactionCount(ReactionCatalog.canonical(it.emoji), it.count) },
    mine = mine?.let(ReactionCatalog::canonical),
    version = version ?: 0,
    isMineKnown = isMineKnown,
)

private fun timestamp(raw: String?, fallback: Instant): Instant = parseServerTimestamp(raw) ?: fallback

fun WallPostDto.toDomain(isViewerSpecific: Boolean, receivedAt: Instant) = WallPost(
    id = id,
    ownerUserId = ownerUserId,
    author = author.toDomain(),
    body = body,
    createdAt = timestamp(createdAt, receivedAt),
    editedAt = parseServerTimestamp(editedAt),
    editableUntil = parseServerTimestamp(editableUntil),
    clientPostId = clientPostId,
    photos = photos.mapNotNull { it.toDomain() },
    reactions = reactionSummaryOf(reactions, myReaction, reactionsVersion, isMineKnown = isViewerSpecific),
    commentsCount = commentsCount.coerceAtLeast(0),
    isPinned = isPinned,
)

fun WallCapabilitiesDto.toDomain() = WallCapabilities(
    isOwner = isOwner,
    isModerator = isModerator,
    canPost = canPost,
    postDenial = postDenial?.let { WallDenial(it.code, it.message) },
    canComment = canComment,
    commentDenial = commentDenial?.let { WallDenial(it.code, it.message) },
    canReact = canReact,
)

fun WallSettingsDto.toDomain() = WallSettings(
    whoCanPost = WallAudience.of(whoCanPost),
    whoCanComment = WallAudience.of(whoCanComment),
)

fun WallSettings.toDto() = WallSettingsDto(whoCanPost = whoCanPost.wireName, whoCanComment = whoCanComment.wireName)

fun WallPageDto.toDomain(receivedAt: Instant) = WallPage(
    ownerUserId = ownerUserId,
    capabilities = capabilities.toDomain(),
    settings = settings?.toDomain(),
    pinned = pinned?.toDomain(isViewerSpecific = true, receivedAt = receivedAt),
    posts = posts.map { it.toDomain(isViewerSpecific = true, receivedAt = receivedAt) },
    postsCount = postsCount,
    nextBeforeId = nextBeforeId,
    hasMore = hasMore,
)

fun WallReactionUpdateDto.toSummary() =
    reactionSummaryOf(reactions, myReaction, reactionsVersion, isMineKnown = true)

fun WallCommentDto.toDomain(viewerId: String?, isViewerSpecific: Boolean, receivedAt: Instant) = ThreadComment(
    serverId = id,
    postId = postId,
    clientCommentId = clientCommentId?.takeIf { it.isNotBlank() },
    authorUserId = author.userId,
    authorName = author.toDomain().name,
    authorAvatarUrl = author.avatarUrl?.takeIf { it.isNotBlank() },
    body = if (isDeleted) "" else body,
    createdAt = timestamp(createdAt, receivedAt),
    isDeleted = isDeleted,
    isMine = isMine || (!viewerId.isNullOrEmpty() && author.userId == viewerId),
    isPending = false,
    photo = if (isDeleted) null else photo?.toDomain()?.let(CommentPhoto::Remote),
    reactions = if (isDeleted) {
        ReactionSummary.None.copy(version = reactionsVersion)
    } else {
        reactionSummaryOf(reactions, myReaction, reactionsVersion, isMineKnown = isViewerSpecific)
    },
)

fun WallCommentsPageDto.toPage(viewerId: String?, receivedAt: Instant) = CommentThreadPage(
    comments = comments.map { it.toDomain(viewerId, isViewerSpecific = true, receivedAt = receivedAt) },
    nextBeforeId = nextBeforeId,
    hasMore = hasMore,
)

fun WallCommentDeletionDto.toDomain() = CommentDeletion(postId, commentId, commentsCount)

fun WallReactionUpdateDto.toCommentUpdate(commentId: Long, postId: Long) = CommentReactionUpdate(
    postId = this.postId ?: postId,
    commentId = this.commentId ?: commentId,
    reactions = toSummary(),
)

fun decodeWallFrame(json: Json, payload: JsonObject): WallFrameDto? = try {
    json.decodeFromJsonElement(WallFrameDto.serializer(), payload)
} catch (_: SerializationException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

fun WallFrameDto.toWallEvent(ownerUserId: String, receivedAt: Instant): WallEvent? {
    if (this.ownerUserId != ownerUserId) return null
    return when (type) {
        "wall_post_created" -> post?.let {
            WallEvent.Created(it.toDomain(isViewerSpecific = false, receivedAt = receivedAt), postsCount ?: 0)
        }
        "wall_post_updated" -> post?.let { WallEvent.Updated(it.toDomain(isViewerSpecific = false, receivedAt = receivedAt)) }
        "wall_post_deleted" -> postId?.let { WallEvent.Deleted(it, postsCount ?: 0) }
        "wall_post_pinned" -> WallEvent.Pinned(pinnedPostId)
        "wall_post_reactions" -> if (postId != null && reactionsVersion != null) {
            WallEvent.Reactions(postId, reactionSummaryOf(reactions, null, reactionsVersion, isMineKnown = false))
        } else {
            null
        }
        "wall_post_comments" -> if (postId != null && commentsCount != null) {
            WallEvent.CommentsCount(postId, commentsCount)
        } else {
            null
        }
        "wall_capabilities_changed" -> WallEvent.CapabilitiesChanged
        else -> null
    }
}

fun WallFrameDto.toThreadEvent(postId: Long, viewerId: String?, receivedAt: Instant): WallPostThreadEvent? {
    if (this.postId != postId && post?.id != postId) return null
    return when (type) {
        "wall_comment_created" -> comment?.let {
            WallPostThreadEvent.Comment(
                CommentThreadEvent.Created(
                    comment = it.toDomain(viewerId, isViewerSpecific = false, receivedAt = receivedAt),
                    commentsCount = commentsCount ?: 0,
                ),
            )
        }
        "wall_comment_deleted" -> commentId?.let {
            WallPostThreadEvent.Comment(CommentThreadEvent.Deleted(it, commentsCount ?: 0))
        }
        "wall_comment_reactions" -> if (commentId != null && reactionsVersion != null) {
            WallPostThreadEvent.Comment(
                CommentThreadEvent.Reactions(
                    commentId,
                    reactionSummaryOf(reactions, null, reactionsVersion, isMineKnown = false),
                ),
            )
        } else {
            null
        }
        "wall_post_updated" -> post?.let {
            WallPostThreadEvent.PostUpdated(it.toDomain(isViewerSpecific = false, receivedAt = receivedAt))
        }
        "wall_post_reactions" -> reactionsVersion?.let {
            WallPostThreadEvent.PostReactions(reactionSummaryOf(reactions, null, it, isMineKnown = false))
        }
        "wall_post_deleted" -> WallPostThreadEvent.PostDeleted
        else -> null
    }
}

fun wallTopic(ownerUserId: String): String = "wall:$ownerUserId"

fun wallPostTopic(postId: Long): String = "wall-post:$postId"
