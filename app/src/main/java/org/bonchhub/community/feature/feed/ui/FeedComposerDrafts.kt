package org.bonchhub.community.feature.feed.ui

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.feed.data.FeedRepository
import org.bonchhub.community.feature.feed.domain.FeedAudience
import org.bonchhub.community.feature.feed.domain.FeedLesson
import org.bonchhub.community.feature.feed.domain.FeedPollDuration
import org.bonchhub.community.feature.feed.domain.FeedPost
import org.bonchhub.community.feature.feed.domain.FeedReplyPolicy
import org.bonchhub.community.feature.wall.data.PostPhotoAttachments
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

@Immutable
data class FeedComposerValues(
    val text: String = "",
    val pollOptions: List<String>? = null,
    val pollDuration: FeedPollDuration = FeedPollDuration.DAY,
    val lesson: FeedLesson? = null,
    val audience: FeedAudience = FeedAudience.EVERYONE,
    val replyPolicy: FeedReplyPolicy = FeedReplyPolicy.EVERYONE,
    val clientPostId: String = UUID.randomUUID().toString(),
    val isRetry: Boolean = false,
)

class FeedComposerSession(
    val values: MutableStateFlow<FeedComposerValues>,
    val attachments: PostPhotoAttachments,
)

@Singleton
class FeedComposerDrafts @Inject constructor(
    private val repository: FeedRepository,
    private val clock: AppClock,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val sessions = HashMap<String, FeedComposerSession>()

    init {
        scope.launch {
            repository.viewer.drop(1).collect {
                val dropped = synchronized(sessions) { sessions.values.toList().also { sessions.clear() } }
                dropped.forEach { it.attachments.discard() }
            }
        }
    }

    fun session(key: String, post: FeedPost?): FeedComposerSession = synchronized(sessions) {
        sessions.getOrPut(key) {
            FeedComposerSession(
                values = MutableStateFlow(
                    if (post == null) {
                        FeedComposerValues()
                    } else {
                        FeedComposerValues(
                            text = post.body,
                            pollOptions = post.poll?.options?.map { it.title },
                            pollDuration = FeedPollDuration.DAY,
                            lesson = post.lesson,
                            audience = post.audience,
                            replyPolicy = post.replyPolicy,
                        )
                    },
                ),
                attachments = PostPhotoAttachments(
                    initial = post?.photos.orEmpty(),
                    uploader = repository,
                    clock = clock,
                    scope = scope,
                    videoUploader = repository.takeIf { it.acceptsVideos },
                ),
            )
        }
    }

    fun discard(key: String, sent: Boolean = false) {
        synchronized(sessions) { sessions.remove(key) }?.attachments?.discard(sent)
    }
}
