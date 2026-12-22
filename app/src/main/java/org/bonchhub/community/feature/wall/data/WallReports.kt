package org.bonchhub.community.feature.wall.data

import org.bonchhub.community.core.report.ReportRequest
import org.bonchhub.community.core.report.ReportsRemoteDataSource
import org.bonchhub.community.feature.wall.domain.CommentPhoto
import org.bonchhub.community.feature.wall.domain.ThreadComment
import org.bonchhub.community.feature.wall.domain.WallPost
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WallReports @Inject constructor(
    private val remote: ReportsRemoteDataSource,
) {
    suspend fun reportPost(post: WallPost, description: String) = send {
        remote.create(
            ReportRequest(
                subject = "Жалоба на запись на стене",
                description = description,
                locationType = "wall_post",
                locationId = post.id.toString(),
                metadata = buildJsonObject {
                    put("post_id", JsonPrimitive(post.id))
                    put("wall_owner", JsonPrimitive(post.ownerUserId))
                    put("post_author", JsonPrimitive(post.author.userId))
                    put("post_text_preview", JsonPrimitive(post.body.take(PREVIEW_LIMIT)))
                    put("post_photo_urls", JsonPrimitive(post.photos.joinToString(" ") { it.url }))
                    put("screen", JsonPrimitive("wall"))
                },
            ),
        )
    }

    suspend fun reportComment(comment: ThreadComment, description: String) = send {
        val serverId = comment.serverId ?: return@send
        remote.create(
            ReportRequest(
                subject = "Жалоба на комментарий на стене",
                description = description,
                locationType = "wall_comment",
                locationId = serverId.toString(),
                metadata = buildJsonObject {
                    put("post_id", JsonPrimitive(comment.postId))
                    put("comment_id", JsonPrimitive(serverId))
                    put("comment_author", JsonPrimitive(comment.authorUserId))
                    put("comment_text_preview", JsonPrimitive(comment.body.take(PREVIEW_LIMIT)))
                    put("comment_photo_url", JsonPrimitive((comment.photo as? CommentPhoto.Remote)?.photo?.url.orEmpty()))
                    put("screen", JsonPrimitive("wall_comments"))
                },
            ),
        )
    }

    private suspend fun send(block: suspend () -> Unit) = try {
        block()
    } catch (cancellation: kotlinx.coroutines.CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        throw wallFailure(error)
    }

    private companion object {
        const val PREVIEW_LIMIT = 500
    }
}
