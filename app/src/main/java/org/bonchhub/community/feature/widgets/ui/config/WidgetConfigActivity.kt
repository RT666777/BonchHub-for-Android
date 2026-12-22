package org.bonchhub.community.feature.widgets.ui.config

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.core.designsystem.theme.BonchHubTheme
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.applySystemBarStyle
import org.bonchhub.community.core.ui.holdDrawingUntil
import org.bonchhub.community.core.ui.isDark
import org.bonchhub.community.core.ui.rememberBonchHaptics
import org.bonchhub.community.core.ui.withAppLocale
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class WidgetConfigActivity : ComponentActivity() {
    private val viewModel: WidgetConfigViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.withAppLocale())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        if (viewModel.kind == null) {
            setResult(RESULT_CANCELED)
            finish()
            return
        }
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, viewModel.appWidgetId))
        findViewById<View>(android.R.id.content).holdDrawingUntil { viewModel.uiState.value != null }

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val current = state ?: return@setContent
            val darkTheme = current.snapshot.theme.isDark()
            val darkWallpaper = current.wallpaperIsDark ?: true
            DisposableEffect(darkTheme, darkWallpaper) {
                applySystemBarStyle(darkBehindStatusBar = darkWallpaper, darkBehindNavigationBar = darkTheme)
                onDispose {}
            }

            BonchHubTheme(darkTheme = darkTheme) {
                CompositionLocalProvider(LocalHaptics provides rememberBonchHaptics(current.hapticsEnabled)) {
                    WidgetConfigScreen(
                        state = current,
                        onUpdate = viewModel::update,
                        onDone = ::finish,
                    )
                }
            }
        }
    }
}

fun widgetConfigIntent(context: Context, appWidgetId: Int): Intent =
    Intent(context, WidgetConfigActivity::class.java)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
