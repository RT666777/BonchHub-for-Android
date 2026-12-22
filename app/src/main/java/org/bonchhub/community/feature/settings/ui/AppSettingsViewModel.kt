package org.bonchhub.community.feature.settings.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.lkdirect.LkAccess
import org.bonchhub.community.core.lkdirect.LkAccessState
import org.bonchhub.community.core.settings.AppSettings
import org.bonchhub.community.core.settings.AppSettingsRepository
import org.bonchhub.community.core.settings.ThemeChoice
import org.bonchhub.community.feature.settings.data.AppIconRepository
import org.bonchhub.community.feature.settings.domain.AppIcon
import org.bonchhub.community.feature.widgets.data.PlacedWidget
import org.bonchhub.community.feature.widgets.data.PlacedWidgets
import org.bonchhub.community.feature.widgets.data.WidgetPreferencesRepository
import org.bonchhub.community.feature.widgets.domain.WidgetConfig
import org.bonchhub.community.feature.widgets.domain.WidgetKind
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class PlacedWidgetRow(val widget: PlacedWidget, val config: WidgetConfig)

@Immutable
data class LkPasswordCheck(
    val isVerifying: Boolean = false,
    val failure: Throwable? = null,
)

@Immutable
data class AppSettingsUiState(
    val settings: AppSettings = AppSettings(),
    val appIcon: AppIcon = AppIcon.Default,
    val widgets: List<PlacedWidgetRow> = emptyList(),
    val canAddWidgets: Boolean = false,
    val lkDirect: LkAccessState? = null,
    val lkPasswordCheck: LkPasswordCheck = LkPasswordCheck(),
)

sealed interface AppSettingsEvent {
    data object LkPasswordSaved : AppSettingsEvent
}

@HiltViewModel
class AppSettingsViewModel @Inject constructor(
    private val settings: AppSettingsRepository,
    private val appIcons: AppIconRepository,
    private val widgetPreferences: WidgetPreferencesRepository,
    private val placedWidgets: PlacedWidgets,
    private val lkAccess: LkAccess,
    accounts: AccountRepository,
) : ViewModel() {
    private val lkPasswordCheck = MutableStateFlow(LkPasswordCheck())

    private val eventChannel = Channel<AppSettingsEvent>(Channel.BUFFERED)
    val events: Flow<AppSettingsEvent> = eventChannel.receiveAsFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val lkDirect: Flow<LkAccessState?> = accounts.isLinked.flatMapLatest { linked ->
        if (linked && !BuildConfig.USE_MOCK_DATA) lkAccess.state else flowOf(null)
    }

    private val placed = MutableStateFlow(emptyList<PlacedWidget>())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val widgetRows: Flow<List<PlacedWidgetRow>> = placed.flatMapLatest { widgets ->
        if (widgets.isEmpty()) {
            flowOf(emptyList())
        } else {
            combine(
                widgets.map { widget ->
                    widgetPreferences.config(widget.appWidgetId).map { PlacedWidgetRow(widget, it) }
                },
            ) { it.toList() }
        }
    }

    val uiState: StateFlow<AppSettingsUiState> =
        combine(
            combine(settings.settings, appIcons.selected, widgetRows, ::PageBasics),
            lkDirect,
            lkPasswordCheck,
        ) { basics, lk, check ->
            AppSettingsUiState(
                settings = basics.settings,
                appIcon = basics.icon,
                widgets = basics.widgets,
                canAddWidgets = placedWidgets.canRequestPin,
                lkDirect = lk,
                lkPasswordCheck = check,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = AppSettingsUiState(),
        )

    fun onThemeSelected(theme: ThemeChoice) {
        viewModelScope.launch { settings.setTheme(theme) }
    }

    fun onHapticsChanged(enabled: Boolean) {
        viewModelScope.launch { settings.setHapticsEnabled(enabled) }
    }

    fun onSnowChanged(enabled: Boolean) {
        viewModelScope.launch { settings.setSnowEnabled(enabled) }
    }

    fun onAppIconSelected(icon: AppIcon) {
        viewModelScope.launch { appIcons.select(icon) }
    }

    fun onWidgetsMayHaveChanged() {
        placed.value = placedWidgets.list()
    }

    fun onAddWidget(kind: WidgetKind) {
        placedWidgets.requestPin(kind)
    }

    fun onLkPrefersPhoneChanged(enabled: Boolean) {
        viewModelScope.launch { lkAccess.setPrefersPhone(enabled) }
    }

    fun onLkPasswordSheetOpened() {
        lkPasswordCheck.value = LkPasswordCheck()
    }

    fun onLkPasswordSubmitted(login: String, password: String, enablePhoneFirst: Boolean) {
        if (lkPasswordCheck.value.isVerifying) return
        viewModelScope.launch {
            lkPasswordCheck.value = LkPasswordCheck(isVerifying = true)
            try {
                lkAccess.verifyAndSave(login, password)
                if (enablePhoneFirst) lkAccess.setPrefersPhone(true)
                lkPasswordCheck.value = LkPasswordCheck()
                eventChannel.send(AppSettingsEvent.LkPasswordSaved)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                lkPasswordCheck.value = LkPasswordCheck(failure = failure)
            }
        }
    }

    private class PageBasics(
        val settings: AppSettings,
        val icon: AppIcon,
        val widgets: List<PlacedWidgetRow>,
    )

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
