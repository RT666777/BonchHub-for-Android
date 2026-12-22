package org.bonchhub.community.core.notifications

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.bonchhub.community.MainActivity
import org.bonchhub.community.R
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.UniversityZone
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.absoluteValue

@Singleton
class BonchNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val clock: AppClock,
) {
    val isPermitted: Boolean
        get() = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED

    fun show(
        message: PushMessage,
        preferences: NotificationPreferences,
        actions: List<NotificationCompat.Action> = emptyList(),
    ) {
        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        if (!message.type.isAllowedBy(preferences)) return

        val quiet = preferences.isQuietAt(clock.instant().atZone(UniversityZone).toLocalTime())

        val notification = NotificationCompat.Builder(context, message.type.channel.id)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(message.title.ifEmpty { context.getString(R.string.app_name) })
            .setContentText(message.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.body))
            .setContentIntent(openAppIntent(message.links))
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .apply { actions.forEach(::addAction) }
            .apply {
                if (quiet) {
                    setSilent(true)
                    priority = NotificationCompat.PRIORITY_LOW
                }
            }
            .build()

        NotificationManagerCompat.from(context).notify(
            message.collapseKey ?: message.type.wireName,
            notificationId(message),
            notification,
        )
    }

    fun cancel(tag: String) {
        NotificationManagerCompat.from(context).cancel(tag, 0)
    }

    fun activeTags(): List<String> =
        context.getSystemService(android.app.NotificationManager::class.java)
            ?.activeNotifications
            ?.mapNotNull { it.tag }
            .orEmpty()

    private fun notificationId(message: PushMessage): Int =
        if (message.collapseKey != null) 0 else (message.title + message.body).hashCode().absoluteValue

    private fun openAppIntent(links: List<String>): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_LINKS, links.toTypedArray())
        }
        return PendingIntent.getActivity(
            context,
            links.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val EXTRA_LINKS = "org.bonchhub.community.push.links"
    }
}
