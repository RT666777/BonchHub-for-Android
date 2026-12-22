package org.bonchhub.community.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

enum class AppGate { UNDECIDED, NEEDS_GROUP, READY }

@HiltViewModel
class AppGateViewModel @Inject constructor(
    userPreferences: UserPreferencesRepository,
) : ViewModel() {
    val gate: StateFlow<AppGate> = userPreferences.selectedGroup
        .map { group -> if (group == null) AppGate.NEEDS_GROUP else AppGate.READY }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = AppGate.UNDECIDED,
        )
}
