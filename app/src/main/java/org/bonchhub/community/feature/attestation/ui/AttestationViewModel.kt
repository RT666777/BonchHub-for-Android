package org.bonchhub.community.feature.attestation.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.core.ui.LoadTrigger
import org.bonchhub.community.core.ui.ScreenLoader
import org.bonchhub.community.feature.attestation.data.AttestationRepository
import org.bonchhub.community.feature.attestation.domain.Attestation
import org.bonchhub.community.feature.attestation.domain.defaultAttestationTerm
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class AttestationUiState(
    val attestation: Attestation? = null,
    val status: LoadStatus = LoadStatus(),
    val selectedTerm: String = "",
)

@HiltViewModel
class AttestationViewModel @Inject constructor(
    private val repository: AttestationRepository,
    private val accounts: AccountRepository,
    clock: AppClock,
) : ViewModel() {
    private val loader = ScreenLoader(viewModelScope)
    private val requestedTerm = MutableStateFlow(defaultAttestationTerm(clock.today()))

    @OptIn(ExperimentalCoroutinesApi::class)
    private val content: StateFlow<Attestation?> = combine(
        accounts.account.map { it?.userId }.distinctUntilChanged(),
        requestedTerm,
        ::Pair,
    ).flatMapLatest { (userId, term) ->
        if (userId == null) flowOf(null) else repository.sectionFor(term).observe(userId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val uiState: StateFlow<AttestationUiState> = combine(
        content,
        loader.status,
        requestedTerm,
    ) { attestation, status, term ->
        AttestationUiState(
            attestation = attestation,
            status = status,
            selectedTerm = attestation?.selectedTerm?.ifBlank { term } ?: term,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AttestationUiState(selectedTerm = requestedTerm.value),
    )

    init {
        viewModelScope.launch {
            requestedTerm.collect { term -> loadIfNeeded(term) }
        }
    }

    fun onTermSelected(term: String) {
        requestedTerm.value = term
    }

    fun onRefresh() = load(requestedTerm.value, LoadTrigger.USER)

    fun onRetry() = load(requestedTerm.value, LoadTrigger.INITIAL)

    private fun loadIfNeeded(term: String) {
        viewModelScope.launch {
            val userId = accounts.account.first()?.userId ?: return@launch
            val section = repository.sectionFor(term)
            when {
                section.peek(userId) == null -> load(term, LoadTrigger.INITIAL)
                !section.isFresh(userId) -> load(term, LoadTrigger.BACKGROUND)
            }
        }
    }

    private fun load(term: String, trigger: LoadTrigger) {
        viewModelScope.launch {
            val userId = accounts.account.first()?.userId ?: return@launch
            loader.load(trigger, hasContent = content.value != null) {
                repository.sectionFor(term).refresh(userId)
            }
        }
    }
}
