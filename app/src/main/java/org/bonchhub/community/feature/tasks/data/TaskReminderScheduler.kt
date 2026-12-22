package org.bonchhub.community.feature.tasks.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import org.bonchhub.community.R
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.notifications.BonchNotifier
import org.bonchhub.community.core.notifications.NotificationPreferences
import org.bonchhub.community.core.notifications.NotificationPreferencesRepository
import org.bonchhub.community.core.notifications.PushLinks
import org.bonchhub.community.core.notifications.PushMessage
import org.bonchhub.community.core.notifications.PushType
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.tasks.domain.TaskDueLabel
import org.bonchhub.community.feature.tasks.domain.TaskItem
import org.bonchhub.community.feature.tasks.domain.TaskReminderMoment
import org.bonchhub.community.feature.tasks.domain.TaskReminderPlan
import org.bonchhub.community.feature.tasks.ui.TaskText
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TaskReminderScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: TasksRepository,
    private val notifier: BonchNotifier,
    private val preferences: NotificationPreferencesRepository,
    private val dataStore: DataStore<Preferences>,
    private val clock: AppClock,
    @param:ApplicationScope private val scope: CoroutineScope,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) {
    private val mutex = Mutex()

    private val alarms: AlarmManager? get() = context.getSystemService(AlarmManager::class.java)

    fun reschedule() {
        scope.launch(io) { mutex.withLock { runCatching { plan() } } }
    }

    fun onAlarm(done: () -> Unit = {}) {
        scope.launch(io) {
            try {
                val asks = mutex.withLock { runCatching { needsServer(clock.instant()) }.getOrDefault(false) }
                if (asks && repository.isLive) withTimeoutOrNull(SYNC_BUDGET_MILLIS) { repository.refresh() }
                mutex.withLock {
                    runCatching {
                        deliverDue()
                        plan()
                    }
                }
            } finally {
                done()
            }
        }
    }

    fun prune(open: Set<String>) {
        notifier.activeTags()
            .filter { it.startsWith(TAG_PREFIX) && it.removePrefix(TAG_PREFIX) !in open }
            .forEach(notifier::cancel)
    }

    fun cancelAll() {
        alarms?.cancel(alarmIntent())
        notifier.activeTags().filter { it.startsWith(TAG_PREFIX) }.forEach(notifier::cancel)
    }

    fun dismiss(clientId: String) = notifier.cancel(TAG_PREFIX + clientId)

    private suspend fun owed(now: Instant): List<TaskReminderMoment> {
        val (tasks, snoozes) = repository.current()
        return TaskReminderPlan.due(tasks, snoozes, since(now), now)
    }

    private suspend fun needsServer(now: Instant): Boolean =
        owed(now).isNotEmpty() || TaskReminderPlan.carryCheckDue(repository.current().first, since(now), now)

    private suspend fun since(now: Instant): Instant = maxOf(lastDelivered() ?: Instant.MIN, now.minus(DueWindow))

    private suspend fun deliverDue() {
        val now = clock.instant()
        val owed = owed(now)
        if (owed.isNotEmpty()) {
            val settings = preferences.current()
            val byId = repository.current().first.associateBy(TaskItem::clientId)
            owed.forEach { moment -> byId[moment.clientId]?.let { show(it, settings, now) } }
        }
        markDelivered(now)
    }

    private suspend fun plan() {
        val (tasks, snoozes) = repository.current()
        val now = clock.instant()
        val next = TaskReminderPlan.next(tasks, snoozes, now)?.let { TaskReminderPlan.alarmAt(it, now) }
        val manager = alarms ?: return
        if (next == null) {
            manager.cancel(alarmIntent())
            return
        }
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toEpochMilli(), alarmIntent())
    }

    private fun show(task: TaskItem, settings: NotificationPreferences, now: Instant) {
        val resources = context.resources
        val body = listOfNotNull(
            task.lesson?.let { TaskText.lessonLine(resources, it) },
            TaskDueLabel.of(task, section = null, now = now)?.let { TaskText.due(resources, it) },
        ).joinToString(" · ")
        notifier.show(
            message = PushMessage(
                type = PushType.TASK_REMINDER,
                title = task.title,
                body = body.ifEmpty { resources.getString(R.string.tasks_reminder_notification_body) },
                collapseKey = TAG_PREFIX + task.clientId,
                links = listOf(PushLinks.task(task.clientId), PushLinks.MENU_TASKS),
            ),
            preferences = settings,
            actions = listOf(
                action(task.clientId, TaskActionReceiver.ACTION_COMPLETE, R.string.tasks_action_complete, R.drawable.ic_done_all),
                action(task.clientId, TaskActionReceiver.ACTION_SNOOZE, R.string.tasks_action_snooze, R.drawable.ic_schedule),
            ),
        )
    }

    private fun action(clientId: String, action: String, label: Int, icon: Int): NotificationCompat.Action {
        val intent = Intent(context, TaskActionReceiver::class.java)
            .setAction(action)
            .putExtra(TaskActionReceiver.EXTRA_CLIENT_ID, clientId)
        val pending = PendingIntent.getBroadcast(
            context,
            (action + clientId).hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Action.Builder(icon, context.getString(label), pending).build()
    }

    private fun alarmIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, TaskReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private suspend fun lastDelivered(): Instant? =
        dataStore.data.first()[LAST_DELIVERED]?.let { runCatching { Instant.parse(it) }.getOrNull() }

    private suspend fun markDelivered(at: Instant) {
        dataStore.edit { it[LAST_DELIVERED] = at.toString() }
    }

    companion object {
        const val TAG_PREFIX = "task-"

        private const val REQUEST_CODE = 2

        private const val SYNC_BUDGET_MILLIS = 6_000L

        private val DueWindow: Duration = Duration.ofMinutes(20)

        private val LAST_DELIVERED = stringPreferencesKey("task_reminder_last_delivered")
    }
}

@AndroidEntryPoint
class TaskReminderReceiver : BroadcastReceiver() {
    @Inject
    lateinit var scheduler: TaskReminderScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        scheduler.onAlarm { pending.finish() }
    }
}

@AndroidEntryPoint
class TaskActionReceiver : BroadcastReceiver() {
    @Inject
    lateinit var repository: TasksRepository

    @Inject
    lateinit var scheduler: TaskReminderScheduler

    @Inject
    lateinit var clock: AppClock

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val clientId = intent.getStringExtra(EXTRA_CLIENT_ID) ?: return
        val pending = goAsync()
        scheduler.dismiss(clientId)
        scope.launch {
            try {
                when (intent.action) {
                    ACTION_COMPLETE -> {
                        repository.setCompleted(clientId, true)
                        withTimeoutOrNull(FLUSH_BUDGET_MILLIS) { repository.flushAndWait() }
                    }
                    ACTION_SNOOZE -> repository.snooze(clientId, clock.instant().plus(SnoozeFor))
                }
                scheduler.reschedule()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_COMPLETE = "org.bonchhub.community.tasks.COMPLETE"
        const val ACTION_SNOOZE = "org.bonchhub.community.tasks.SNOOZE"
        const val EXTRA_CLIENT_ID = "clientId"
        private const val FLUSH_BUDGET_MILLIS = 8_000L
        private val SnoozeFor: Duration = Duration.ofHours(1)
    }
}
