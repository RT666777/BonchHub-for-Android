package org.bonchhub.community.core.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import org.bonchhub.community.core.settings.ThemeChoice
import java.util.Locale

val AppLocale: Locale = Locale.forLanguageTag("ru-RU")

fun Context.withAppLocale(): Context {
    val configuration = Configuration(resources.configuration)
    configuration.setLocale(AppLocale)
    return createConfigurationContext(configuration)
}

fun View.holdDrawingUntil(ready: () -> Boolean) {
    viewTreeObserver.addOnPreDrawListener(
        object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!ready()) return false
                viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        },
    )
}

@Composable
fun ThemeChoice.isDark(): Boolean = when (this) {
    ThemeChoice.SYSTEM -> isSystemInDarkTheme()
    ThemeChoice.LIGHT -> false
    ThemeChoice.DARK -> true
}

fun ComponentActivity.applySystemBarStyle(darkBehindStatusBar: Boolean, darkBehindNavigationBar: Boolean) {
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkBehindStatusBar },
        navigationBarStyle = SystemBarStyle.auto(NavigationBarLightScrim, NavigationBarDarkScrim) {
            darkBehindNavigationBar
        },
    )
}

private val NavigationBarLightScrim = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val NavigationBarDarkScrim = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
