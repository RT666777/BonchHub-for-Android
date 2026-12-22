package org.bonchhub.community.feature.messenger.ui.groups

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.media.ImageDownscaler
import org.bonchhub.community.feature.messenger.data.MessengerRepository
import org.bonchhub.community.feature.messenger.domain.GroupTitleRule
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

enum class GroupCreateStep { MEMBERS, DETAILS }

@Immutable
data class GroupCreateUiState(
    val step: GroupCreateStep = GroupCreateStep.MEMBERS,
    val title: String = "",
    val photo: ByteArray? = null,
    val isPreparingPhoto: Boolean = false,
    val photoUnreadable: Boolean = false,
    val isCreating: Boolean = false,
    val failure: GroupFailure? = null,
) {
    val trimmedTitle: String get() = title.trim()

    val canCreate: Boolean get() = trimmedTitle.isNotEmpty() && !isCreating && !isPreparingPhoto

    fun hasDraft(selectedCount: Int): Boolean = selectedCount > 0 || title.isNotBlank() || photo != null

    override fun equals(other: Any?): Boolean = other is GroupCreateUiState &&
        step == other.step && title == other.title && photo.contentEqualsNullable(other.photo) &&
        isPreparingPhoto == other.isPreparingPhoto && photoUnreadable == other.photoUnreadable &&
        isCreating == other.isCreating && failure == other.failure

    override fun hashCode(): Int = listOf(step, title, photo?.size, isPreparingPhoto, isCreating, failure).hashCode()
}

private fun ByteArray?.contentEqualsNullable(other: ByteArray?): Boolean =
    if (this == null || other == null) this === other else contentEquals(other)

@HiltViewModel
class GroupCreateViewModel @Inject constructor(
    pickerFactory: GroupMemberPickerFactory,
    private val repository: MessengerRepository,
    private val downscaler: ImageDownscaler,
    @param:ApplicationScope private val appScope: CoroutineScope,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val picker = pickerFactory.create(viewModelScope)

    private val clientChatId: String = savedStateHandle.get<String>(KEY_CLIENT_CHAT_ID)
        ?: UUID.randomUUID().toString().also { savedStateHandle[KEY_CLIENT_CHAT_ID] = it }

    private val _uiState = MutableStateFlow(GroupCreateUiState())
    val uiState: StateFlow<GroupCreateUiState> = _uiState.asStateFlow()

    private val _created = Channel<Long>(Channel.CONFLATED)

    val created: Flow<Long> = _created.receiveAsFlow()

    fun onNext() = _uiState.update { it.copy(step = GroupCreateStep.DETAILS) }

    fun onBackToMembers() = _uiState.update { it.copy(step = GroupCreateStep.MEMBERS) }

    fun onTitleChanged(value: String) {
        val clamped = GroupTitleRule.clamped(value.replace('\n', ' '))
        _uiState.update { it.copy(title = clamped) }
    }

    fun onPhotoPicked(uri: Uri) {
        _uiState.update { it.copy(isPreparingPhoto = true, photoUnreadable = false) }
        viewModelScope.launch {
            try {
                val jpeg = downscaler.squareJpeg(uri, GROUP_PHOTO_SIDE, GROUP_PHOTO_MAX_BYTES)
                _uiState.update { it.copy(photo = jpeg, isPreparingPhoto = false) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _uiState.update { it.copy(isPreparingPhoto = false, photoUnreadable = true) }
            }
        }
    }

    fun onRemovePhoto() = _uiState.update { it.copy(photo = null) }

    fun onDismissFailure() = _uiState.update { it.copy(failure = null) }

    fun onDismissPhotoUnreadable() = _uiState.update { it.copy(photoUnreadable = false) }

    fun onCreate() {
        val state = _uiState.value
        if (!state.canCreate) return
        val members = picker.state.value.selected.map { it.userId }
        _uiState.update { it.copy(isCreating = true, failure = null) }
        viewModelScope.launch {
            try {
                val chatId = appScope.async {
                    repository.createGroup(state.trimmedTitle, members, clientChatId, state.photo)
                }.await()
                _created.trySend(chatId)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _uiState.update { it.copy(isCreating = false, failure = groupFailureOf(error, GroupOperation.CREATE)) }
                return@launch
            }
            _uiState.update { it.copy(isCreating = false) }
        }
    }

    private companion object {
        const val KEY_CLIENT_CHAT_ID = "group_client_chat_id"
    }
}
