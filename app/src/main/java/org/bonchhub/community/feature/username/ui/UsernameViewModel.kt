package org.bonchhub.community.feature.username.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.toLoadError
import org.bonchhub.community.feature.privacy.data.PrivacyRepository
import org.bonchhub.community.feature.username.data.UsernameRepository
import org.bonchhub.community.feature.username.data.UsernameWriteException
import org.bonchhub.community.feature.username.domain.Username
import org.bonchhub.community.feature.username.domain.UsernameAvailabilityStatus
import org.bonchhub.community.feature.username.domain.UsernameDirectory
import org.bonchhub.community.feature.username.domain.UsernameProblem
import org.bonchhub.community.feature.username.domain.UsernameRefusal
import org.bonchhub.community.feature.username.domain.usernameNeedsPublicProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface UsernameCheck {
    data object Idle : UsernameCheck

    data object Checking : UsernameCheck

    data class Available(val username: String) : UsernameCheck

    data class Taken(val username: String) : UsernameCheck

    data object Own : UsernameCheck

    data class Invalid(
        val problem: UsernameProblem? = null,
        val message: String? = null,
    ) : UsernameCheck
}

@Immutable
data class UsernameUiState(
    val value: String = "",
    val current: String? = null,
    val check: UsernameCheck = UsernameCheck.Idle,
    val isSaving: Boolean = false,
    val isRemoving: Boolean = false,
    val isProfilePublic: Boolean? = null,
    val offersPublicProfile: Boolean = false,
    val isOpeningProfile: Boolean = false,
    val hasSettled: Boolean = false,
) {
    val isBusy: Boolean get() = isSaving || isRemoving || isOpeningProfile

    val link: String? get() = current?.let(Username::link)

    val canSave: Boolean
        get() {
            val value = Username.normalize(value)
            if (isBusy || Username.validate(value) != null) return false
            if (current != null && current == value) return false
            return check !is UsernameCheck.Taken && check !is UsernameCheck.Invalid
        }
}

sealed interface UsernameEvent {
    data object Saved : UsernameEvent

    data object Removed : UsernameEvent

    data class Failed(val refusal: UsernameRefusal) : UsernameEvent

    data class Broke(val error: LoadError) : UsernameEvent
}

@HiltViewModel
class UsernameViewModel @Inject constructor(
    private val repository: UsernameRepository,
    private val directory: UsernameDirectory,
    private val accounts: AccountRepository,
    private val privacy: PrivacyRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(UsernameUiState())
    val uiState: StateFlow<UsernameUiState> = _uiState.asStateFlow()

    private val eventChannel = Channel<UsernameEvent>(1, BufferOverflow.DROP_OLDEST)
    val events: Flow<UsernameEvent> = eventChannel.receiveAsFlow()

    private var checkJob: Job? = null

    private var userId: String? = null

    init {
        viewModelScope.launch {
            val account = accounts.account.first()
            val current = account?.username?.takeIf { it.isNotBlank() }
            _uiState.update {
                it.copy(value = current.orEmpty(), current = current, hasSettled = true)
            }

            val id = account?.userId ?: return@launch
            userId = id
            launch {
                privacy.section.observe(id).collect { settings ->
                    _uiState.update { it.copy(isProfilePublic = settings?.isProfilePublic) }
                }
            }
            runCatching { privacy.refreshIfStale(id) }
        }
    }

    fun onValueChanged(raw: String) {
        val filtered = Username.filter(raw)
        checkJob?.cancel()
        _uiState.update { it.copy(value = filtered) }

        val value = Username.normalize(filtered)
        val current = _uiState.value.current

        val immediate = when {
            value.isEmpty() -> UsernameCheck.Idle
            Username.validate(value) != null -> UsernameCheck.Invalid(problem = Username.validate(value))
            current != null && current.equals(value, ignoreCase = true) -> UsernameCheck.Own
            else -> null
        }
        if (immediate != null) {
            _uiState.update { it.copy(check = immediate) }
            return
        }

        _uiState.update { it.copy(check = UsernameCheck.Checking) }
        checkJob = viewModelScope.launch {
            delay(CHECK_DELAY_MILLIS)
            val answer = try {
                repository.check(value)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _uiState.update { state -> state.settle(value) { UsernameCheck.Idle } }
                return@launch
            }

            _uiState.update { state ->
                state.settle(value) {
                    when (answer.status) {
                        UsernameAvailabilityStatus.AVAILABLE -> UsernameCheck.Available(value)
                        UsernameAvailabilityStatus.TAKEN -> UsernameCheck.Taken(value)
                        UsernameAvailabilityStatus.OWN -> UsernameCheck.Own
                        UsernameAvailabilityStatus.INVALID ->
                            UsernameCheck.Invalid(message = answer.message)
                    }
                }
            }
        }
    }

    fun onSave() = save(openingProfile = false)

    fun onPublicProfileOffered() = save(openingProfile = true)

    fun onOfferDismissed() = _uiState.update { it.copy(offersPublicProfile = false) }

    fun onMakeProfilePublic() {
        if (_uiState.value.isBusy) return
        val id = userId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isOpeningProfile = true) }
            try {
                privacy.setProfilePublic(id, isPublic = true)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                eventChannel.trySend(UsernameEvent.Broke(error.toLoadError()))
            } finally {
                _uiState.update { it.copy(isOpeningProfile = false) }
            }
        }
    }

    private fun save(openingProfile: Boolean) {
        val state = _uiState.value
        if (!state.canSave) return
        if (!openingProfile && usernameNeedsPublicProfile(state.isProfilePublic)) {
            _uiState.update { it.copy(offersPublicProfile = true) }
            return
        }
        val value = Username.normalize(state.value)

        checkJob?.cancel()
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, offersPublicProfile = false) }
            try {
                if (openingProfile) {
                    userId?.let { privacy.setProfilePublic(it, isPublic = true) }
                }
                repository.set(value)
                directory.forgetRefusal(value)
                _uiState.update { it.copy(current = value, isSaving = false, check = UsernameCheck.Own) }
                eventChannel.trySend(UsernameEvent.Saved)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (refusal: UsernameWriteException) {
                _uiState.update { it.copy(isSaving = false) }
                report(refusal.refusal, value)
            } catch (error: Exception) {
                _uiState.update { it.copy(isSaving = false) }
                if (!error.isShownAsRateLimitAlert) eventChannel.trySend(UsernameEvent.Broke(error.toLoadError()))
            }
        }
    }

    fun onRemove() {
        if (_uiState.value.isBusy) return
        checkJob?.cancel()

        viewModelScope.launch {
            _uiState.update { it.copy(isRemoving = true) }
            try {
                repository.clear()
                _uiState.update {
                    it.copy(value = "", current = null, isRemoving = false, check = UsernameCheck.Idle)
                }
                eventChannel.trySend(UsernameEvent.Removed)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (refusal: UsernameWriteException) {
                _uiState.update { it.copy(isRemoving = false) }
                eventChannel.trySend(UsernameEvent.Failed(refusal.refusal))
            } catch (error: Exception) {
                _uiState.update { it.copy(isRemoving = false) }
                if (!error.isShownAsRateLimitAlert) eventChannel.trySend(UsernameEvent.Broke(error.toLoadError()))
            }
        }
    }

    private fun report(refusal: UsernameRefusal, value: String) {
        when (refusal) {
            UsernameRefusal.Taken ->
                _uiState.update { it.copy(check = UsernameCheck.Taken(value)) }

            is UsernameRefusal.InvalidFormat ->
                _uiState.update { it.copy(check = UsernameCheck.Invalid(message = refusal.message)) }

            UsernameRefusal.ProfilePrivate -> {
                _uiState.update { it.copy(isProfilePublic = false, offersPublicProfile = true) }
                userId?.let { id ->
                    viewModelScope.launch { runCatching { privacy.noteProfileIsPrivate(id) } }
                }
            }

            else -> eventChannel.trySend(UsernameEvent.Failed(refusal))
        }
    }

    private inline fun UsernameUiState.settle(
        asked: String,
        check: () -> UsernameCheck,
    ): UsernameUiState =
        if (Username.normalize(value) == asked) copy(check = check()) else this

    private companion object {
        const val CHECK_DELAY_MILLIS = 300L
    }
}
