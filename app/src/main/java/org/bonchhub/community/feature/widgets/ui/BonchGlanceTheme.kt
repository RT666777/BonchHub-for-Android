package org.bonchhub.community.feature.widgets.ui

import android.content.res.Configuration
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.material3.ColorProviders
import org.bonchhub.community.core.designsystem.theme.AccentPalette
import org.bonchhub.community.core.designsystem.theme.DarkAccentPalette
import org.bonchhub.community.core.designsystem.theme.DarkColorScheme
import org.bonchhub.community.core.designsystem.theme.DarkLessonPalette
import org.bonchhub.community.core.designsystem.theme.LessonPalette
import org.bonchhub.community.core.designsystem.theme.LightLessonPalette
import org.bonchhub.community.core.designsystem.theme.LightAccentPalette
import org.bonchhub.community.core.designsystem.theme.LightColorScheme
import org.bonchhub.community.core.settings.ThemeChoice
import org.bonchhub.community.feature.widgets.domain.WallpaperTone
import org.bonchhub.community.feature.widgets.domain.WidgetBackground
import org.bonchhub.community.feature.widgets.domain.WidgetConfig
import org.bonchhub.community.feature.widgets.domain.widgetUsesDarkScheme

@Composable
fun BonchGlanceTheme(
    theme: ThemeChoice,
    config: WidgetConfig,
    wallpaper: WallpaperTone?,
    content: @Composable () -> Unit,
) {
    val background = config.background
    val dark = widgetUsesDarkScheme(
        background = background,
        widgetTheme = config.theme,
        theme = theme,
        systemIsNight = LocalContext.current.isNightMode(),
        wallpaper = wallpaper,
    )
    val scheme = if (dark) DarkColorScheme else LightColorScheme
    CompositionLocalProvider(
        LocalWidgetColorScheme provides scheme,
        LocalWidgetAccents provides if (dark) DarkAccentPalette else LightAccentPalette,
        LocalWidgetLessonPalette provides if (dark) DarkLessonPalette else LightLessonPalette,
        LocalWidgetBackground provides background,
    ) {
        GlanceTheme(colors = ColorProviders(light = scheme, dark = scheme), content = content)
    }
}

val LocalWidgetColorScheme = staticCompositionLocalOf<ColorScheme> { LightColorScheme }

val LocalWidgetAccents = staticCompositionLocalOf<AccentPalette> { LightAccentPalette }

val LocalWidgetLessonPalette = staticCompositionLocalOf<LessonPalette> { LightLessonPalette }

val LocalWidgetBackground = staticCompositionLocalOf { WidgetBackground.SOLID }

private fun android.content.Context.isNightMode(): Boolean =
    resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
        Configuration.UI_MODE_NIGHT_YES
