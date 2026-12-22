package org.bonchhub.community.feature.feed.data

import org.bonchhub.community.feature.wall.data.WallReactionRequest
import org.bonchhub.community.feature.wall.data.WallReactionUpdateDto
import org.bonchhub.community.feature.wall.data.WallUploadedPhotoDto
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

interface FeedRemoteDataSource {
    val isLive: Boolean

    suspend fun page(scope: String, cursor: String?, refresh: String, limit: Int): FeedPageDto
    suspend fun walls(scope: String, beforeId: Long?, limit: Int): FeedWallPageDto

    suspend fun posts(ids: List<Long>): FeedPostsDto
    suspend fun post(postId: Long): FeedPostEnvelopeDto
    suspend fun createPost(request: CreateFeedPostRequest): FeedPostDto
    suspend fun updatePost(postId: Long, request: UpdateFeedPostRequest): FeedPostDto
    suspend fun deletePost(postId: Long)

    suspend fun setReaction(postId: Long, emoji: String?): WallReactionUpdateDto

    suspend fun vote(postId: Long, optionId: Long?): FeedVoteAnswerDto
    suspend fun setHidden(postId: Long, hidden: Boolean)
    suspend fun setMuted(userId: String, muted: Boolean)
    suspend fun muted(): FeedMutedDto
    suspend fun replies(postId: Long, sort: String, offset: Int, limit: Int): FeedRepliesPageDto
    suspend fun createReply(postId: Long, request: CreateFeedReplyRequest): FeedReplyDto
    suspend fun deleteReply(replyId: Long): FeedReplyDeletionDto
    suspend fun setReplyReaction(replyId: Long, emoji: String?): WallReactionUpdateDto
    suspend fun recordViews(request: FeedViewBatchRequest)

    suspend fun uploadPhoto(jpeg: ByteArray): WallUploadedPhotoDto
}

@Singleton
class RetrofitFeedRemoteDataSource @Inject constructor(
    private val api: FeedApi,
) : FeedRemoteDataSource {
    override val isLive: Boolean = true

    override suspend fun page(scope: String, cursor: String?, refresh: String, limit: Int) =
        api.page(scope, cursor, refresh, limit)

    override suspend fun walls(scope: String, beforeId: Long?, limit: Int) = api.walls(scope, beforeId, limit)

    override suspend fun posts(ids: List<Long>) = api.posts(ids.joinToString(","))

    override suspend fun post(postId: Long) = api.post(postId)

    override suspend fun createPost(request: CreateFeedPostRequest) = api.createPost(request)

    override suspend fun updatePost(postId: Long, request: UpdateFeedPostRequest) = api.updatePost(postId, request)

    override suspend fun deletePost(postId: Long) = api.deletePost(postId)

    override suspend fun setReaction(postId: Long, emoji: String?) =
        if (emoji != null) api.setReaction(postId, WallReactionRequest(emoji)) else api.clearReaction(postId)

    override suspend fun vote(postId: Long, optionId: Long?) =
        if (optionId != null) api.vote(postId, FeedVoteRequest(optionId)) else api.retractVote(postId)

    override suspend fun setHidden(postId: Long, hidden: Boolean) =
        if (hidden) api.hide(postId) else api.unhide(postId)

    override suspend fun setMuted(userId: String, muted: Boolean) =
        if (muted) api.mute(userId) else api.unmute(userId)

    override suspend fun muted() = api.muted()

    override suspend fun replies(postId: Long, sort: String, offset: Int, limit: Int) =
        api.replies(postId, sort, offset, limit)

    override suspend fun createReply(postId: Long, request: CreateFeedReplyRequest) = api.createReply(postId, request)

    override suspend fun deleteReply(replyId: Long) = api.deleteReply(replyId)

    override suspend fun setReplyReaction(replyId: Long, emoji: String?) =
        if (emoji != null) {
            api.setReplyReaction(replyId, WallReactionRequest(emoji))
        } else {
            api.clearReplyReaction(replyId)
        }

    override suspend fun recordViews(request: FeedViewBatchRequest) = api.recordViews(request)

    override suspend fun uploadPhoto(jpeg: ByteArray) = api.uploadPhoto(jpeg.asFilePart())

    private fun ByteArray.asFilePart(): MultipartBody.Part =
        MultipartBody.Part.createFormData(name = "file", filename = "photo.jpg", body = toRequestBody(JpegMediaType))

    private companion object {
        val JpegMediaType = "image/jpeg".toMediaType()
    }
}
