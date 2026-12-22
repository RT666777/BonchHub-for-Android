package org.bonchhub.community.feature.privacy.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.ui.AccountSection
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.core.ui.toLoadError
import org.bonchhub.community.feature.academicinfo.data.AcademicInfoRepository
import org.bonchhub.community.feature.academicinfo.domain.AcademicInfo
import org.bonchhub.community.feature.privacy.data.PrivacyRepository
import org.bonchhub.community.feature.privacy.domain.PrivacySettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class PrivacyUiState(
    val settings: PrivacySettings? = null,
    val username: String? = null,
    val academic: AcademicInfo? = null,
    val status: LoadStatus = LoadStatus(),
)

sealed interface PrivacyEvent {
    data class SaveFailed(val error: LoadError) : PrivacyEvent
}

@HiltViewModel
class PrivacyViewModel @Inject constructor(
    private val repository: PrivacyRepository,
    private val accounts: AccountRepository,
    private val academicInfo: AcademicInfoRepository,
) : ViewModel() {
    private val privacy = AccountSection(viewModelScope, accounts, repository.section)

    private val eventChannel = Channel<PrivacyEvent>(1, BufferOverflow.DROP_OLDEST)
    val events: Flow<PrivacyEvent> = eventChannel.receiveAsFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val academic: Flow<AcademicInfo?> = accounts.account
        .map { it?.userId }
        .distinctUntilChanged()
        .flatMapLatest { userId -> if (userId == null) flowOf(null) else academicInfo.section.observe(userId) }

    val uiState: StateFlow<PrivacyUiState> = combine(
        privacy.content,
        privacy.status,
        accounts.account,
        academic,
    ) { settings, status, account, academic ->
        PrivacyUiState(
            settings = settings,
            username = account?.username?.takeIf { it.isNotBlank() },
            academic = academic,
            status = status,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = PrivacyUiState(),
    )

    init {
        privacy.onOpened()
        viewModelScope.launch {
            accounts.account.first()?.userId?.let { academicInfo.refreshIfStale(it) }
        }
    }

    fun onRefresh() = privacy.onRefresh()

    fun onRetry() = privacy.onRetry()

    fun onProfileVisibilityChanged(isPublic: Boolean) = save {
        repository.setProfilePublic(it, isPublic)
    }

    fun onLeaderboardVisibilityChanged(isListed: Boolean) = save {
        repository.setListedInLeaderboards(it, isListed)
    }

    private fun save(block: suspend (userId: String) -> Unit) {
        viewModelScope.launch {
            val userId = accounts.account.first()?.userId ?: return@launch
            try {
                block(userId)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                eventChannel.trySend(PrivacyEvent.SaveFailed(error.toLoadError()))
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
