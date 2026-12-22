package org.bonchhub.community.feature.widgets.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.core.time.startOfStudyWeek
import org.bonchhub.community.feature.widgets.domain.nextWidgetRefresh
import org.bonchhub.community.feature.widgets.domain.widgetNeedsOpenAttendance
import org.bonchhub.community.feature.widgets.ui.NextLessonWidget
import org.bonchhub.community.feature.widgets.ui.TodayScheduleWidget
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WidgetUpdateScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val loader: WidgetScheduleLoader,
    private val sync: WidgetScheduleSync,
    private val preferences: WidgetPreferencesRepository,
    @IoDispatcher ioDispatcher: CoroutineDispatcher,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val mutex = Mutex()

    private val alarms: AlarmManager? get() = context.getSystemService(AlarmManager::class.java)

    fun refresh(fetch: Boolean = false) {
        scope.launch { mutex.withLock { runCatching { run(fetch) } } }
    }

    fun onAlarm() {
        scope.launch { mutex.withLock { runCatching { run(fetch = true) } } }
    }

    fun forget(appWidgetIds: IntArray) {
        scope.launch {
            mutex.withLock {
                runCatching {
                    preferences.forget(appWidgetIds)
                    run(fetch = false)
                }
            }
        }
    }

    fun restore(oldIds: IntArray, newIds: IntArray) {
        scope.launch {
            mutex.withLock {
                runCatching {
                    preferences.move(oldIds, newIds)
                    run(fetch = false)
                }
            }
        }
    }

    private suspend fun run(fetch: Boolean) {
        val placed = placedWidgetIds()
        if (placed.isEmpty()) {
            alarms?.cancel(alarmIntent())
            return
        }
        if (fetch) {
            val current = loader.current()
            val week = current.plan.date.startOfStudyWeek()
            sync.refreshIfStale(week)
            if (placed.any { preferences.currentConfig(it).showAttendance }) {
                sync.refreshAttendanceIfStale(
                    weekStart = week,
                    includeOpenButton = widgetNeedsOpenAttendance(current.now, current.plan),
                )
            }
        }

        NextLessonWidget().updateAll(context)
        TodayScheduleWidget().updateAll(context)

        val snapshot = loader.current()
        alarms?.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            nextWidgetRefresh(snapshot.now, snapshot.plan)
                .atZone(UniversityZone)
                .toInstant()
                .toEpochMilli(),
            alarmIntent(),
        )
    }

    private suspend fun placedWidgetIds(): List<Int> {
        val manager = GlanceAppWidgetManager(context)
        return WIDGETS.flatMap { manager.getGlanceIds(it) }.map(manager::getAppWidgetId)
    }

    private fun alarmIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, WidgetRefreshReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val REQUEST_CODE = 2

        val WIDGETS: List<Class<out GlanceAppWidget>> =
            listOf(NextLessonWidget::class.java, TodayScheduleWidget::class.java)
    }
}

@AndroidEntryPoint
class WidgetRefreshReceiver : BroadcastReceiver() {
    @Inject
    lateinit var scheduler: WidgetUpdateScheduler

    override fun onReceive(context: Context, intent: Intent) {
        scheduler.onAlarm()
    }
}
