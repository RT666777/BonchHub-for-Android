package org.bonchhub.community.feature.notifications.data

import android.content.res.Resources
import org.bonchhub.community.R
import org.bonchhub.community.core.notifications.PushLinks
import org.bonchhub.community.core.notifications.PushMessage
import org.bonchhub.community.core.notifications.PushType
import org.bonchhub.community.feature.notifications.domain.PlannedReminder
import java.time.format.DateTimeFormatter

private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

fun PlannedReminder.toPushMessage(resources: Resources): PushMessage = when (this) {
    is PlannedReminder.Lesson -> PushMessage(
        type = type,
        title = subject,
        body = listOfNotNull(
            resources.getString(R.string.notifications_reminder_starts_at, startTime.format(TIME)),
            room,
        ).joinToString(" · "),
        collapseKey = null,
        links = listOf(PushLinks.SCHEDULE),
    )

    is PlannedReminder.Summary -> PushMessage(
        type = type,
        title = resources.getString(
            if (type == PushType.WEEK_SUMMARY) {
                R.string.notifications_week_summary_title
            } else {
                R.string.notifications_day_summary_title
            },
        ),
        body = listOf(
            resources.getQuantityString(
                R.plurals.notifications_summary_count,
                lessonCount,
                lessonCount,
            ),
            firstStart?.let {
                resources.getString(R.string.notifications_summary_first_at, firstSubject, it.format(TIME))
            } ?: firstSubject,
        ).joinToString(" · "),
        collapseKey = type.wireName,
        links = listOf(PushLinks.scheduleDay(firstDate)),
    )
}
