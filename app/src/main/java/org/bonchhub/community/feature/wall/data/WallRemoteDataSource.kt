package org.bonchhub.community.feature.wall.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

interface WallRemoteDataSource {
    val isLive: Boolean

    suspend fun wall(ownerUserId: String, beforeId: Long?, limit: Int): WallPageDto
    suspend fun post(postId: Long): WallPostResponseDto
    suspend fun createPost(ownerUserId: String, request: CreateWallPostRequest): WallPostDto
    suspend fun updatePost(postId: Long, request: WallPostContentRequest): WallPostDto
    suspend fun deletePost(postId: Long): WallPostDeletionDto
    suspend fun setPinned(postId: Long, pinned: Boolean): WallPinDto

    suspend fun setPostReaction(postId: Long, emoji: String?): WallReactionUpdateDto

    suspend fun comments(postId: Long, beforeId: Long?, limit: Int): WallCommentsPageDto
    suspend fun createComment(postId: Long, request: CreateWallCommentRequest): WallCommentDto
    suspend fun deleteComment(commentId: Long): WallCommentDeletionDto
    suspend fun setCommentReaction(commentId: Long, emoji: String?): WallReactionUpdateDto

    suspend fun uploadPostPhoto(jpeg: ByteArray): WallUploadedPhotoDto
    suspend fun uploadCommentPhoto(jpeg: ByteArray): WallUploadedPhotoDto

    suspend fun settings(): WallSettingsDto
    suspend fun updateSettings(settings: WallSettingsDto): WallSettingsDto
}

@Singleton
class RetrofitWallRemoteDataSource @Inject constructor(
    private val api: WallApi,
) : WallRemoteDataSource {
    override val isLive: Boolean = true

    override suspend fun wall(ownerUserId: String, beforeId: Long?, limit: Int) =
        api.wall(ownerUserId, beforeId, limit)

    override suspend fun post(postId: Long) = api.post(postId)

    override suspend fun createPost(ownerUserId: String, request: CreateWallPostRequest) =
        api.createPost(ownerUserId, request)

    override suspend fun updatePost(postId: Long, request: WallPostContentRequest) = api.updatePost(postId, request)

    override suspend fun deletePost(postId: Long) = api.deletePost(postId)

    override suspend fun setPinned(postId: Long, pinned: Boolean) =
        if (pinned) api.pin(postId) else api.unpin(postId)

    override suspend fun setPostReaction(postId: Long, emoji: String?) =
        if (emoji != null) api.setPostReaction(postId, WallReactionRequest(emoji)) else api.clearPostReaction(postId)

    override suspend fun comments(postId: Long, beforeId: Long?, limit: Int) = api.comments(postId, beforeId, limit)

    override suspend fun createComment(postId: Long, request: CreateWallCommentRequest) =
        api.createComment(postId, request)

    override suspend fun deleteComment(commentId: Long) = api.deleteComment(commentId)

    override suspend fun setCommentReaction(commentId: Long, emoji: String?) =
        if (emoji != null) {
            api.setCommentReaction(commentId, WallReactionRequest(emoji))
        } else {
            api.clearCommentReaction(commentId)
        }

    override suspend fun uploadPostPhoto(jpeg: ByteArray) = api.uploadPostPhoto(jpeg.asFilePart())

    override suspend fun uploadCommentPhoto(jpeg: ByteArray) = api.uploadCommentPhoto(jpeg.asFilePart())

    override suspend fun settings() = api.settings()

    override suspend fun updateSettings(settings: WallSettingsDto) = api.updateSettings(settings)

    private fun ByteArray.asFilePart(): MultipartBody.Part =
        MultipartBody.Part.createFormData(name = "file", filename = "photo.jpg", body = toRequestBody(JpegMediaType))

    private companion object {
        val JpegMediaType = "image/jpeg".toMediaType()
    }
}
