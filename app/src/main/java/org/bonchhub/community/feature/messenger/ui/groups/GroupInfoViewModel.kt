package org.bonchhub.community.feature.messenger.ui.groups

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.messenger.data.MessengerRepository
import org.bonchhub.community.feature.messenger.domain.ChatGroup
import org.bonchhub.community.feature.messenger.domain.GroupMember
import org.bonchhub.community.feature.messenger.domain.GroupRole
import org.bonchhub.community.feature.messenger.domain.groupHeir
import org.bonchhub.community.feature.messenger.domain.sortedGroupMembers
import org.bonchhub.community.feature.presence.data.PresenceRepository
import org.bonchhub.community.feature.presence.domain.UserPresence
import org.bonchhub.community.navigation.GroupInfoDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

@Immutable
data class GroupInfoUiState(
    val chatId: Long = 0,
    val group: ChatGroup? = null,
    val isMuted: Boolean = false,
    val members: List<GroupMember> = emptyList(),
    val currentUserId: String? = null,
    val presence: Map<String, UserPresence> = emptyMap(),
    val now: Instant = Instant.EPOCH,
    val hasSettled: Boolean = false,
    val isRefreshing: Boolean = false,
    val refreshFailed: Boolean = false,
    val busyMemberIds: Set<String> = emptySet(),
    val isLeaving: Boolean = false,
    val failure: GroupFailure? = null,
) {
    val heir: GroupMember? get() = currentUserId
        ?.takeIf { group?.viewerRole == GroupRole.OWNER }
        ?.let { groupHeir(members, it) }
}

@HiltViewModel
class GroupInfoViewModel @Inject constructor(
    private val repository: MessengerRepository,
    private val presenceRepository: PresenceRepository,
    private val clock: AppClock,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val chatId = savedStateHandle.toRoute<GroupInfoDestination>().chatId
    private val presenceOwner = "group-info:${UUID.randomUUID()}"

    private val _uiState = MutableStateFlow(GroupInfoUiState(chatId = chatId, now = clock.instant()))
    val uiState: StateFlow<GroupInfoUiState> = _uiState.asStateFlow()

    private val _left = Channel<Unit>(Channel.CONFLATED)

    val left: Flow<Unit> = _left.receiveAsFlow()

    init {
        viewModelScope.launch {
            combine(
                repository.observeHeader(chatId),
                repository.observeMembers(chatId),
                repository.currentUserId,
            ) { header, members, me -> Triple(header, members, me) }
                .collect { (header, members, me) ->
                    val sorted = sortedGroupMembers(members)
                    _uiState.update {
                        it.copy(
                            group = header?.group,
                            isMuted = header?.isMuted == true,
                            members = sorted,
                            currentUserId = me,
                            hasSettled = true,
                        )
                    }
                    presenceRepository.watch(presenceOwner, sorted.map { it.userId }.filter { it != me }.toSet())
                }
        }
        viewModelScope.launch {
            presenceRepository.presence.collect { presence ->
                _uiState.update { it.copy(presence = presence, now = clock.instant()) }
            }
        }
        refresh()
    }

    fun refresh() {
        if (_uiState.value.isRefreshing) return
        _uiState.update { it.copy(isRefreshing = true) }
        viewModelScope.launch {
            val failed = runCatching { repository.refreshChat(chatId) }
                .exceptionOrNull()
                ?.takeUnless { it is CancellationException } != null
            _uiState.update { it.copy(isRefreshing = false, refreshFailed = failed) }
        }
    }

    fun onMutedChanged(muted: Boolean) = perform(GroupOperation.MUTE) { repository.setChatMuted(chatId, muted) }

    fun onRemove(userId: String) = performOn(userId, GroupOperation.REMOVE_MEMBER) {
        repository.removeGroupMember(chatId, userId)
    }

    fun onSetRole(userId: String, role: GroupRole) = performOn(userId, GroupOperation.SET_ROLE) {
        repository.setGroupMemberRole(chatId, userId, role)
    }

    fun onLeave() {
        _uiState.update { it.copy(isLeaving = true) }
        perform(GroupOperation.LEAVE, onDone = { _uiState.update { it.copy(isLeaving = false) } }) {
            repository.leaveGroup(chatId)
            _left.trySend(Unit)
        }
    }

    fun onDismissFailure() = _uiState.update { it.copy(failure = null) }

    private fun performOn(userId: String, operation: GroupOperation, action: suspend () -> Unit) {
        _uiState.update { it.copy(busyMemberIds = it.busyMemberIds + userId) }
        perform(operation, onDone = { _uiState.update { it.copy(busyMemberIds = it.busyMemberIds - userId) } }, action)
    }

    private fun perform(operation: GroupOperation, onDone: () -> Unit = {}, action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                groupFailureOf(error, operation)?.let { failure -> _uiState.update { it.copy(failure = failure) } }
            } finally {
                onDone()
            }
        }
    }

    override fun onCleared() {
        presenceRepository.release(presenceOwner)
    }
}
