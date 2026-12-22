package org.bonchhub.community.feature.widgets.ui.config

import android.appwidget.AppWidgetManager
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.settings.AppSettingsRepository
import org.bonchhub.community.feature.widgets.data.PlacedWidgets
import org.bonchhub.community.feature.widgets.data.WallpaperToneReader
import org.bonchhub.community.feature.widgets.data.WidgetPreferencesRepository
import org.bonchhub.community.feature.widgets.data.WidgetScheduleLoader
import org.bonchhub.community.feature.widgets.data.WidgetUpdateScheduler
import org.bonchhub.community.feature.widgets.domain.WallpaperTone
import org.bonchhub.community.feature.widgets.domain.WidgetConfig
import org.bonchhub.community.feature.widgets.domain.WidgetKind
import org.bonchhub.community.feature.widgets.domain.WidgetSnapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class WidgetConfigUiState(
    val kind: WidgetKind,
    val snapshot: WidgetSnapshot,
    val previewSize: DpSize,
    val hapticsEnabled: Boolean,
    val wallpaperIsDark: Boolean?,
) {
    val config: WidgetConfig get() = snapshot.config
}

@HiltViewModel
class WidgetConfigViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    placedWidgets: PlacedWidgets,
    loader: WidgetScheduleLoader,
    settings: AppSettingsRepository,
    wallpaper: WallpaperToneReader,
    private val preferences: WidgetPreferencesRepository,
    private val scheduler: WidgetUpdateScheduler,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
    @param:IoDispatcher ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    val appWidgetId: Int =
        savedStateHandle[AppWidgetManager.EXTRA_APPWIDGET_ID] ?: AppWidgetManager.INVALID_APPWIDGET_ID

    val kind: WidgetKind? = placedWidgets.kindOf(appWidgetId)

    private val previewSize: DpSize? = placedWidgets.sizeOf(appWidgetId)

    val uiState: StateFlow<WidgetConfigUiState?> = (
        kind?.let { kind ->
            combine(
                loader.observe(appWidgetId),
                settings.settings,
                flow { emit(wallpaper.read()) }.flowOn(ioDispatcher),
            ) { snapshot, appSettings, tone ->
                WidgetConfigUiState(
                    kind = kind,
                    snapshot = snapshot,
                    previewSize = previewSize ?: kind.defaultPreviewSize,
                    hapticsEnabled = appSettings.hapticsEnabled,
                    wallpaperIsDark = tone?.let { it == WallpaperTone.DARK },
                )
            }
        } ?: emptyFlow()
        ).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun update(transform: (WidgetConfig) -> WidgetConfig) {
        applicationScope.launch {
            preferences.updateConfig(appWidgetId, transform)
            scheduler.refresh()
        }
    }
}

private val WidgetKind.defaultPreviewSize: DpSize
    get() = when (this) {
        WidgetKind.NEXT_LESSON -> DpSize(340.dp, 180.dp)
        WidgetKind.TODAY -> DpSize(340.dp, 260.dp)
    }
