package org.bonchhub.community.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.annotation.StringRes
import androidx.core.app.NotificationManagerCompat
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.R

enum class BonchNotificationChannel(
    val id: String,
    @param:StringRes val titleRes: Int,
    @param:StringRes val descriptionRes: Int,
    val importance: Int,
) {
    LESSONS(
        id = "lessons",
        titleRes = R.string.notifications_channel_lessons,
        descriptionRes = R.string.notifications_channel_lessons_description,
        importance = NotificationManager.IMPORTANCE_HIGH,
    ),
    TASKS(
        id = "tasks",
        titleRes = R.string.notifications_channel_tasks,
        descriptionRes = R.string.notifications_channel_tasks_description,
        importance = NotificationManager.IMPORTANCE_HIGH,
    ),
    SCHEDULE_CHANGES(
        id = "schedule_changes",
        titleRes = R.string.notifications_channel_schedule_changes,
        descriptionRes = R.string.notifications_channel_schedule_changes_description,
        importance = NotificationManager.IMPORTANCE_DEFAULT,
    ),
    CABINET_MESSAGES(
        id = "cabinet_messages",
        titleRes = R.string.notifications_channel_cabinet_messages,
        descriptionRes = R.string.notifications_channel_cabinet_messages_description,
        importance = NotificationManager.IMPORTANCE_HIGH,
    ),
    GRADES(
        id = "grades",
        titleRes = R.string.notifications_channel_grades,
        descriptionRes = R.string.notifications_channel_grades_description,
        importance = NotificationManager.IMPORTANCE_DEFAULT,
    ),
    ATTESTATIONS(
        id = "attestations",
        titleRes = R.string.notifications_channel_attestations,
        descriptionRes = R.string.notifications_channel_attestations_description,
        importance = NotificationManager.IMPORTANCE_DEFAULT,
    ),
    GROUP_FILES(
        id = "group_files",
        titleRes = R.string.notifications_channel_group_files,
        descriptionRes = R.string.notifications_channel_group_files_description,
        importance = NotificationManager.IMPORTANCE_LOW,
    ),
    CABINET_EVENTS(
        id = "cabinet_events",
        titleRes = R.string.notifications_channel_cabinet_events,
        descriptionRes = R.string.notifications_channel_cabinet_events_description,
        importance = NotificationManager.IMPORTANCE_DEFAULT,
    ),
    AUTO_ATTENDANCE(
        id = "auto_attendance",
        titleRes = R.string.notifications_channel_auto_attendance,
        descriptionRes = R.string.notifications_channel_auto_attendance_description,
        importance = NotificationManager.IMPORTANCE_LOW,
    ),
    MESSENGER(
        id = "messenger",
        titleRes = R.string.notifications_channel_messenger,
        descriptionRes = R.string.notifications_channel_messenger_description,
        importance = NotificationManager.IMPORTANCE_HIGH,
    ),
    REVIEWS(
        id = "reviews",
        titleRes = R.string.notifications_channel_reviews,
        descriptionRes = R.string.notifications_channel_reviews_description,
        importance = NotificationManager.IMPORTANCE_DEFAULT,
    ),
    WALL(
        id = "wall",
        titleRes = R.string.notifications_channel_wall,
        descriptionRes = R.string.notifications_channel_wall_description,
        importance = NotificationManager.IMPORTANCE_DEFAULT,
    ),
    GROUP(
        id = "group_board",
        titleRes = R.string.notifications_channel_group,
        descriptionRes = R.string.notifications_channel_group_description,
        importance = NotificationManager.IMPORTANCE_DEFAULT,
    ),
    DATING(
        id = "dating",
        titleRes = R.string.notifications_channel_dating,
        descriptionRes = R.string.notifications_channel_dating_description,
        importance = NotificationManager.IMPORTANCE_DEFAULT,
    ),
    FRIENDS(
        id = "friends",
        titleRes = R.string.notifications_channel_friends,
        descriptionRes = R.string.notifications_channel_friends_description,
        importance = NotificationManager.IMPORTANCE_DEFAULT,
    ),
    SUMMARIES(
        id = "summaries",
        titleRes = R.string.notifications_channel_summaries,
        descriptionRes = R.string.notifications_channel_summaries_description,
        importance = NotificationManager.IMPORTANCE_LOW,
    ),

    SUGGESTIONS(
        id = "suggestions",
        titleRes = R.string.notifications_channel_suggestions,
        descriptionRes = R.string.notifications_channel_suggestions_description,
        importance = NotificationManager.IMPORTANCE_DEFAULT,
    ),

    ANNOUNCEMENTS(
        id = "announcements",
        titleRes = R.string.notifications_channel_announcements,
        descriptionRes = R.string.notifications_channel_announcements_description,
        importance = NotificationManager.IMPORTANCE_DEFAULT,
    ),
    ;

    val isAvailable: Boolean
        get() = this != DATING || BuildConfig.DATING_ENABLED

    companion object {
        fun registerAll(context: Context) {
            val manager = NotificationManagerCompat.from(context)
            entries.filterNot { it.isAvailable }.forEach { manager.deleteNotificationChannel(it.id) }
            entries.filter { it.isAvailable }.forEach { channel ->
                manager.createNotificationChannel(
                    NotificationChannel(
                        channel.id,
                        context.getString(channel.titleRes),
                        channel.importance,
                    ).apply {
                        description = context.getString(channel.descriptionRes)
                    },
                )
            }
        }
    }
}
