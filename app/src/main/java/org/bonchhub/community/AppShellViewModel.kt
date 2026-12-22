package org.bonchhub.community

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.settings.AppSettings
import org.bonchhub.community.core.settings.AppSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppShellViewModel @Inject constructor(
    private val repository: AppSettingsRepository,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) : ViewModel() {
    val settings: StateFlow<AppSettings?> = repository.settings
        .stateIn(scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = null)

    fun onTabOrderChanged(order: List<String>) {
        applicationScope.launch { repository.setTabOrder(order) }
    }
}
