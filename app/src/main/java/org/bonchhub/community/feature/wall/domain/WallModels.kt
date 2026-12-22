package org.bonchhub.community.feature.wall.domain

import androidx.compose.runtime.Immutable
import java.time.Instant

const val WALL_POST_MAX_LENGTH = 2000
const val WALL_COMMENT_MAX_LENGTH = 1000
const val WALL_MAX_POST_PHOTOS = 4

@Immutable
data class WallAuthor(
    val userId: String,
    val name: String,
    val avatarUrl: String?,
    val username: String?,
)

@Immutable
data class PostPhoto(
    val id: Long,
    val url: String,
    val previewUrl: String,
    val width: Int,
    val height: Int,
    val placeholder: String?,
    val video: PostVideo? = null,
) {
    val aspectRatio: Float get() = width.coerceAtLeast(1).toFloat() / height.coerceAtLeast(1)

    val mediaRef: PostMediaRef get() = PostMediaRef(if (video == null) PostMediaKind.PHOTO else PostMediaKind.VIDEO, id)
}

@Immutable
data class PostVideo(
    val streamUrl: String?,
    val durationMs: Long,
    val hasAudio: Boolean,
    val localUri: String? = null,
) {
    val playableUri: String? get() = localUri ?: streamUrl
}

enum class PostMediaKind(val wireName: String) { PHOTO("photo"), VIDEO("video") }

@Immutable
data class PostMediaRef(val kind: PostMediaKind, val id: Long)

@Immutable
data class WallPost(
    val id: Long,
    val ownerUserId: String,
    val author: WallAuthor,
    val body: String,
    val createdAt: Instant,
    val editedAt: Instant?,
    val editableUntil: Instant?,
    val clientPostId: String?,
    val photos: List<PostPhoto>,
    val reactions: ReactionSummary,
    val commentsCount: Int,
    val isPinned: Boolean,
) {
    fun isAuthoredBy(userId: String?): Boolean = !userId.isNullOrEmpty() && author.userId == userId

    fun isEditableBy(userId: String?, now: Instant): Boolean =
        isAuthoredBy(userId) && editableUntil != null && now.isBefore(editableUntil)
}

@Immutable
data class WallDenial(val code: String, val message: String)

@Immutable
data class WallCapabilities(
    val isOwner: Boolean,
    val isModerator: Boolean,
    val canPost: Boolean,
    val postDenial: WallDenial?,
    val canComment: Boolean,
    val commentDenial: WallDenial?,
    val canReact: Boolean,
) {
    fun canDelete(post: WallPost, viewerId: String?): Boolean =
        isOwner || isModerator || post.isAuthoredBy(viewerId)

    companion object {
        val Unknown = WallCapabilities(
            isOwner = false,
            isModerator = false,
            canPost = false,
            postDenial = null,
            canComment = false,
            commentDenial = null,
            canReact = false,
        )
    }
}

enum class WallAudience(val wireName: String) {
    EVERYONE("everyone"),
    CONTACTS("contacts"),
    OWNER("owner"),
    NOBODY("nobody"),
    ;

    companion object {
        fun of(wireName: String?): WallAudience = entries.firstOrNull { it.wireName == wireName } ?: EVERYONE

        val ForPosts: List<WallAudience> = listOf(EVERYONE, CONTACTS, OWNER)
        val ForComments: List<WallAudience> = listOf(EVERYONE, CONTACTS, NOBODY)
    }
}

@Immutable
data class WallSettings(
    val whoCanPost: WallAudience,
    val whoCanComment: WallAudience,
) {
    companion object {
        val Default = WallSettings(WallAudience.EVERYONE, WallAudience.EVERYONE)
    }
}

data class WallPage(
    val ownerUserId: String,
    val capabilities: WallCapabilities,
    val settings: WallSettings?,
    val pinned: WallPost?,
    val posts: List<WallPost>,
    val postsCount: Int?,
    val nextBeforeId: Long?,
    val hasMore: Boolean,
)

sealed interface WallEvent {
    data class Created(val post: WallPost, val postsCount: Int) : WallEvent
    data class Updated(val post: WallPost) : WallEvent
    data class Deleted(val postId: Long, val postsCount: Int) : WallEvent
    data class Pinned(val postId: Long?) : WallEvent
    data class Reactions(val postId: Long, val reactions: ReactionSummary) : WallEvent
    data class CommentsCount(val postId: Long, val count: Int) : WallEvent

    data object CapabilitiesChanged : WallEvent
}

sealed interface WallPostThreadEvent {
    data class Comment(val event: CommentThreadEvent) : WallPostThreadEvent
    data class PostUpdated(val post: WallPost) : WallPostThreadEvent
    data class PostReactions(val reactions: ReactionSummary) : WallPostThreadEvent
    data object PostDeleted : WallPostThreadEvent
}

sealed class WallException(cause: Throwable? = null) : Exception(cause) {
    class Refused(val code: String, val serverMessage: String) : WallException()

    class NotFound : WallException()

    class SignInRequired : WallException()

    class PhotoUnavailable : WallException()

    class Unavailable(cause: Throwable? = null) : WallException(cause)
}

class PhotoPreparationException(cause: Throwable) : Exception(cause)
