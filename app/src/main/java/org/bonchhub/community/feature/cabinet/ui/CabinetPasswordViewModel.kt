package org.bonchhub.community.feature.cabinet.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.feature.cabinet.data.CabinetPassword
import org.bonchhub.community.feature.cabinet.domain.CabinetPasswordState
import org.bonchhub.community.feature.settings.ui.LkPasswordCheck
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class CabinetPasswordUiState(
    val password: CabinetPasswordState = CabinetPasswordState(),
    val check: LkPasswordCheck = LkPasswordCheck(),
)

@HiltViewModel
class CabinetPasswordViewModel @Inject constructor(
    private val password: CabinetPassword,
) : ViewModel() {
    private val check = MutableStateFlow(LkPasswordCheck())
    private val savedChannel = Channel<Unit>(Channel.BUFFERED)

    val saved: Flow<Unit> = savedChannel.receiveAsFlow()

    val uiState: StateFlow<CabinetPasswordUiState> = combine(password.state, check) { password, check ->
        CabinetPasswordUiState(password = password, check = check)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CabinetPasswordUiState())

    fun onSheetOpened() {
        if (!check.value.isVerifying) check.value = LkPasswordCheck()
    }

    fun onSubmitted(login: String, secret: String) {
        if (check.value.isVerifying) return
        check.value = LkPasswordCheck(isVerifying = true)
        viewModelScope.launch {
            try {
                password.save(login, secret)
                check.value = LkPasswordCheck()
                savedChannel.send(Unit)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                check.value = LkPasswordCheck(failure = failure)
            }
        }
    }
}
