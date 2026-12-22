package org.bonchhub.community.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

@Composable
fun BonchHubTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalLessonPalette provides if (darkTheme) DarkLessonPalette else LightLessonPalette,
        LocalAccentPalette provides if (darkTheme) DarkAccentPalette else LightAccentPalette,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
            typography = BonchTypography,
            content = content,
        )
    }
}
