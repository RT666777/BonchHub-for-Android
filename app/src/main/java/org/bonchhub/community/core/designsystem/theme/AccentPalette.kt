package org.bonchhub.community.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class AccentColors(
    val accent: Color,
    val container: Color,
    val onContainer: Color,
)

@Immutable
data class AccentPalette(
    val blue: AccentColors,
    val indigo: AccentColors,
    val purple: AccentColors,
    val pink: AccentColors,
    val red: AccentColors,
    val orange: AccentColors,
    val green: AccentColors,
    val teal: AccentColors,
    val cyan: AccentColors,
) {
    val families: List<AccentColors> =
        listOf(blue, indigo, purple, pink, red, orange, green, teal, cyan)
}

internal val LightAccentPalette = AccentPalette(
    blue = AccentColors(Color(0xFF0056D0), Color(0xFFDAE2FF), Color(0xFF001847)),
    indigo = AccentColors(Color(0xFF592DFF), Color(0xFFE5DEFF), Color(0xFF190064)),
    purple = AccentColors(Color(0xFF9800D0), Color(0xFFF5DAFB), Color(0xFF320047)),
    pink = AccentColors(Color(0xFFB4007F), Color(0xFFFFD8E8), Color(0xFF3C0028)),
    red = AccentColors(Color(0xFFC00011), Color(0xFFFFDAD6), Color(0xFF410002)),
    orange = AccentColors(Color(0xFF994700), Color(0xFFFFDBC8), Color(0xFF321300)),
    green = AccentColors(Color(0xFF006E2F), Color(0xFFCCEACB), Color(0xFF002109)),
    teal = AccentColors(Color(0xFF006A60), Color(0xFFB6EEE3), Color(0xFF00201C)),
    cyan = AccentColors(Color(0xFF00677C), Color(0xFFB4EBFE), Color(0xFF001F27)),
)

internal val DarkAccentPalette = AccentPalette(
    blue = AccentColors(Color(0xFFB1C5FF), Color(0xFF0040A0), Color(0xFFDAE2FF)),
    indigo = AccentColors(Color(0xFFC8BFFF), Color(0xFF4100DB), Color(0xFFE5DEFF)),
    purple = AccentColors(Color(0xFFE7B5F8), Color(0xFF7400A0), Color(0xFFF5DAFB)),
    pink = AccentColors(Color(0xFFFFAFD6), Color(0xFF8A0060), Color(0xFFFFD8E8)),
    red = AccentColors(Color(0xFFFFB4AB), Color(0xFF93000A), Color(0xFFFFDAD6)),
    orange = AccentColors(Color(0xFFFFB68B), Color(0xFF753400), Color(0xFFFFDBC8)),
    green = AccentColors(Color(0xFF93D69B), Color(0xFF005321), Color(0xFFCCEACB)),
    teal = AccentColors(Color(0xFF58DAC9), Color(0xFF005048), Color(0xFFB6EEE3)),
    cyan = AccentColors(Color(0xFF40D7FC), Color(0xFF004E5E), Color(0xFFB4EBFE)),
)

val LocalAccentPalette = staticCompositionLocalOf { LightAccentPalette }
