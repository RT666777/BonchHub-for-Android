package org.bonchhub.community.core.notifications

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT
import javax.inject.Inject
import javax.inject.Singleton

interface NotificationPreferencesApi {
    @GET("me/notifications")
    suspend fun preferences(): NotificationPreferencesDto

    @PUT("me/notifications")
    suspend fun update(@Body patch: JsonObject)
}

@Serializable
data class NotificationPreferencesDto(
    @SerialName("all_notifications") val allNotifications: Boolean? = null,
    @SerialName("pair_reminder") val pairReminder: Boolean? = null,
    @SerialName("pair_before_mins") val pairBeforeMinutes: Int? = null,
    @SerialName("changes") val scheduleChanges: Boolean? = null,
    @SerialName("lk_messages") val cabinetMessages: Boolean? = null,
    @SerialName("lk_zachetka") val newGrades: Boolean? = null,
    @SerialName("lk_attestation") val attestations: Boolean? = null,
    @SerialName("lk_group_files") val groupFiles: Boolean? = null,
    @SerialName("lk_electives") val electives: Boolean? = null,
    @SerialName("lk_teacher_survey") val teacherSurvey: Boolean? = null,
    @SerialName("auto_mark") val autoAttendance: Boolean? = null,
    @SerialName("messenger_message") val messengerMessages: Boolean? = null,
    @SerialName("messages_full_text") val showMessageText: Boolean? = null,
    @SerialName("review_comment") val reviewReplies: Boolean? = null,
    @SerialName("wall_post") val wallPosts: Boolean? = null,
    @SerialName("wall_comment") val wallComments: Boolean? = null,
    @SerialName("group_announcements") val groupAnnouncements: Boolean? = null,
    @SerialName("group_homework") val groupHomework: Boolean? = null,
    @SerialName("dating") val dating: Boolean? = null,
    @SerialName("social_follow") val socialFollows: Boolean? = null,
    @SerialName("suggestion_status") val suggestionStatus: Boolean? = null,
    @SerialName("day_summary") val daySummary: Boolean? = null,
    @SerialName("day_summary_time") val daySummaryTime: String? = null,
    @SerialName("week_summary") val weekSummary: Boolean? = null,
    @SerialName("week_summary_day") val weekSummaryDay: Int? = null,
    @SerialName("week_summary_time") val weekSummaryTime: String? = null,
    @SerialName("quiet_hours") val quietHours: Boolean? = null,
    @SerialName("quiet_start") val quietStart: String? = null,
    @SerialName("quiet_end") val quietEnd: String? = null,
)

object NotificationPreferenceKeys {
    const val ALL = "all_notifications"
    const val LESSON_REMINDER = "pair_reminder"
    const val LESSON_REMINDER_MINUTES = "pair_before_mins"
    const val SCHEDULE_CHANGES = "changes"
    const val CABINET_MESSAGES = "lk_messages"
    const val NEW_GRADES = "lk_zachetka"
    const val ATTESTATIONS = "lk_attestation"
    const val GROUP_FILES = "lk_group_files"
    const val ELECTIVES = "lk_electives"
    const val TEACHER_SURVEY = "lk_teacher_survey"
    const val AUTO_ATTENDANCE = "auto_mark"
    const val MESSENGER_MESSAGES = "messenger_message"
    const val SHOW_MESSAGE_TEXT = "messages_full_text"
    const val REVIEW_REPLIES = "review_comment"
    const val WALL_POSTS = "wall_post"
    const val WALL_COMMENTS = "wall_comment"
    const val GROUP_ANNOUNCEMENTS = "group_announcements"
    const val GROUP_HOMEWORK = "group_homework"
    const val DATING = "dating"
    const val SOCIAL_FOLLOWS = "social_follow"
    const val SUGGESTION_STATUS = "suggestion_status"
    const val DAY_SUMMARY = "day_summary"
    const val DAY_SUMMARY_TIME = "day_summary_time"
    const val WEEK_SUMMARY = "week_summary"
    const val WEEK_SUMMARY_DAY = "week_summary_day"
    const val WEEK_SUMMARY_TIME = "week_summary_time"
    const val QUIET_HOURS = "quiet_hours"
    const val QUIET_START = "quiet_start"
    const val QUIET_END = "quiet_end"
}

interface NotificationPreferencesRemoteDataSource {
    suspend fun fetch(): NotificationPreferencesDto

    suspend fun update(patch: JsonObject)
}

@Singleton
class RetrofitNotificationPreferencesRemoteDataSource @Inject constructor(
    private val api: NotificationPreferencesApi,
) : NotificationPreferencesRemoteDataSource {
    override suspend fun fetch(): NotificationPreferencesDto = api.preferences()

    override suspend fun update(patch: JsonObject) = api.update(patch)
}
