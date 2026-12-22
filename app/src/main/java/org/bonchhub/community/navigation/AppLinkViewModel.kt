package org.bonchhub.community.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class AppLinkViewModel @Inject constructor(
    accounts: AccountRepository,
) : ViewModel() {
    val isSignedIn: StateFlow<Boolean?> = accounts.isLinked
        .stateIn(scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = null)

    var awaitingSignIn: AppLink.InTab? by mutableStateOf(null)
}
