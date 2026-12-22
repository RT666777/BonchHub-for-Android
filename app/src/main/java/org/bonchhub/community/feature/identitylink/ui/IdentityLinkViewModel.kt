package org.bonchhub.community.feature.identitylink.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.feature.identitylink.data.IdentityLinkRepository
import org.bonchhub.community.feature.identitylink.data.toIdentityLinkRefusal
import org.bonchhub.community.feature.identitylink.domain.IdentityLinkConfirmation
import org.bonchhub.community.feature.identitylink.domain.IdentityLinkRefusal
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
sealed interface IdentityLinkPhase {
    data object Loading : IdentityLinkPhase

    data class Consent(val confirmation: IdentityLinkConfirmation) : IdentityLinkPhase

    data class Approved(val confirmation: IdentityLinkConfirmation) : IdentityLinkPhase

    data class Failed(val refusal: IdentityLinkRefusal) : IdentityLinkPhase
}

@Immutable
data class IdentityLinkUiState(
    val code: String,
    val phase: IdentityLinkPhase = IdentityLinkPhase.Loading,
    val isSubmitting: Boolean = false,
)

@HiltViewModel
class IdentityLinkViewModel @Inject constructor(
    private val repository: IdentityLinkRepository,
) : ViewModel() {
    private val _prompt = MutableStateFlow<IdentityLinkUiState?>(null)
    val prompt: StateFlow<IdentityLinkUiState?> = _prompt.asStateFlow()

    private var work: Job? = null

    fun onPrompt(code: String) {
        val current = _prompt.value
        if (current?.code == code) return
        if (current != null) declineIfUnanswered(current)

        _prompt.value = IdentityLinkUiState(code = code)
        load(code)
    }

    fun onRetry() {
        val code = _prompt.value?.code ?: return
        _prompt.value = IdentityLinkUiState(code = code)
        load(code)
    }

    fun onApprove() {
        val state = _prompt.value ?: return
        if (state.phase !is IdentityLinkPhase.Consent || state.isSubmitting) return

        _prompt.value = state.copy(isSubmitting = true)
        work = viewModelScope.launch {
            try {
                val confirmed = repository.approve(state.code)
                update(state.code) {
                    it.copy(phase = IdentityLinkPhase.Approved(confirmed), isSubmitting = false)
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                update(state.code) {
                    if (error.isShownAsRateLimitAlert) {
                        it.copy(isSubmitting = false)
                    } else {
                        it.copy(
                            phase = IdentityLinkPhase.Failed(error.toIdentityLinkRefusal()),
                            isSubmitting = false,
                        )
                    }
                }
            }
        }
    }

    fun onDismiss() {
        val state = _prompt.value ?: return
        _prompt.value = null
        declineIfUnanswered(state)
    }

    private fun load(code: String) {
        work?.cancel()
        work = viewModelScope.launch {
            try {
                val confirmation = repository.confirmation(code)
                update(code) { it.copy(phase = IdentityLinkPhase.Consent(confirmation)) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                update(code) { it.copy(phase = IdentityLinkPhase.Failed(error.toIdentityLinkRefusal())) }
            }
        }
    }

    private fun declineIfUnanswered(state: IdentityLinkUiState) {
        if (state.phase !is IdentityLinkPhase.Consent || state.isSubmitting) return
        viewModelScope.launch { repository.decline(state.code) }
    }

    private fun update(code: String, change: (IdentityLinkUiState) -> IdentityLinkUiState) {
        val current = _prompt.value ?: return
        if (current.code != code) return
        _prompt.value = change(current)
    }
}
