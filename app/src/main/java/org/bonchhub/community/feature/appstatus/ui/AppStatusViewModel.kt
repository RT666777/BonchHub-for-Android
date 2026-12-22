package org.bonchhub.community.feature.appstatus.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.core.ui.LoadTrigger
import org.bonchhub.community.core.ui.ScreenLoader
import org.bonchhub.community.feature.appstatus.data.AppStatusRepository
import org.bonchhub.community.feature.appstatus.domain.AppStats
import org.bonchhub.community.feature.appstatus.domain.ServicesReport
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

private const val AGE_TICK_MS = 30_000L

@Immutable
data class AppStatusUiState(
    val services: ServicesReport? = null,
    val servicesStatus: LoadStatus = LoadStatus(),
    val stats: AppStats? = null,
    val statsStatus: LoadStatus = LoadStatus(),
    val checkedMinutesAgo: Long? = null,
) {
    val isRefreshing: Boolean
        get() = servicesStatus.isRefreshing || statsStatus.isRefreshing

    val checkedAt: Instant? get() = services?.checkedAt
}

@HiltViewModel
class AppStatusViewModel @Inject constructor(
    private val repository: AppStatusRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val servicesLoader = ScreenLoader(viewModelScope)
    private val statsLoader = ScreenLoader(viewModelScope)

    private val services = MutableStateFlow<ServicesReport?>(null)
    private val stats = MutableStateFlow<AppStats?>(null)

    private val ticker: Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(AGE_TICK_MS)
        }
    }

    val uiState: StateFlow<AppStatusUiState> = combine(
        services,
        servicesLoader.status,
        stats,
        statsLoader.status,
        ticker,
    ) { services, servicesStatus, stats, statsStatus, _ ->
        AppStatusUiState(
            services = services,
            servicesStatus = servicesStatus,
            stats = stats,
            statsStatus = statsStatus,
            checkedMinutesAgo = services?.checkedAt?.let { checkedAt ->
                Duration.between(checkedAt, clock.instant()).toMinutes().coerceAtLeast(0)
            },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppStatusUiState(),
    )

    init {
        loadServices(LoadTrigger.INITIAL)
        loadStats(LoadTrigger.INITIAL)
    }

    fun onRefresh() {
        loadServices(LoadTrigger.USER)
        loadStats(LoadTrigger.USER)
    }

    fun onRetryServices() = loadServices(LoadTrigger.INITIAL)

    fun onRetryStats() = loadStats(LoadTrigger.INITIAL)

    private fun loadServices(trigger: LoadTrigger) {
        servicesLoader.load(trigger, hasContent = services.value != null) {
            services.value = repository.fetchServices()
        }
    }

    private fun loadStats(trigger: LoadTrigger) {
        statsLoader.load(trigger, hasContent = stats.value != null) {
            stats.value = repository.fetchStats()
        }
    }
}
