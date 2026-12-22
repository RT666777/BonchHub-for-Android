package org.bonchhub.community.feature.profile.ui.edit

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.account.LinkedAccount
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.toLoadError
import org.bonchhub.community.feature.profile.data.PhotoUploadOutcome
import org.bonchhub.community.feature.profile.data.ProfilePhotoEditor
import org.bonchhub.community.feature.profile.domain.ProfileDraft
import org.bonchhub.community.feature.profile.domain.ProfileProblem
import org.bonchhub.community.feature.profile.domain.profileProblem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class EditProfileUiState(
    val draft: ProfileDraft = ProfileDraft(),
    val saved: ProfileDraft = ProfileDraft(),
    val avatarUrl: String? = null,
    val username: String? = null,
    val isSaving: Boolean = false,
    val isUploadingAvatar: Boolean = false,
    val isDeletingAvatar: Boolean = false,
    val hasSettled: Boolean = false,
) {
    val displayName: String
        get() = listOf(draft.firstName, draft.lastName)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ")

    val problem: ProfileProblem? get() = profileProblem(draft)

    val hasChanges: Boolean get() = !draft.changesFrom(saved).isEmpty

    val isAvatarBusy: Boolean get() = isUploadingAvatar || isDeletingAvatar

    val canSave: Boolean get() = hasChanges && problem == null && !isSaving && !isAvatarBusy
}

sealed interface EditProfileEvent {
    data object Saved : EditProfileEvent

    data class SaveFailed(val error: LoadError) : EditProfileEvent

    data class AvatarFailed(val error: LoadError) : EditProfileEvent

    data class AvatarDeleteFailed(val error: LoadError) : EditProfileEvent

    data object AvatarUnreadable : EditProfileEvent
}

@HiltViewModel
class EditProfileViewModel @Inject constructor(
    private val accounts: AccountRepository,
    private val photos: ProfilePhotoEditor,
) : ViewModel() {
    private val _uiState = MutableStateFlow(EditProfileUiState())
    val uiState: StateFlow<EditProfileUiState> = _uiState.asStateFlow()

    private val eventChannel = Channel<EditProfileEvent>(1, BufferOverflow.DROP_OLDEST)
    val events: Flow<EditProfileEvent> = eventChannel.receiveAsFlow()

    init {
        viewModelScope.launch {
            val account = accounts.account.first()
            _uiState.update { state -> state.seededFrom(account) }
        }
        viewModelScope.launch {
            accounts.account
                .map { it?.username }
                .distinctUntilChanged()
                .collect { username -> _uiState.update { it.copy(username = username) } }
        }
    }

    fun onFirstNameChanged(value: String) = edit { it.copy(firstName = value) }

    fun onLastNameChanged(value: String) = edit { it.copy(lastName = value) }

    fun onStatusChanged(value: String) = edit { it.copy(status = value) }

    fun onAboutChanged(value: String) = edit { it.copy(about = value) }

    fun onSave() {
        val state = _uiState.value
        if (!state.canSave) return
        val changes = state.draft.changesFrom(state.saved)

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            try {
                accounts.updateProfile(
                    firstName = changes.firstName,
                    lastName = changes.lastName,
                    status = changes.status,
                    about = changes.about,
                )
                val stored = state.draft.trimmed()
                _uiState.update { it.copy(draft = stored, saved = stored, isSaving = false) }
                eventChannel.trySend(EditProfileEvent.Saved)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _uiState.update { it.copy(isSaving = false) }
                eventChannel.trySend(EditProfileEvent.SaveFailed(error.toLoadError()))
            }
        }
    }

    fun onAvatarPicked(uri: Uri) {
        if (_uiState.value.isAvatarBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingAvatar = true) }
            when (val outcome = photos.upload(uri)) {
                is PhotoUploadOutcome.Uploaded -> _uiState.update {
                    it.copy(avatarUrl = outcome.url ?: it.avatarUrl, isUploadingAvatar = false)
                }
                PhotoUploadOutcome.Unreadable -> {
                    _uiState.update { it.copy(isUploadingAvatar = false) }
                    eventChannel.trySend(EditProfileEvent.AvatarUnreadable)
                }
                is PhotoUploadOutcome.Failed -> {
                    _uiState.update { it.copy(isUploadingAvatar = false) }
                    eventChannel.trySend(EditProfileEvent.AvatarFailed(outcome.error.toLoadError()))
                }
            }
        }
    }

    fun onDeleteAvatar() {
        val state = _uiState.value
        if (state.avatarUrl == null || state.isAvatarBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDeletingAvatar = true) }
            val failure = photos.delete()
            _uiState.update {
                if (failure == null) {
                    it.copy(avatarUrl = null, isDeletingAvatar = false)
                } else {
                    it.copy(isDeletingAvatar = false)
                }
            }
            failure?.let { eventChannel.trySend(EditProfileEvent.AvatarDeleteFailed(it.toLoadError())) }
        }
    }

    private fun edit(change: (ProfileDraft) -> ProfileDraft) {
        _uiState.update { state -> state.copy(draft = change(state.draft)) }
    }
}

private fun EditProfileUiState.seededFrom(account: LinkedAccount?): EditProfileUiState {
    val stored = ProfileDraft(
        firstName = account?.firstName.orEmpty(),
        lastName = account?.lastName.orEmpty(),
        status = account?.status.orEmpty(),
        about = account?.about.orEmpty(),
    )
    return copy(
        draft = stored,
        saved = stored,
        avatarUrl = account?.avatarUrl,
        hasSettled = true,
    )
}
