package org.bonchhub.community.feature.notificationfeed.domain

import androidx.compose.runtime.Immutable
import java.time.Instant

@Immutable
data class FeedEvent(
    val id: Long,
    val kind: String,
    val title: String,
    val body: String,
    val link: String?,
    val occurrences: Int,
    val createdAt: Instant,
    val readAt: Instant?,
) {
    val isUnread: Boolean get() = readAt == null
}

@Immutable
data class FeedSnapshot(
    val events: List<FeedEvent>,
    val unreadCount: Int,
    val hasMore: Boolean,
)

enum class NotificationCategory { SCHEDULE, STUDY, MESSAGES, APP }

object NotificationKind {
    const val SCHEDULE_CHANGE = "schedule_change"
    const val AUTO_MARK = "auto_mark"
    const val LK_MESSAGE = "lk_message"
    const val LK_GROUP_FILES = "lk_group_files"
    const val LK_ZACHETKA = "lk_zachetka"
    const val LK_ATTESTATION = "lk_attestation"
    const val LK_ELECTIVES = "lk_electives"
    const val LK_TEACHER_SURVEY = "lk_teacher_survey"
    const val LK_DIARY = "lk_diary"
    const val LK_ABSENCE = "lk_absence"
    const val REVIEW_COMMENT = "review_comment"
    const val WALL_POST = "wall_post"
    const val WALL_COMMENT = "wall_comment"
    const val FEED_REPLY = "feed_reply"
    const val SOCIAL_REQUEST = "social_request"
    const val SOCIAL_FRIEND = "social_friend"
    const val SUGGESTION_STATUS = "suggestion_status"
    const val SUGGESTION = "suggestion"
    const val AWARD = "award"
    const val ROOM_PHOTO_REPORT = "room_photo_report"
    const val GROUP_ANNOUNCEMENT = "group_announcement"
    const val GROUP_HOMEWORK = "group_homework"
    const val GROUP_HOMEWORK_DIGEST = "group_homework_digest"
    const val GROUP_PROPOSAL = "group_proposal"
    const val GROUP_PROPOSAL_RESOLVED = "group_proposal_resolved"

    fun categoryOf(kind: String): NotificationCategory = when (kind) {
        SCHEDULE_CHANGE, AUTO_MARK -> NotificationCategory.SCHEDULE
        LK_ZACHETKA, LK_ATTESTATION, LK_ELECTIVES, LK_TEACHER_SURVEY, LK_DIARY, LK_ABSENCE,
        GROUP_ANNOUNCEMENT, GROUP_HOMEWORK, GROUP_HOMEWORK_DIGEST, GROUP_PROPOSAL, GROUP_PROPOSAL_RESOLVED,
        -> NotificationCategory.STUDY
        LK_MESSAGE, LK_GROUP_FILES, WALL_POST, WALL_COMMENT, FEED_REPLY, SOCIAL_REQUEST, SOCIAL_FRIEND,
        -> NotificationCategory.MESSAGES
        else -> NotificationCategory.APP
    }
}
