package org.bonchhub.community.feature.feed.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.feature.wall.domain.PostPhoto
import org.bonchhub.community.feature.wall.domain.ReactionSummary
import org.bonchhub.community.feature.wall.domain.WallAuthor
import org.bonchhub.community.feature.wall.domain.WallCapabilities
import org.bonchhub.community.feature.wall.domain.WallDenial
import org.bonchhub.community.feature.wall.domain.WallPost
import java.time.Duration
import java.time.Instant
import kotlinx.serialization.Serializable

const val FEED_POST_MAX_LENGTH = 500
const val FEED_REPLY_MAX_LENGTH = 500

const val FEED_MAX_POST_PHOTOS = 4
const val FEED_POLL_MIN_OPTIONS = 2
const val FEED_POLL_MAX_OPTIONS = 4
const val FEED_POLL_OPTION_MAX_LENGTH = 80

const val FEED_PAGE_SIZE = 20
const val FEED_REPLIES_PAGE_SIZE = 30

const val FEED_COUNTERS_BATCH = 50

const val FEED_LOAD_MORE_THRESHOLD = 5

const val FEED_EMPTY_PAGE_RUN_LIMIT = 30
val FEED_FIRST_PAGE_INTERVAL: Duration = Duration.ofSeconds(10)
const val FEED_COLLAPSED_CHILDREN = 2
const val FEED_LESSON_CANDIDATES = 8
const val FEED_VIEW_BATCH_LIMIT = 100
const val FEED_VIEW_MIN_DWELL_MS = 1_000L
const val FEED_VIEW_FLUSH_MS = 20_000L

const val FEED_VIEW_MAX_DWELL_MS = 86_400_000L
const val FEED_VIEW_MAX_POSITION = 10_000

enum class FeedScope(val wireName: String) {
    FOR_YOU("forYou"),
    FOLLOWING("following"),
    ;

    val requiresAccount: Boolean get() = this != FOR_YOU
}

enum class FeedSection(val key: String, val postScope: FeedScope?) {
    FOR_YOU("forYou", FeedScope.FOR_YOU),
    FOLLOWING("following", FeedScope.FOLLOWING),
    WALLS("walls", null),
}

enum class FeedRefresh(val wireName: String) { SOFT("soft"), HARD("hard") }

enum class FeedReplySort(val wireName: String) { TOP("top"), RECENT("recent") }

@Serializable
enum class FeedPollDuration(val wireName: String) { DAY("day"), THREE_DAYS("threeDays"), WEEK("week") }

@Serializable
enum class FeedAudience(val wireName: String) {
    EVERYONE("everyone"),
    GROUP("group"),
    FOLLOWERS("followers"),
    ;

    companion object {
        fun of(raw: String?): FeedAudience = entries.firstOrNull { it.wireName == raw } ?: EVERYONE
    }
}

@Serializable
enum class FeedReplyPolicy(val wireName: String) {
    EVERYONE("everyone"),
    FOLLOWERS("followers"),
    NOBODY("nobody"),
    ;

    companion object {
        fun of(raw: String?): FeedReplyPolicy = entries.firstOrNull { it.wireName == raw } ?: EVERYONE
    }
}

sealed interface FeedViewer {
    data object Unknown : FeedViewer
    data object SignedOut : FeedViewer
    data class SignedIn(val userId: String) : FeedViewer
}

@Immutable
data class FeedAuthor(
    val userId: String,
    val name: String,
    val username: String?,
    val avatarUrl: String?,
    val group: String?,
    val isOfficial: Boolean,
    val profileVisible: Boolean,
)

@Immutable
data class FeedPollOption(val id: Long, val title: String, val votes: Int)

@Immutable
data class FeedPoll(
    val options: List<FeedPollOption>,
    val myVote: Long?,
    val closesAt: Instant?,
    val isClosedOnServer: Boolean,
) {
    val totalVotes: Int get() = options.sumOf { it.votes }
    val hasVoted: Boolean get() = myVote != null
}

@Immutable
@Serializable
data class FeedLesson(val subject: String, val kind: String, val time: String, val room: String)

@Immutable
data class FeedReplyAddressee(val replyId: Long, val userId: String, val name: String, val username: String?)

@Immutable
data class FeedReply(
    val id: Long,
    val postId: Long,
    val rootId: Long?,
    val author: FeedAuthor,
    val body: String,
    val createdAt: Instant,
    val isDeleted: Boolean,
    val replyTo: FeedReplyAddressee?,
    val clientReplyId: String?,
    val reactions: ReactionSummary,
    val children: List<FeedReply>,
) {
    val reactionsTotal: Int get() = reactions.counts.sumOf { it.count }
}

enum class FeedReplyPreviewReason(val wireName: String) {
    FRIEND("friend"),
    ANSWERED("answered"),
    FOLLOWING("following"),
    AUTHOR("author"),
    POPULAR("popular"),
    ;

    companion object {
        fun of(raw: String?): FeedReplyPreviewReason? =
            if (raw == null) null else entries.firstOrNull { it.wireName == raw } ?: POPULAR
    }
}

@Immutable
data class FeedTopReply(val reply: FeedReply, val childCount: Int, val reason: FeedReplyPreviewReason?)

@Immutable
data class FeedCapabilities(
    val isMine: Boolean,
    val isModerator: Boolean,
    val canReply: Boolean,
    val replyDenial: WallDenial?,
    val canReact: Boolean,
    val canDelete: Boolean,
    val followsAuthor: Boolean,
) {
    companion object {
        val None = FeedCapabilities(
            isMine = false,
            isModerator = false,
            canReply = false,
            replyDenial = null,
            canReact = false,
            canDelete = false,
            followsAuthor = false,
        )
    }
}

@Immutable
data class FeedPost(
    val id: Long,
    val author: FeedAuthor,
    val body: String,
    val createdAt: Instant,
    val editedAt: Instant?,
    val editableUntil: Instant?,
    val clientPostId: String?,
    val audience: FeedAudience,
    val replyPolicy: FeedReplyPolicy,
    val photos: List<PostPhoto>,
    val poll: FeedPoll?,
    val lesson: FeedLesson?,
    val reactions: ReactionSummary,
    val replyCount: Int,
    val views: Int,
    val topReply: FeedTopReply?,
    val isSeen: Boolean,
    val capabilities: FeedCapabilities,
    val readAt: Long,
) {
    val acceptsReplies: Boolean get() = capabilities.canReply

    fun isEditable(now: Instant): Boolean =
        capabilities.isMine && editableUntil != null && now.isBefore(editableUntil)
}

@Immutable
data class FeedWallExtras(val owner: WallAuthor, val capabilities: WallCapabilities)

data class FeedPageResult(
    val scope: FeedScope,
    val session: String?,
    val items: List<FeedPost>,
    val nextCursor: String?,
    val hasMore: Boolean,
    val seenBoundaryPostId: Long?,
    val newCount: Int,
    val throttled: Boolean,
    val refreshAfterSeconds: Int,
)

data class FeedWallPage(
    val items: List<Pair<WallPost, FeedWallExtras>>,
    val nextBeforeId: Long?,
    val hasMore: Boolean,
)

data class FeedRepliesPage(
    val postId: Long,
    val sort: FeedReplySort,
    val threads: List<FeedReply>,
    val replyCount: Int,
    val nextOffset: Int?,
    val capabilities: FeedCapabilities,
    val readAt: Long,
)

@Immutable
data class FeedMutedAuthor(
    val userId: String,
    val name: String,
    val username: String?,
    val avatarUrl: String?,
    val since: Instant?,
)

sealed interface FeedPostEvent {
    val postId: Long

    data class Updated(override val postId: Long, val post: FeedPost) : FeedPostEvent
    data class Deleted(override val postId: Long) : FeedPostEvent
    data class Reactions(override val postId: Long, val reactions: ReactionSummary) : FeedPostEvent

    data class ReplyCreated(override val postId: Long, val reply: FeedReply, val replyCount: Int?) : FeedPostEvent
    data class ReplyDeleted(override val postId: Long, val replyId: Long, val replyCount: Int?) : FeedPostEvent
    data class ReplyReactions(
        override val postId: Long,
        val replyId: Long,
        val reactions: ReactionSummary,
    ) : FeedPostEvent

    data class Poll(override val postId: Long, val poll: FeedPoll) : FeedPostEvent
}

sealed class FeedException(cause: Throwable? = null) : Exception(cause) {
    class SessionExpired : FeedException()

    class Rejected(cause: Throwable) : FeedException(cause)

    class Throttled(val serverMessage: String?) : FeedException()

    class AlreadyPublished : FeedException()
}
