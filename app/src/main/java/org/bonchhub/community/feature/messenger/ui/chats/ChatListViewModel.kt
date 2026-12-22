package org.bonchhub.community.feature.messenger.ui.chats

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.core.ui.LoadTrigger
import org.bonchhub.community.core.ui.ScreenLoader
import org.bonchhub.community.feature.messenger.data.MessengerRelations
import org.bonchhub.community.feature.messenger.data.MessengerRepository
import org.bonchhub.community.feature.messenger.data.realtime.RealtimeState
import org.bonchhub.community.feature.messenger.domain.ChatSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import org.bonchhub.community.feature.messenger.ui.groups.GroupFailure
import org.bonchhub.community.feature.messenger.ui.groups.GroupOperation
import org.bonchhub.community.feature.messenger.ui.groups.groupFailureOf
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.bonchhub.community.core.time.NoDate
import java.time.LocalDate
import javax.inject.Inject

@Immutable
data class ChatListUiState(
    val chats: List<ChatSummary> = emptyList(),
    val isSignedIn: Boolean = false,
    val status: LoadStatus = LoadStatus(),
    val connection: RealtimeState = RealtimeState.DISCONNECTED,
    val today: LocalDate = NoDate,
    val relations: MessengerRelations = MessengerRelations(),
    val hasSettled: Boolean = false,
    val currentUserId: String? = null,
) {
    val isEmpty: Boolean get() = chats.isEmpty()
}

@HiltViewModel
class ChatListViewModel @Inject constructor(
    private val repository: MessengerRepository,
    private val accounts: AccountRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val loader = ScreenLoader(viewModelScope)

    private val _events = Channel<GroupFailure>(Channel.BUFFERED, BufferOverflow.DROP_OLDEST)

    val events: Flow<GroupFailure> = _events.receiveAsFlow()
    private val settled = MutableStateFlow(false)
    private val today = MutableStateFlow(clock.today())

    private val chats = repository.observeChats()

    private val local = combine(
        settled,
        today,
        repository.observeRelations(),
        repository.currentUserId,
        ::LocalState,
    )

    val uiState: StateFlow<ChatListUiState> = combine(
        chats,
        accounts.isLinked,
        loader.status,
        repository.connectionState,
        local,
    ) { chats, isSignedIn, status, connection, local ->
        ChatListUiState(
            chats = chats,
            isSignedIn = isSignedIn,
            status = status,
            connection = connection,
            today = local.today,
            hasSettled = local.hasSettled,
            relations = local.relations,
            currentUserId = local.currentUserId,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ChatListUiState(today = clock.today()),
    )

    init {
        viewModelScope.launch {
            chats.first()
            settled.value = true
        }
    }

    fun onOpened() {
        today.value = clock.today()
        load(LoadTrigger.BACKGROUND)
    }

    fun onRefresh() = load(LoadTrigger.USER)

    fun onRetry() = load(LoadTrigger.INITIAL)

    fun onDeleteChat(chatId: Long) {
        viewModelScope.launch { runCatching { repository.deleteChat(chatId) } }
    }

    fun onToggleMuted(chat: ChatSummary, muted: Boolean) {
        viewModelScope.launch {
            if (chat.isGroup) {
                runCatching { repository.setChatMuted(chat.chatId, muted) }
                    .onFailure { error -> groupFailureOf(error, GroupOperation.MUTE)?.let(_events::trySend) }
            } else {
                runCatching { repository.setMuted(chat.peer.userId, muted) }
                if (!muted && chat.isMuted) runCatching { repository.setChatMuted(chat.chatId, false) }
            }
        }
    }

    fun onLeaveGroup(chatId: Long) {
        viewModelScope.launch {
            runCatching { repository.leaveGroup(chatId) }
                .onFailure { error -> groupFailureOf(error, GroupOperation.LEAVE)?.let(_events::trySend) }
        }
    }

    private fun load(trigger: LoadTrigger) {
        loader.load(trigger, hasContent = uiState.value.chats.isNotEmpty()) {
            repository.refreshChats()
            repository.drainOutbox()
        }
    }
}

private data class LocalState(
    val hasSettled: Boolean,
    val today: LocalDate,
    val relations: MessengerRelations,
    val currentUserId: String?,
)
