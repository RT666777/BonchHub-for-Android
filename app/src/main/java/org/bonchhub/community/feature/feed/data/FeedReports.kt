package org.bonchhub.community.feature.feed.data

import org.bonchhub.community.core.report.ReportRequest
import org.bonchhub.community.core.report.ReportsRemoteDataSource
import org.bonchhub.community.feature.feed.domain.FeedPost
import org.bonchhub.community.feature.feed.domain.FeedReply
import org.bonchhub.community.feature.wall.data.wallFailure
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FeedReports @Inject constructor(
    private val remote: ReportsRemoteDataSource,
) {
    suspend fun reportPost(post: FeedPost, description: String) = send {
        remote.create(feedPostReportRequest(post, description))
    }

    suspend fun reportReply(postId: Long, reply: FeedReply, description: String) = send {
        remote.create(feedReplyReportRequest(postId, reply, description))
    }

    private suspend fun send(block: suspend () -> Unit) = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        throw wallFailure(error)
    }
}

private const val PREVIEW_LIMIT = 500

private fun String.preview(): String {
    if (codePointCount(0, length) <= PREVIEW_LIMIT) return this
    return substring(0, offsetByCodePoints(0, PREVIEW_LIMIT))
}

internal fun feedPostReportRequest(post: FeedPost, description: String) = ReportRequest(
    subject = "Жалоба на запись в ленте",
    description = description,
    locationType = "feed_post",
    locationId = post.id.toString(),
    metadata = buildJsonObject {
        put("post_id", JsonPrimitive(post.id))
        put("post_author", JsonPrimitive(post.author.userId))
        put("post_text_preview", JsonPrimitive(post.body.preview()))
        put("post_photo_urls", JsonPrimitive(post.photos.joinToString(" ") { it.url }))
        put("screen", JsonPrimitive("feed"))
    },
)

internal fun feedReplyReportRequest(postId: Long, reply: FeedReply, description: String) = ReportRequest(
    subject = "Жалоба на ответ в ленте",
    description = description,
    locationType = "feed_reply",
    locationId = reply.id.toString(),
    metadata = buildJsonObject {
        put("post_id", JsonPrimitive(postId))
        put("reply_id", JsonPrimitive(reply.id))
        put("reply_author", JsonPrimitive(reply.author.userId))
        put("reply_text_preview", JsonPrimitive(reply.body.preview()))
        put("screen", JsonPrimitive("feed_post"))
    },
)
