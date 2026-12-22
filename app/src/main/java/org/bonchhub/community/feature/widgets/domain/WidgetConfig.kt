package org.bonchhub.community.feature.widgets.domain

import androidx.compose.runtime.Immutable

enum class WidgetKind { NEXT_LESSON, TODAY }

enum class WidgetTheme { APP, LIGHT, DARK }

@Immutable
data class WidgetConfig(
    val background: WidgetBackground = WidgetBackground.SOLID,
    val theme: WidgetTheme = WidgetTheme.APP,
    val showTeacher: Boolean = true,
    val showAttendance: Boolean = true,
    val showCountdown: Boolean = true,
    val showFollowing: Boolean = true,
    val showEnded: Boolean = true,
    val compactRows: Boolean = false,
)
