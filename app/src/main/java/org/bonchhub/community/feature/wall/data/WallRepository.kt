package org.bonchhub.community.feature.wall.data

import android.graphics.BitmapFactory
import android.net.Uri
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.media.ImageDownscaler
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.messenger.data.realtime.RealtimeTopics
import org.bonchhub.community.feature.wall.domain.CommentDeletion
import org.bonchhub.community.feature.wall.domain.CommentReactionUpdate
import org.bonchhub.community.feature.wall.domain.CommentThreadPage
import org.bonchhub.community.feature.wall.domain.PhotoPreparationException
import org.bonchhub.community.feature.wall.domain.PostPhoto
import org.bonchhub.community.feature.wall.domain.ReactionSummary
import org.bonchhub.community.feature.wall.domain.ThreadComment
import org.bonchhub.community.feature.wall.domain.WallCapabilities
import org.bonchhub.community.feature.wall.domain.WallEvent
import org.bonchhub.community.feature.wall.domain.WallException
import org.bonchhub.community.feature.wall.domain.WallPage
import org.bonchhub.community.feature.wall.domain.WallPost
import org.bonchhub.community.feature.wall.domain.WallPostThreadEvent
import org.bonchhub.community.feature.wall.domain.WallSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

class PreparedPhoto(val jpeg: ByteArray, val width: Int, val height: Int)

data class UploadedCommentPhoto(val photoId: Long, val photo: PostPhoto)

@Singleton
class WallRepository @Inject constructor(
    private val remote: WallRemoteDataSource,
    private val topics: RealtimeTopics,
    private val accounts: AccountRepository,
    private val downscaler: ImageDownscaler,
    private val clock: AppClock,
    private val json: Json,
) : PostPhotoUploader {
    val isLive: Boolean get() = remote.isLive

    val viewerId: Flow<String?> = accounts.account.map { it?.userId }.distinctUntilChanged()

    suspend fun currentViewer(): Viewer? = accounts.account.first()?.let {
        Viewer(userId = it.userId, name = it.displayName, avatarUrl = it.avatarUrl)
    }

    data class Viewer(val userId: String, val name: String, val avatarUrl: String?)

    suspend fun page(ownerUserId: String, beforeId: Long?, limit: Int): WallPage = call {
        remote.wall(ownerUserId, beforeId, limit).toDomain(clock.instant())
    }

    suspend fun post(postId: Long): Pair<WallPost, WallCapabilities> = call {
        val response = remote.post(postId)
        response.post.toDomain(isViewerSpecific = true, receivedAt = clock.instant()) to response.capabilities.toDomain()
    }

    suspend fun createPost(ownerUserId: String, body: String, photoIds: List<Long>): WallPost = call {
        remote.createPost(
            ownerUserId,
            CreateWallPostRequest(body = body, photoIds = photoIds, clientPostId = UUID.randomUUID().toString()),
        ).toDomain(isViewerSpecific = true, receivedAt = clock.instant())
    }

    suspend fun updatePost(postId: Long, body: String, photoIds: List<Long>): WallPost = call {
        remote.updatePost(postId, WallPostContentRequest(body = body, photoIds = photoIds))
            .toDomain(isViewerSpecific = true, receivedAt = clock.instant())
    }

    suspend fun deletePost(postId: Long): Int = call { remote.deletePost(postId).postsCount }

    suspend fun setPinned(postId: Long, pinned: Boolean): Long? = call { remote.setPinned(postId, pinned).pinnedPostId }

    suspend fun setPostReaction(postId: Long, emoji: String?): ReactionSummary = call {
        remote.setPostReaction(postId, emoji).toSummary()
    }

    suspend fun comments(postId: Long, beforeId: Long?, limit: Int): Pair<CommentThreadPage, WallCapabilities> = call {
        val viewer = viewerId.first()
        val response = remote.comments(postId, beforeId, limit)
        response.toPage(viewer, clock.instant()) to response.capabilities.toDomain()
    }

    suspend fun createComment(postId: Long, body: String, photoId: Long?, clientCommentId: String): ThreadComment = call {
        val viewer = viewerId.first()
        remote.createComment(postId, CreateWallCommentRequest(body = body, photoId = photoId, clientCommentId = clientCommentId))
            .toDomain(viewer, isViewerSpecific = true, receivedAt = clock.instant())
    }

    suspend fun deleteComment(commentId: Long): CommentDeletion = call { remote.deleteComment(commentId).toDomain() }

    suspend fun setCommentReaction(commentId: Long, postId: Long, emoji: String?): CommentReactionUpdate = call {
        remote.setCommentReaction(commentId, emoji).toCommentUpdate(commentId = commentId, postId = postId)
    }

    override suspend fun preparePhoto(uri: Uri): PreparedPhoto {
        val jpeg = try {
            downscaler.jpegBytes(uri, maxDimension = MAX_PHOTO_DIMENSION, maxBytes = MAX_PHOTO_BYTES)
        } catch (error: IOException) {
            throw PhotoPreparationException(error)
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
        return PreparedPhoto(jpeg, bounds.outWidth.coerceAtLeast(1), bounds.outHeight.coerceAtLeast(1))
    }

    override suspend fun uploadPostPhoto(photo: PreparedPhoto): PostPhoto = call {
        remote.uploadPostPhoto(photo.jpeg).photo.toDomain() ?: throw WallException.Unavailable()
    }

    suspend fun uploadCommentPhoto(photo: PreparedPhoto): UploadedCommentPhoto = call {
        val uploaded = remote.uploadCommentPhoto(photo.jpeg)
        UploadedCommentPhoto(uploaded.photoId, uploaded.photo.toDomain() ?: throw WallException.Unavailable())
    }

    suspend fun settings(): WallSettings = call { remote.settings().toDomain() }

    suspend fun updateSettings(settings: WallSettings): WallSettings = call {
        remote.updateSettings(settings.toDto()).toDomain()
    }

    fun follow(owner: String, topics: Set<String>) {
        if (remote.isLive) this.topics.setTopics(owner, topics)
    }

    fun unfollow(owner: String) {
        if (remote.isLive) topics.setTopics(owner, emptySet())
    }

    val resubscribed: Flow<Unit> get() = topics.resubscribed

    fun wallEvents(ownerUserId: String): Flow<WallEvent> {
        val topic = wallTopic(ownerUserId)
        return topics.frames
            .filter { it.topic == topic }
            .mapNotNull { frame -> decodeWallFrame(json, frame.payload)?.toWallEvent(ownerUserId, clock.instant()) }
    }

    fun threadEvents(postId: Long): Flow<WallPostThreadEvent> {
        val topic = wallPostTopic(postId)
        return topics.frames
            .filter { it.topic == topic }
            .mapNotNull { frame ->
                decodeWallFrame(json, frame.payload)?.toThreadEvent(postId, viewerId.first(), clock.instant())
            }
    }

    private suspend fun <T> call(block: suspend () -> T): T = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        throw wallFailure(error)
    }

    companion object {
        const val MAX_PHOTO_DIMENSION = 2048
        const val MAX_PHOTO_BYTES = 4 * 1024 * 1024
    }
}

internal fun wallFailure(error: Exception): Exception = when {
    error is WallException -> error
    error.isShownAsRateLimitAlert -> error
    error is ApiException -> {
        val code = error.code
        val message = error.serverMessage
        when {
            code == "photo_unavailable" || code == "video_unavailable" -> WallException.PhotoUnavailable()
            code == "post_not_found" || code == "wall_not_found" || code == "comment_not_found" ->
                WallException.NotFound()
            code == "sign_in" -> WallException.SignInRequired()
            code != null && !message.isNullOrBlank() -> WallException.Refused(code, message)
            error.statusCode == 401 -> WallException.SignInRequired()
            error.statusCode == 404 -> WallException.NotFound()
            else -> WallException.Unavailable(error)
        }
    }
    error is IOException || error is SerializationException || error is IllegalArgumentException ->
        WallException.Unavailable(error)
    else -> WallException.Unavailable(error)
}
