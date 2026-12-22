package org.bonchhub.community.core.notifications

enum class PushType(
    val wireName: String,
    val channel: BonchNotificationChannel,
    val pref: ((NotificationPreferences) -> Boolean)?,
) {
    SCHEDULE_CHANGE(
        wireName = "schedule_change",
        channel = BonchNotificationChannel.SCHEDULE_CHANGES,
        pref = NotificationPreferences::scheduleChanges,
    ),
    CABINET_MESSAGE(
        wireName = "lk_message",
        channel = BonchNotificationChannel.CABINET_MESSAGES,
        pref = NotificationPreferences::cabinetMessages,
    ),
    NEW_GRADE(
        wireName = "lk_zachetka",
        channel = BonchNotificationChannel.GRADES,
        pref = NotificationPreferences::newGrades,
    ),
    ATTESTATION(
        wireName = "lk_attestation",
        channel = BonchNotificationChannel.ATTESTATIONS,
        pref = NotificationPreferences::attestations,
    ),
    GROUP_FILES(
        wireName = "lk_group_files",
        channel = BonchNotificationChannel.GROUP_FILES,
        pref = NotificationPreferences::groupFiles,
    ),
    ELECTIVES(
        wireName = "lk_electives",
        channel = BonchNotificationChannel.CABINET_EVENTS,
        pref = NotificationPreferences::electives,
    ),
    TEACHER_SURVEY(
        wireName = "lk_teacher_survey",
        channel = BonchNotificationChannel.CABINET_EVENTS,
        pref = NotificationPreferences::teacherSurvey,
    ),
    AUTO_ATTENDANCE(
        wireName = "auto_mark",
        channel = BonchNotificationChannel.AUTO_ATTENDANCE,
        pref = NotificationPreferences::autoAttendance,
    ),
    MESSENGER_MESSAGE(
        wireName = "messenger_message",
        channel = BonchNotificationChannel.MESSENGER,
        pref = NotificationPreferences::messengerMessages,
    ),
    REVIEW_COMMENT(
        wireName = "review_comment",
        channel = BonchNotificationChannel.REVIEWS,
        pref = NotificationPreferences::reviewReplies,
    ),
    WALL_POST(
        wireName = "wall_post",
        channel = BonchNotificationChannel.WALL,
        pref = NotificationPreferences::wallPosts,
    ),
    WALL_COMMENT(
        wireName = "wall_comment",
        channel = BonchNotificationChannel.WALL,
        pref = NotificationPreferences::wallComments,
    ),

    GROUP_ANNOUNCEMENT(
        wireName = "group_announcement",
        channel = BonchNotificationChannel.GROUP,
        pref = NotificationPreferences::groupAnnouncements,
    ),

    GROUP_HOMEWORK(
        wireName = "group_homework",
        channel = BonchNotificationChannel.GROUP,
        pref = NotificationPreferences::groupHomework,
    ),

    GROUP_HOMEWORK_DIGEST(
        wireName = "group_homework_digest",
        channel = BonchNotificationChannel.GROUP,
        pref = NotificationPreferences::groupHomework,
    ),

    GROUP_PROPOSAL(
        wireName = "group_proposal",
        channel = BonchNotificationChannel.GROUP,
        pref = NotificationPreferences::groupHomework,
    ),

    GROUP_PROPOSAL_RESOLVED(
        wireName = "group_proposal_resolved",
        channel = BonchNotificationChannel.GROUP,
        pref = NotificationPreferences::groupHomework,
    ),

    DATING_LIKE(
        wireName = "dating_like",
        channel = BonchNotificationChannel.DATING,
        pref = NotificationPreferences::dating,
    ),

    DATING_MATCH(
        wireName = "dating_match",
        channel = BonchNotificationChannel.DATING,
        pref = NotificationPreferences::dating,
    ),

    SOCIAL_REQUEST(
        wireName = "social_request",
        channel = BonchNotificationChannel.FRIENDS,
        pref = NotificationPreferences::socialFollows,
    ),

    SOCIAL_FRIEND(
        wireName = "social_friend",
        channel = BonchNotificationChannel.FRIENDS,
        pref = NotificationPreferences::socialFollows,
    ),

    SUGGESTION_STATUS(
        wireName = "suggestion_status",
        channel = BonchNotificationChannel.SUGGESTIONS,
        pref = NotificationPreferences::suggestionStatus,
    ),

    TASK_LESSON_MOVED(
        wireName = "task_lesson_moved",
        channel = BonchNotificationChannel.SCHEDULE_CHANGES,
        pref = NotificationPreferences::scheduleChanges,
    ),

    TASK_REMINDER(
        wireName = "task_reminder",
        channel = BonchNotificationChannel.TASKS,
        pref = null,
    ),

    LESSON_REMINDER(
        wireName = "lesson_reminder",
        channel = BonchNotificationChannel.LESSONS,
        pref = NotificationPreferences::lessonReminder,
    ),
    DAY_SUMMARY(
        wireName = "day_summary",
        channel = BonchNotificationChannel.SUMMARIES,
        pref = NotificationPreferences::daySummary,
    ),
    WEEK_SUMMARY(
        wireName = "week_summary",
        channel = BonchNotificationChannel.SUMMARIES,
        pref = NotificationPreferences::weekSummary,
    ),

    OTHER(
        wireName = "",
        channel = BonchNotificationChannel.ANNOUNCEMENTS,
        pref = null,
    ),
    ;

    fun isAllowedBy(preferences: NotificationPreferences): Boolean =
        channel.isAvailable && preferences.allEnabled && (pref?.invoke(preferences) ?: true)

    companion object {
        private val byWireName = entries.associateBy(PushType::wireName)

        fun of(wireName: String?): PushType = byWireName[wireName] ?: OTHER
    }
}

data class PushMessage(
    val type: PushType,
    val title: String,
    val body: String,
    val collapseKey: String?,
    val links: List<String>,
) {
    companion object {
        const val KEY_TYPE = "type"
        const val KEY_TITLE = "title"
        const val KEY_BODY = "body"

        fun from(data: Map<String, String>, collapseKey: String?): PushMessage? {
            val body = data[KEY_BODY]?.takeIf(String::isNotBlank) ?: return null
            return PushMessage(
                type = PushType.of(data[KEY_TYPE]),
                title = data[KEY_TITLE]?.takeIf(String::isNotBlank).orEmpty(),
                body = body,
                collapseKey = collapseKey,
                links = listOfNotNull(
                    data[PushLinks.KEY_LINK]?.trim()?.takeIf(String::isNotEmpty),
                    PushLinks.fallback(data[KEY_TYPE], data),
                ).distinct(),
            )
        }
    }
}
