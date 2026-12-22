package org.bonchhub.community.feature.feed.data

import android.net.Uri
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.ReadSequence
import org.bonchhub.community.feature.feed.domain.FEED_COUNTERS_BATCH
import org.bonchhub.community.feature.feed.domain.FEED_PAGE_SIZE
import org.bonchhub.community.feature.feed.domain.FEED_REPLIES_PAGE_SIZE
import org.bonchhub.community.feature.feed.domain.FeedAudience
import org.bonchhub.community.feature.feed.domain.FeedLesson
import org.bonchhub.community.feature.feed.domain.FeedMutedAuthor
import org.bonchhub.community.feature.feed.domain.FeedPageResult
import org.bonchhub.community.feature.feed.domain.FeedPoll
import org.bonchhub.community.feature.feed.domain.FeedPollDuration
import org.bonchhub.community.feature.feed.domain.FeedPost
import org.bonchhub.community.feature.feed.domain.FeedPostEvent
import org.bonchhub.community.feature.feed.domain.FeedRefresh
import org.bonchhub.community.feature.feed.domain.FeedRepliesPage
import org.bonchhub.community.feature.feed.domain.FeedReply
import org.bonchhub.community.feature.feed.domain.FeedReplyPolicy
import org.bonchhub.community.feature.feed.domain.FeedReplySort
import org.bonchhub.community.feature.feed.domain.FeedScope
import org.bonchhub.community.feature.feed.domain.FeedViewBatch
import org.bonchhub.community.feature.feed.domain.FeedViewer
import org.bonchhub.community.feature.feed.domain.FeedWallPage
import org.bonchhub.community.feature.feed.domain.clampedViewItem
import org.bonchhub.community.feature.messenger.data.realtime.RealtimeTopics
import org.bonchhub.community.core.video.data.PreparedVideo
import org.bonchhub.community.core.video.data.VideoPreparation
import org.bonchhub.community.core.video.data.VideoPreview
import org.bonchhub.community.core.video.data.VideoUploadClient
import org.bonchhub.community.core.video.data.VideoUploadException
import org.bonchhub.community.core.video.data.VideoUploadScope
import org.bonchhub.community.core.video.data.VideoUploadState
import org.bonchhub.community.feature.wall.data.PostPhotoUploader
import org.bonchhub.community.feature.wall.data.PostVideoUploader
import org.bonchhub.community.feature.wall.data.PreparedPhoto
import org.bonchhub.community.feature.wall.data.WallRepository
import org.bonchhub.community.feature.wall.data.toDomain
import org.bonchhub.community.feature.wall.data.toSummary
import org.bonchhub.community.feature.wall.domain.PostMediaKind
import org.bonchhub.community.feature.wall.domain.PostMediaRef
import org.bonchhub.community.feature.wall.domain.PostPhoto
import org.bonchhub.community.feature.wall.domain.ReactionSummary
import org.bonchhub.community.feature.wall.domain.WallException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class FeedPostDraft(
    val body: String,
    val media: List<PostMediaRef>,
    val pollOptions: List<String>?,
    val pollDuration: FeedPollDuration,
    val lesson: FeedLesson?,
    val audience: FeedAudience,
    val replyPolicy: FeedReplyPolicy,
    val clientPostId: String,
)

@Singleton
class FeedRepository @Inject constructor(
    private val remote: FeedRemoteDataSource,
    private val topics: RealtimeTopics,
    private val accounts: AccountRepository,
    private val wall: WallRepository,
    private val videoPreparation: dagger.Lazy<VideoPreparation>,
    private val videoUploads: dagger.Lazy<VideoUploadClient>,
    private val clock: AppClock,
    private val json: Json,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) : PostPhotoUploader, PostVideoUploader {
    val isLive: Boolean get() = remote.isLive

    val acceptsVideos: Boolean get() = remote.isLive

    val viewer: StateFlow<FeedViewer> = accounts.account
        .map<_, FeedViewer> { account -> account?.let { FeedViewer.SignedIn(it.userId) } ?: FeedViewer.SignedOut }
        .distinctUntilChanged()
        .stateIn(applicationScope, SharingStarted.Eagerly, FeedViewer.Unknown)

    suspend fun currentViewer(): WallRepository.Viewer? = wall.currentViewer()

    suspend fun page(
        scope: FeedScope,
        cursor: String?,
        refresh: FeedRefresh,
        limit: Int = FEED_PAGE_SIZE,
    ): FeedPageResult {
        val readAt = ReadSequence.next()
        return call(isPageRequest = true) {
            remote.page(scope.wireName, cursor, refresh.wireName, limit).toDomain(scope, clock.instant(), readAt)
        }
    }

    suspend fun posts(ids: List<Long>): List<FeedPost> {
        val asked = ids.distinct().take(FEED_COUNTERS_BATCH)
        if (asked.isEmpty()) return emptyList()
        val readAt = ReadSequence.next()
        return call {
            remote.posts(asked).items.map { it.toDomain(isViewerSpecific = true, receivedAt = clock.instant(), readAt = readAt) }
        }
    }

    suspend fun post(postId: Long): FeedPost {
        val readAt = ReadSequence.next()
        return call {
            remote.post(postId).post.toDomain(isViewerSpecific = true, receivedAt = clock.instant(), readAt = readAt)
        }
    }

    suspend fun walls(beforeId: Long?, limit: Int = FEED_PAGE_SIZE): FeedWallPage = call {
        remote.walls(FeedScope.FOR_YOU.wireName, beforeId, limit).toDomain(json, clock.instant())
    }

    suspend fun replies(
        postId: Long,
        sort: FeedReplySort,
        offset: Int,
        limit: Int = FEED_REPLIES_PAGE_SIZE,
    ): FeedRepliesPage {
        val readAt = ReadSequence.next()
        return call {
            remote.replies(postId, sort.wireName, offset, limit).toDomain(postId, sort, clock.instant(), readAt)
        }
    }

    suspend fun mutedAuthors(): List<FeedMutedAuthor> = call { remote.muted().users.map { it.toDomain() } }

    suspend fun createPost(draft: FeedPostDraft): FeedPost {
        val readAt = ReadSequence.next()
        return call {
            remote.createPost(
                CreateFeedPostRequest(
                    body = draft.body,
                    photoIds = draft.media.photoIds(),
                    media = draft.media.map { it.toRequest() },
                    poll = draft.pollOptions?.let { FeedPollRequest(it, draft.pollDuration.wireName) },
                    lesson = draft.lesson?.let { FeedLessonRequest(it.subject, it.kind, it.time, it.room) },
                    audience = draft.audience.wireName,
                    replyPolicy = draft.replyPolicy.wireName,
                    clientPostId = draft.clientPostId,
                ),
            ).toDomain(isViewerSpecific = true, receivedAt = clock.instant(), readAt = readAt)
        }
    }

    suspend fun updatePost(postId: Long, body: String, media: List<PostMediaRef>): FeedPost {
        val readAt = ReadSequence.next()
        return call {
            remote.updatePost(
                postId,
                UpdateFeedPostRequest(body = body, photoIds = media.photoIds(), media = media.map { it.toRequest() }),
            )
                .toDomain(isViewerSpecific = true, receivedAt = clock.instant(), readAt = readAt)
        }
    }

    suspend fun deletePost(postId: Long) = call { remote.deletePost(postId) }

    suspend fun setReaction(postId: Long, emoji: String?): ReactionSummary = call {
        remote.setReaction(postId, emoji).toSummary()
    }

    suspend fun setReplyReaction(replyId: Long, emoji: String?): ReactionSummary = call {
        remote.setReplyReaction(replyId, emoji).toSummary()
    }

    suspend fun vote(postId: Long, optionId: Long?): FeedPoll = call {
        remote.vote(postId, optionId).poll.toDomain(isViewerSpecific = true)
    }

    suspend fun setHidden(postId: Long, hidden: Boolean) = call { remote.setHidden(postId, hidden) }

    suspend fun setMuted(userId: String, muted: Boolean) = call { remote.setMuted(userId, muted) }

    suspend fun createReply(postId: Long, body: String, replyToId: Long?, clientReplyId: String): FeedReply = call {
        remote.createReply(postId, CreateFeedReplyRequest(body = body, replyToId = replyToId, clientReplyId = clientReplyId))
            .toDomain(postId, isViewerSpecific = true, receivedAt = clock.instant())
    }

    suspend fun deleteReply(replyId: Long): Int = call { remote.deleteReply(replyId).replyCount }

    suspend fun recordViews(batch: FeedViewBatch) {
        remote.recordViews(FeedViewBatchRequest(batch.batchId, batch.items.map(::clampedViewItem)))
    }

    override suspend fun preparePhoto(uri: Uri): PreparedPhoto = wall.preparePhoto(uri)

    override suspend fun uploadPostPhoto(photo: PreparedPhoto): PostPhoto = call {
        remote.uploadPhoto(photo.jpeg).photo.toDomain() ?: throw WallException.Unavailable()
    }

    override fun isVideo(uri: Uri): Boolean = videoPreparation.get().isVideo(uri)

    override suspend fun previewVideo(uri: Uri): VideoPreview? = videoPreparation.get().preview(uri)

    override suspend fun prepareVideo(uri: Uri, onProgress: (Float) -> Unit): PreparedVideo =
        videoPreparation.get().prepare(uri, onProgress)

    override suspend fun uploadPostVideo(
        video: PreparedVideo,
        resuming: VideoUploadState?,
        onStarted: (VideoUploadState) -> Unit,
        onProgress: (Float) -> Unit,
    ): PostPhoto = videoUploads.get().upload(video.file, VideoUploadScope.FEED, resuming, { onStarted(it) }, onProgress)
        .toPostPhoto() ?: throw VideoUploadException.Unavailable()

    override suspend fun cancelVideoUpload(state: VideoUploadState) = videoUploads.get().cancel(state)

    override fun discardVideo(file: File) = videoPreparation.get().discard(file)

    fun follow(owner: String, postId: Long) {
        if (remote.isLive) topics.setTopics(owner, setOf(feedPostTopic(postId)))
    }

    fun unfollow(owner: String) {
        if (remote.isLive) topics.setTopics(owner, emptySet())
    }

    val resubscribed: Flow<Unit> get() = topics.resubscribed

    fun events(postId: Long): Flow<FeedPostEvent> {
        val topic = feedPostTopic(postId)
        return topics.frames
            .filter { it.topic == topic }
            .mapNotNull { frame ->
                decodeFeedFrame(json, frame.payload)?.toEvent(postId, clock.instant(), ReadSequence.next())
            }
    }

    private suspend fun <T> call(isPageRequest: Boolean = false, block: suspend () -> T): T = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        throw feedFailure(error, isPageRequest)
    }
}

private fun List<PostMediaRef>.photoIds(): List<Long> = filter { it.kind == PostMediaKind.PHOTO }.map { it.id }
