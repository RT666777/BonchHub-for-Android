package org.bonchhub.community.feature.academicinfo.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.ui.AccountSection
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.core.ui.toLoadError
import org.bonchhub.community.feature.academicinfo.data.AcademicInfoRepository
import org.bonchhub.community.feature.academicinfo.domain.AcademicField
import org.bonchhub.community.feature.academicinfo.domain.AcademicInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class AcademicInfoUiState(
    val info: AcademicInfo? = null,
    val status: LoadStatus = LoadStatus(),
)

sealed interface AcademicInfoEvent {
    data class SaveFailed(val error: LoadError) : AcademicInfoEvent
}

@HiltViewModel
class AcademicInfoViewModel @Inject constructor(
    private val repository: AcademicInfoRepository,
    private val accounts: AccountRepository,
) : ViewModel() {
    private val section = AccountSection(viewModelScope, accounts, repository.section)

    private val eventChannel = Channel<AcademicInfoEvent>(1, BufferOverflow.DROP_OLDEST)
    val events: Flow<AcademicInfoEvent> = eventChannel.receiveAsFlow()

    val uiState: StateFlow<AcademicInfoUiState> = combine(section.content, section.status) { info, status ->
        AcademicInfoUiState(info = info, status = status)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AcademicInfoUiState(),
    )

    init {
        section.onOpened()
    }

    fun onRefresh() = section.onRefresh()

    fun onRetry() = section.onRetry()

    fun onVisibilityChanged(field: AcademicField, visible: Boolean) {
        viewModelScope.launch {
            val userId = accounts.account.first()?.userId ?: return@launch
            try {
                repository.setVisible(userId, field, visible)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                if (!error.isShownAsRateLimitAlert) {
                    eventChannel.trySend(AcademicInfoEvent.SaveFailed(error.toLoadError()))
                }
            }
        }
    }
}
