package org.bonchhub.community.feature.widgets.domain

import org.bonchhub.community.core.settings.ThemeChoice

enum class WidgetBackground {
    SOLID,

    TRANSLUCENT,

    TRANSPARENT,
}

const val TRANSLUCENT_CARD_ALPHA = 0.78f

val WidgetBackground.cardAlpha: Float
    get() = when (this) {
        WidgetBackground.SOLID -> 1f
        WidgetBackground.TRANSLUCENT -> TRANSLUCENT_CARD_ALPHA
        WidgetBackground.TRANSPARENT -> 0f
    }

enum class WallpaperTone { LIGHT, DARK }

fun widgetUsesDarkScheme(
    background: WidgetBackground,
    widgetTheme: WidgetTheme,
    theme: ThemeChoice,
    systemIsNight: Boolean,
    wallpaper: WallpaperTone?,
): Boolean {
    when (widgetTheme) {
        WidgetTheme.LIGHT -> return false
        WidgetTheme.DARK -> return true
        WidgetTheme.APP -> Unit
    }
    if (background == WidgetBackground.TRANSPARENT && wallpaper != null) {
        return wallpaper == WallpaperTone.DARK
    }
    return when (theme) {
        ThemeChoice.LIGHT -> false
        ThemeChoice.DARK -> true
        ThemeChoice.SYSTEM -> systemIsNight
    }
}

internal fun widgetBackgroundOf(stored: String?): WidgetBackground =
    WidgetBackground.entries.firstOrNull { it.name == stored } ?: WidgetBackground.SOLID

fun WidgetConfig.readsWallpaper(): Boolean =
    background == WidgetBackground.TRANSPARENT && theme == WidgetTheme.APP
