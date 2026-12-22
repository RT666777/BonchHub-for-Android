package org.bonchhub.community.core.notifications

import java.net.URLEncoder
import java.time.LocalDate

object PushLinks {
    const val SCHEME = "bonchhub"

    const val SCHEDULE = "$SCHEME://schedule"
    const val SCHEDULE_CHANGES = "$SCHEME://schedule/changes"
    const val MENU_RECORD_BOOK = "$SCHEME://menu/zachetka"
    const val MENU_ATTESTATION = "$SCHEME://menu/attestation"
    const val MENU_ELECTIVES = "$SCHEME://menu/electives"
    const val MENU_TEACHER_SURVEY = "$SCHEME://menu/teacher-survey"
    const val MENU_TEACHERS = "$SCHEME://menu/teachers"
    const val MESSAGES_TEACHERS = "$SCHEME://messages/teachers"
    const val MESSAGES_USERS = "$SCHEME://messages/users"
    const val MESSAGES_GROUP_FILES = "$SCHEME://messages/files"
    const val PROFILE = "$SCHEME://profile"
    const val MENU_TASKS = "$SCHEME://menu/tasks"
    const val MENU_GROUP = "$SCHEME://menu/group"
    const val MENU_DATING = "$SCHEME://menu/dating"
    const val PROFILE_FRIENDS = "$SCHEME://profile/friends"
    const val PROFILE_FRIEND_REQUESTS = "$SCHEME://profile/friends/requests"
    const val PROFILE_MY_SUGGESTIONS = "$SCHEME://profile/my-suggestions"

    fun scheduleDay(date: LocalDate): String = "$SCHEDULE?$KEY_DATE=$date"

    fun chat(chatId: Long, peerUserId: String? = null): String {
        val base = "$SCHEME://messages/chat/$chatId"
        if (peerUserId.isNullOrBlank()) return base
        return "$base?peer=" + URLEncoder.encode(peerUserId, Charsets.UTF_8.name()).replace("+", "%20")
    }

    fun task(reference: String): String = "$SCHEME://tasks/$reference"

    fun wallPost(postId: Long): String = "$SCHEME://wall/post/$postId"

    fun feedPost(postId: Long): String = "$SCHEME://feed/post/$postId?reply=1"

    fun groupPost(postId: Long): String = "$SCHEME://group/post/$postId"

    fun reviewComments(reviewId: Long, teacherId: Long): String =
        "$SCHEME://review/$reviewId?teacher=$teacherId"

    fun fallback(type: String?, data: Map<String, String>): String? = when (type) {
        "schedule_change" -> SCHEDULE_CHANGES
        "auto_mark" -> SCHEDULE
        "lk_message" -> MESSAGES_TEACHERS
        "lk_group_files" -> MESSAGES_GROUP_FILES
        "lk_zachetka" -> MENU_RECORD_BOOK
        "lk_attestation" -> MENU_ATTESTATION
        "lk_electives" -> MENU_ELECTIVES
        "lk_teacher_survey" -> MENU_TEACHER_SURVEY
        "messenger_message" -> data.long(KEY_CHAT_ID)?.let { chat(it, data[KEY_SENDER_USER_ID]) }
            ?: MESSAGES_USERS
        "review_comment" -> {
            val reviewId = data.long(KEY_REVIEW_ID)
            val teacherId = data.long(KEY_TEACHER_ID)
            if (reviewId != null && teacherId != null) reviewComments(reviewId, teacherId) else MENU_TEACHERS
        }
        "suggestion_status" -> PROFILE_MY_SUGGESTIONS
        "wall_post", "wall_comment" -> data.long(KEY_POST_ID)?.let(::wallPost) ?: PROFILE
        "feed_reply" -> data.long(KEY_POST_ID)?.let(::feedPost) ?: "$SCHEME://menu/feed"
        "task_lesson_moved", "task_reminder" -> MENU_TASKS
        "group_announcement", "group_homework", "group_proposal_resolved" ->
            data.long(KEY_GROUP_POST_ID)?.let(::groupPost) ?: MENU_GROUP
        "group_proposal" -> MENU_GROUP
        "group_homework_digest" -> MENU_TASKS
        "dating_like", "dating_match" -> MENU_DATING
        "social_request" -> PROFILE_FRIEND_REQUESTS
        "social_friend" -> PROFILE_FRIENDS
        "lesson_reminder", "day_summary", "week_summary" -> SCHEDULE
        else -> null
    }

    const val KEY_LINK = "link"
    const val KEY_DATE = "date"
    private const val KEY_CHAT_ID = "chatId"
    private const val KEY_SENDER_USER_ID = "senderUserId"
    private const val KEY_REVIEW_ID = "review_id"
    private const val KEY_TEACHER_ID = "teacher_id"
    private const val KEY_POST_ID = "post_id"
    private const val KEY_GROUP_POST_ID = "postId"

    private fun Map<String, String>.long(key: String): Long? =
        get(key)?.trim()?.toLongOrNull()?.takeIf { it > 0 }
}
