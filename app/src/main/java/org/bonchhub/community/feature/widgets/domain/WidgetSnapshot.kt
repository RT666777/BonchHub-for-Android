package org.bonchhub.community.feature.widgets.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.settings.ThemeChoice
import org.bonchhub.community.feature.schedule.ui.LessonAttendanceBadge
import java.time.LocalDateTime

@Immutable
data class WidgetSnapshot(
    val groupName: String?,
    val plan: WidgetDayPlan,
    val weekCached: Boolean,
    val attendance: Map<String, LessonAttendanceBadge>,
    val theme: ThemeChoice,
    val config: WidgetConfig,
    val wallpaper: WallpaperTone?,
    val now: LocalDateTime,
) {
    val hasGroup: Boolean get() = groupName != null

    val shownAttendance: Map<String, LessonAttendanceBadge>
        get() = if (config.showAttendance) attendance else emptyMap()
}
