package org.bonchhub.community.feature.widgets.data

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.bonchhub.community.feature.widgets.domain.WidgetKind
import org.bonchhub.community.feature.widgets.ui.NextLessonWidgetReceiver
import org.bonchhub.community.feature.widgets.ui.TodayScheduleWidgetReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Immutable
data class PlacedWidget(val appWidgetId: Int, val kind: WidgetKind)

@Singleton
class PlacedWidgets @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val manager: AppWidgetManager get() = AppWidgetManager.getInstance(context)

    fun list(): List<PlacedWidget> = WidgetKind.entries.flatMap { kind ->
        manager.getAppWidgetIds(kind.provider()).map { PlacedWidget(it, kind) }
    }

    fun kindOf(appWidgetId: Int): WidgetKind? {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return null
        val provider = runCatching { manager.getAppWidgetInfo(appWidgetId)?.provider }.getOrNull()
            ?: return null
        return WidgetKind.entries.firstOrNull { it.provider() == provider }
    }

    fun sizeOf(appWidgetId: Int): DpSize? {
        val options = runCatching { manager.getAppWidgetOptions(appWidgetId) }.getOrNull() ?: return null
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        return if (width > 0 && height > 0) DpSize(width.dp, height.dp) else null
    }

    val canRequestPin: Boolean
        get() = runCatching { manager.isRequestPinAppWidgetSupported }.getOrDefault(false)

    fun requestPin(kind: WidgetKind): Boolean =
        runCatching { manager.requestPinAppWidget(kind.provider(), null, null) }.getOrDefault(false)

    private fun WidgetKind.provider(): ComponentName = ComponentName(
        context,
        when (this) {
            WidgetKind.NEXT_LESSON -> NextLessonWidgetReceiver::class.java
            WidgetKind.TODAY -> TodayScheduleWidgetReceiver::class.java
        },
    )
}
