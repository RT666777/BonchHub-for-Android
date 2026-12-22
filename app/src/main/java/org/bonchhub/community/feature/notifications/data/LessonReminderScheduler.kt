package org.bonchhub.community.feature.notifications.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.notifications.BonchNotifier
import org.bonchhub.community.core.notifications.NotificationPreferencesRepository
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.notifications.domain.ReminderPlan
import org.bonchhub.community.feature.schedule.domain.ScheduleRepository
import org.bonchhub.community.feature.tasks.data.TaskReminderScheduler
import org.bonchhub.community.feature.widgets.data.WidgetUpdateScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LessonReminderScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val schedule: ScheduleRepository,
    private val groups: UserPreferencesRepository,
    private val preferences: NotificationPreferencesRepository,
    private val notifier: BonchNotifier,
    private val watermark: ReminderWatermark,
    private val clock: AppClock,
    @IoDispatcher ioDispatcher: CoroutineDispatcher,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val mutex = Mutex()

    private val alarms: AlarmManager? get() = context.getSystemService(AlarmManager::class.java)

    fun reschedule() {
        scope.launch { mutex.withLock { runCatching { plan() } } }
    }

    fun onAlarm() {
        scope.launch {
            mutex.withLock {
                runCatching {
                    deliverDue()
                    plan()
                }
            }
        }
    }

    private suspend fun deliverDue() {
        val now = clock.now()
        val settings = preferences.current()
        val since = maxOf(
            watermark.lastDelivered() ?: LocalDateTime.MIN,
            now.minusMinutes(DUE_WINDOW_MINUTES),
        )

        val due = ReminderPlan.upcoming(
            now = since,
            lessons = cachedLessons(now),
            preferences = settings,
        ).filter { it.at <= now }

        due.forEach { reminder ->
            notifier.show(reminder.toPushMessage(context.resources), settings)
        }
        watermark.markDelivered(now)
    }

    private suspend fun plan() {
        val now = clock.now()
        val next = ReminderPlan.upcoming(
            now = now,
            lessons = cachedLessons(now),
            preferences = preferences.current(),
        ).firstOrNull()

        val manager = alarms ?: return
        val intent = alarmIntent()

        if (next == null) {
            manager.cancel(intent)
            return
        }

        manager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            next.at.atZone(UniversityZone).toInstant().toEpochMilli(),
            intent,
        )
    }

    private suspend fun cachedLessons(now: LocalDateTime) =
        groups.selectedGroup.first()?.let { group ->
            schedule.observeLessons(
                groupId = group.id,
                from = now.toLocalDate(),
                to = now.toLocalDate().plusDays(ReminderPlan.HORIZON_DAYS + 1),
            ).first()
        }.orEmpty()

    private fun alarmIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, ReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val REQUEST_CODE = 1

        const val DUE_WINDOW_MINUTES = 20L
    }
}

@dagger.hilt.android.AndroidEntryPoint
class ReminderReceiver : android.content.BroadcastReceiver() {
    @Inject
    lateinit var scheduler: LessonReminderScheduler

    override fun onReceive(context: Context, intent: Intent) {
        scheduler.onAlarm()
    }
}

@dagger.hilt.android.AndroidEntryPoint
class BootReceiver : android.content.BroadcastReceiver() {
    @Inject
    lateinit var scheduler: LessonReminderScheduler

    @Inject
    lateinit var widgets: WidgetUpdateScheduler

    @Inject
    lateinit var taskReminders: TaskReminderScheduler

    override fun onReceive(context: Context, intent: Intent) {
        scheduler.reschedule()
        widgets.refresh()
        taskReminders.reschedule()
    }
}
