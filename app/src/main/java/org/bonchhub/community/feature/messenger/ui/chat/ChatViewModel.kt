package org.bonchhub.community.feature.messenger.ui.chat

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.toLoadError
import org.bonchhub.community.core.video.data.VideoPreparationException
import org.bonchhub.community.feature.messenger.data.MessengerPhotoSaver
import org.bonchhub.community.feature.messenger.data.MessengerRelations
import org.bonchhub.community.feature.messenger.data.StagedPhoto
import org.bonchhub.community.feature.messenger.domain.MAX_MESSAGE_PHOTOS
import org.bonchhub.community.feature.messenger.domain.MessagePhoto
import org.bonchhub.community.feature.messenger.data.MessengerRepository
import org.bonchhub.community.feature.messenger.data.isDraftChatId
import org.bonchhub.community.feature.messenger.data.realtime.RealtimeState
import org.bonchhub.community.feature.messenger.domain.ChatGroup
import org.bonchhub.community.feature.messenger.domain.ChatMessage
import org.bonchhub.community.feature.messenger.domain.ChatPeer
import org.bonchhub.community.feature.messenger.domain.GroupMember
import org.bonchhub.community.feature.messenger.ui.groups.GroupFailure
import org.bonchhub.community.feature.messenger.ui.groups.GroupOperation
import org.bonchhub.community.feature.messenger.ui.groups.groupFailureOf
import org.bonchhub.community.feature.messenger.domain.ChatTimelineItem
import org.bonchhub.community.feature.messenger.domain.ComposerLock
import org.bonchhub.community.feature.messenger.domain.buildChatTimeline
import org.bonchhub.community.feature.messenger.domain.canBeRepliedTo
import org.bonchhub.community.feature.messenger.domain.canBeReactedTo
import org.bonchhub.community.feature.messenger.domain.mineOf
import org.bonchhub.community.feature.wall.domain.ReactionCatalog
import org.bonchhub.community.navigation.ChatDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.bonchhub.community.core.time.NoDate
import java.time.LocalDate
import javax.inject.Inject

@Immutable
data class ChatUiState(
    val chatId: Long = NO_CHAT,
    val peer: ChatPeer? = null,
    val group: ChatGroup? = null,
    val members: Map<String, GroupMember> = emptyMap(),
    val currentUserId: String? = null,
    val timeline: List<ChatTimelineItem> = emptyList(),
    val today: LocalDate = NoDate,
    val isDraft: Boolean = false,
    val isOpening: Boolean = true,
    val openError: LoadError? = null,
    val isLoadingHistory: Boolean = false,
    val hasMoreHistory: Boolean = true,
    val composerLock: ComposerLock = ComposerLock.NONE,
    val isBlocked: Boolean = false,
    val isMuted: Boolean = false,
    val isChatMuted: Boolean = false,
    val connection: RealtimeState = RealtimeState.DISCONNECTED,
    val editing: ChatMessage? = null,
    val replyingTo: ChatMessage? = null,
    val hasSettled: Boolean = false,
    val photoDraft: PhotoDraft? = null,
    val uploadFractions: Map<String, Float> = emptyMap(),
    val savedPhotoKeys: Set<String> = emptySet(),
) {
    val hasMessages: Boolean get() = timeline.isNotEmpty()

    val isGroup: Boolean get() = group != null

    val hasChat: Boolean get() = chatId != NO_CHAT

    val canSend: Boolean get() = composerLock == ComposerLock.NONE

    fun canReplyTo(message: ChatMessage): Boolean =
        hasChat && canSend && editing == null && message.canBeRepliedTo

    fun canReactTo(message: ChatMessage): Boolean = hasChat && canSend && message.canBeReactedTo
}

@Immutable
data class RevealRequest(val localId: String, val serial: Long)

private const val NO_CHAT = 0L

private const val REVEAL_PAGE_LIMIT = 20

@Immutable
data class PhotoDraftItem(val id: Long, val staged: StagedPhoto?)

@Immutable
data class PhotoDraft(val items: List<PhotoDraftItem>, val sendsWhenReady: Boolean = false) {
    val isReady: Boolean get() = items.all { it.staged != null }
}

sealed interface ChatEvent {
    data class Failure(val error: LoadError) : ChatEvent
    data object ChatDeleted : ChatEvent

    data class PhotoProblem(val problem: PhotoProblemKind) : ChatEvent

    data class GroupFailed(val failure: GroupFailure) : ChatEvent

    data object RemovedFromGroup : ChatEvent

    data class Reveal(val request: RevealRequest) : ChatEvent

    data object QuoteNotFound : ChatEvent
}

enum class PhotoProblemKind {
    READ_FAILED, LIMIT, SAVE_FAILED, SAVED,

    VIDEO_UNREADABLE, VIDEO_TOO_LONG, VIDEO_DISK_FULL, VIDEO_SAVE_FAILED,
}

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val repository: MessengerRepository,
    private val photoSaver: MessengerPhotoSaver,
    private val clock: AppClock,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<ChatDestination>()

    private val _uiState = MutableStateFlow(ChatUiState(today = clock.today()))
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private val _events = Channel<ChatEvent>(Channel.BUFFERED, BufferOverflow.DROP_OLDEST)
    val events: Flow<ChatEvent> = _events.receiveAsFlow()

    private val chatId = MutableStateFlow(NO_CHAT)

    private var idJob: Job? = null
    private var historyJob: Job? = null
    private var revealJob: Job? = null
    private var revealSerial = 0L

    private var latestMessages: List<ChatMessage> = emptyList()

    private var relations: MessengerRelations = MessengerRelations()

    private var wasGroup = false

    private var isResumed = false

    private val preparation = Channel<Pair<Long, android.net.Uri>>(Channel.UNLIMITED)
    private var nextDraftItemId = 1L

    private var pendingCaption: String? = null

    init {
        observe()
        open()
        viewModelScope.launch {
            for ((id, uri) in preparation) prepare(id, uri)
        }
    }

    fun open() {
        viewModelScope.launch {
            _uiState.update { it.copy(isOpening = true, openError = null, today = clock.today()) }
            val opened = if (route.chatId != NO_CHAT) {
                route.chatId
            } else {
                try {
                    repository.openDirectChat(route.peerUserId)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    _uiState.update { it.copy(isOpening = false, openError = error.toLoadError()) }
                    return@launch
                }
            }

            chatId.value = opened
            _uiState.update { it.copy(isOpening = false, openError = null) }
            follow(opened)
            runCatching { repository.ensureChat(opened) }
            runCatching { repository.refreshMessages(opened) }
            markRead()
        }
    }

    private fun follow(opened: Long) {
        idJob?.cancel()
        idJob = viewModelScope.launch {
            repository.observeChatId(opened, route.peerUserId).collect { chatId.value = it }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observe() {
        val opened = chatId.filter { it != NO_CHAT }

        viewModelScope.launch {
            chatId.collect { id ->
                _uiState.update { it.copy(chatId = id, isDraft = isDraftChatId(id)) }
            }
        }
        viewModelScope.launch {
            opened.flatMapLatest { repository.observeMessages(it) }.collect { messages ->
                latestMessages = messages
                _uiState.update { state ->
                    val replyingTo = state.replyingTo?.let { target ->
                        messages.firstOrNull { it.localId == target.localId }?.takeIf { it.canBeRepliedTo }
                    }
                    state.copy(
                        timeline = buildChatTimeline(messages, isGroup = state.isGroup),
                        hasSettled = true,
                        replyingTo = replyingTo,
                    )
                }
            }
        }
        viewModelScope.launch {
            opened.flatMapLatest { repository.observeHeader(it) }.collect { header ->
                val group = header?.group
                if (group != null) wasGroup = true
                if (header == null && wasGroup) {
                    wasGroup = false
                    _events.trySend(ChatEvent.RemovedFromGroup)
                    return@collect
                }
                _uiState.update { state ->
                    val peer = header?.peer
                    val becameGroup = (group != null) != state.isGroup
                    if (header?.hasUnseenReaction == true && isResumed) markRead()
                    state.copy(
                        peer = peer,
                        group = group,
                        isChatMuted = header?.isMuted == true,
                        isMuted = header?.isMuted == true || (peer != null && relations.isMuted(peer.userId)),
                        composerLock = lockFor(peer, state.isBlocked),
                        timeline = if (becameGroup) buildChatTimeline(latestMessages, group != null) else state.timeline,
                    )
                }
            }
        }
        viewModelScope.launch {
            opened.flatMapLatest { repository.observeMembers(it) }.collect { members ->
                _uiState.update { it.copy(members = members.associateBy(GroupMember::userId)) }
            }
        }
        viewModelScope.launch {
            repository.currentUserId.collect { id -> _uiState.update { it.copy(currentUserId = id) } }
        }
        viewModelScope.launch {
            repository.observeRelations().collect { relations ->
                this@ChatViewModel.relations = relations
                _uiState.update { state ->
                    val peerId = state.peer?.userId
                    val blocked = peerId != null && relations.isBlocked(peerId)
                    state.copy(
                        isBlocked = blocked,
                        isMuted = state.isChatMuted || (peerId != null && relations.isMuted(peerId)),
                        composerLock = lockFor(state.peer, blocked),
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.connectionState.collect { connection ->
                _uiState.update { it.copy(connection = connection) }
            }
        }
        viewModelScope.launch {
            repository.uploadFractions.collect { fractions ->
                _uiState.update { it.copy(uploadFractions = fractions) }
            }
        }
    }

    fun onResumed() {
        isResumed = true
        _uiState.update { it.copy(today = clock.today()) }
        markRead()
    }

    fun onPaused() {
        isResumed = false
    }

    fun onToggleReaction(message: ChatMessage, emoji: String) {
        val state = _uiState.value
        if (!state.canReactTo(message)) return
        val chosen = ReactionCatalog.canonical(emoji)
        val mine = message.reactions.mineOf(state.currentUserId)
        viewModelScope.launch { repository.setReaction(message.localId, chosen.takeIf { it != mine }) }
    }

    fun onMessagesShown() = markRead()

    private fun markRead() {
        val chatId = chatId.value
        if (chatId == NO_CHAT) return
        viewModelScope.launch { runCatching { repository.markRead(chatId) } }
    }

    fun onLoadOlder() {
        val chatId = chatId.value
        val pageable = chatId != NO_CHAT && !isDraftChatId(chatId)
        if (!pageable || !_uiState.value.hasMoreHistory || historyJob?.isActive == true) return

        historyJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingHistory = true) }
            try {
                val hasMore = repository.loadOlderMessages(chatId)
                _uiState.update { it.copy(isLoadingHistory = false, hasMoreHistory = hasMore) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _uiState.update { it.copy(isLoadingHistory = false) }
                _events.trySend(ChatEvent.Failure(error.toLoadError()))
            }
        }
    }

    fun onSend(body: String) {
        val editing = _uiState.value.editing
        val replyingTo = _uiState.value.replyingTo
        val chatId = chatId.value
        _uiState.update { it.copy(editing = null, replyingTo = null) }
        viewModelScope.launch {
            if (editing != null) {
                repository.editMessage(editing.localId, body)
            } else {
                repository.sendMessage(chatId, body, replyToMessageId = replyingTo?.messageId)
            }
        }
    }

    fun onStartEditing(message: ChatMessage) {
        _uiState.update { it.copy(editing = message, replyingTo = null) }
    }

    fun onStartReply(message: ChatMessage) {
        _uiState.update { state -> if (state.canReplyTo(message)) state.copy(replyingTo = message) else state }
    }

    fun onCancelReply() {
        _uiState.update { it.copy(replyingTo = null) }
    }

    fun onRevealMessage(messageId: Long) {
        latestMessages.firstOrNull { it.messageId == messageId }?.let {
            reveal(it)
            return
        }
        val chatId = chatId.value
        if (chatId == NO_CHAT || isDraftChatId(chatId) || revealJob?.isActive == true) return
        revealJob = viewModelScope.launch {
            historyJob?.join()
            _uiState.update { it.copy(isLoadingHistory = true) }
            val found = try {
                var pages = 0
                var hasMore = _uiState.value.hasMoreHistory
                var original = repository.observeMessages(chatId).first().firstOrNull { it.messageId == messageId }
                while (original == null && hasMore && pages < REVEAL_PAGE_LIMIT) {
                    hasMore = repository.loadOlderMessages(chatId)
                    pages++
                    original = repository.observeMessages(chatId).first().firstOrNull { it.messageId == messageId }
                }
                _uiState.update { it.copy(isLoadingHistory = false, hasMoreHistory = hasMore) }
                original
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _uiState.update { it.copy(isLoadingHistory = false) }
                _events.trySend(ChatEvent.Failure(error.toLoadError()))
                return@launch
            }
            if (found == null) {
                _events.trySend(ChatEvent.QuoteNotFound)
                return@launch
            }
            uiState.first { state -> state.timeline.any { it.key == found.localId } }
            reveal(found)
        }
    }

    private fun reveal(message: ChatMessage) {
        _events.trySend(ChatEvent.Reveal(RevealRequest(message.localId, ++revealSerial)))
    }

    fun onCancelEditing() {
        _uiState.update { it.copy(editing = null) }
    }

    fun onDelete(message: ChatMessage) {
        if (_uiState.value.editing?.localId == message.localId) onCancelEditing()
        if (_uiState.value.replyingTo?.localId == message.localId) onCancelReply()
        viewModelScope.launch { repository.deleteMessage(message.localId) }
    }

    fun onRetry(message: ChatMessage) {
        viewModelScope.launch { repository.retry(message.localId) }
    }

    fun onPickPhotos(uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        onCancelEditing()
        val draft = _uiState.value.photoDraft ?: PhotoDraft(emptyList())
        val room = MAX_MESSAGE_PHOTOS - draft.items.size
        val taken = uris.take(room.coerceAtLeast(0))
        if (taken.size < uris.size) _events.trySend(ChatEvent.PhotoProblem(PhotoProblemKind.LIMIT))
        if (taken.isEmpty()) return
        val added = taken.map { uri -> PhotoDraftItem(id = nextDraftItemId++, staged = null) to uri }
        _uiState.update { state ->
            state.copy(photoDraft = (state.photoDraft ?: PhotoDraft(emptyList())).let { it.copy(items = it.items + added.map { pair -> pair.first }) })
        }
        added.forEach { (item, uri) -> preparation.trySend(item.id to uri) }
    }

    private suspend fun prepare(id: Long, uri: android.net.Uri) {
        if (_uiState.value.photoDraft?.items?.none { it.id == id } != false) return
        val staged = try {
            repository.stagePhoto(uri)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            val problem = when ((error as? VideoPreparationException)?.reason) {
                null -> PhotoProblemKind.READ_FAILED
                VideoPreparationException.Reason.UNREADABLE -> PhotoProblemKind.VIDEO_UNREADABLE
                VideoPreparationException.Reason.TOO_LONG -> PhotoProblemKind.VIDEO_TOO_LONG
                VideoPreparationException.Reason.DISK_FULL -> PhotoProblemKind.VIDEO_DISK_FULL
            }
            _events.trySend(ChatEvent.PhotoProblem(problem))
            removeDraftItem(id)
            return
        }
        var kept = false
        _uiState.update { state ->
            val draft = state.photoDraft ?: return@update state
            if (draft.items.none { it.id == id }) return@update state
            kept = true
            state.copy(photoDraft = draft.copy(items = draft.items.map { if (it.id == id) it.copy(staged = staged) else it }))
        }
        if (!kept) repository.discardStagedPhotos(listOf(staged))
        sendIfWaiting()
    }

    fun onRemoveDraftPhoto(id: Long) {
        val removed = _uiState.value.photoDraft?.items?.firstOrNull { it.id == id } ?: return
        removeDraftItem(id)
        removed.staged?.let { staged -> viewModelScope.launch { repository.discardStagedPhotos(listOf(staged)) } }
    }

    private fun removeDraftItem(id: Long) {
        _uiState.update { state ->
            val draft = state.photoDraft ?: return@update state
            val items = draft.items.filterNot { it.id == id }
            state.copy(photoDraft = if (items.isEmpty()) null else draft.copy(items = items))
        }
        if (_uiState.value.photoDraft == null) pendingCaption = null else sendIfWaiting()
    }

    fun onMoveDraftPhoto(from: Int, to: Int) {
        _uiState.update { state ->
            val draft = state.photoDraft ?: return@update state
            if (from !in draft.items.indices || to !in draft.items.indices || from == to) return@update state
            val items = draft.items.toMutableList().apply { add(to, removeAt(from)) }
            state.copy(photoDraft = draft.copy(items = items))
        }
    }

    fun onCancelPhotoDraft() {
        val draft = _uiState.value.photoDraft ?: return
        pendingCaption = null
        _uiState.update { it.copy(photoDraft = null) }
        val staged = draft.items.mapNotNull { it.staged }
        if (staged.isNotEmpty()) viewModelScope.launch { repository.discardStagedPhotos(staged) }
    }

    fun onSendPhotoDraft(caption: String) {
        val draft = _uiState.value.photoDraft ?: return
        if (draft.items.isEmpty()) return
        pendingCaption = caption
        if (!draft.isReady) {
            _uiState.update { it.copy(photoDraft = draft.copy(sendsWhenReady = true)) }
            return
        }
        sendIfWaiting()
    }

    private fun sendIfWaiting() {
        val caption = pendingCaption ?: return
        val draft = _uiState.value.photoDraft ?: return
        if (!draft.isReady) return
        pendingCaption = null
        val replyingTo = _uiState.value.replyingTo
        _uiState.update { it.copy(photoDraft = null, replyingTo = null) }
        val chatId = chatId.value
        val photos = draft.items.mapNotNull { it.staged }
        viewModelScope.launch { repository.sendPhotos(chatId, photos, caption, replyingTo?.messageId) }
    }

    fun onSavePhoto(photo: MessagePhoto) {
        viewModelScope.launch {
            try {
                photoSaver.save(photo)
                _uiState.update { it.copy(savedPhotoKeys = it.savedPhotoKeys + photo.key) }
                _events.trySend(ChatEvent.PhotoProblem(PhotoProblemKind.SAVED))
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                val problem = if (photo.video != null) PhotoProblemKind.VIDEO_SAVE_FAILED else PhotoProblemKind.SAVE_FAILED
                _events.trySend(ChatEvent.PhotoProblem(problem))
            }
        }
    }

    override fun onCleared() {
        val staged = _uiState.value.photoDraft?.items?.mapNotNull { it.staged }.orEmpty()
        if (staged.isNotEmpty()) repository.discardStagedPhotosLater(staged)
        preparation.close()
    }

    fun onToggleBlocked() {
        val peerId = _uiState.value.peer?.userId ?: return
        val blocked = _uiState.value.isBlocked
        viewModelScope.launch {
            runCatching { repository.setBlocked(peerId, !blocked) }
                .onFailure { _events.trySend(ChatEvent.Failure(it.asLoadError())) }
        }
    }

    fun onToggleMuted() {
        val state = _uiState.value
        if (state.isGroup) {
            val chatId = chatId.value
            viewModelScope.launch {
                runCatching { repository.setChatMuted(chatId, !state.isChatMuted) }
                    .onFailure { error ->
                        groupFailureOf(error, GroupOperation.MUTE)?.let { _events.trySend(ChatEvent.GroupFailed(it)) }
                    }
            }
            return
        }
        val peerId = state.peer?.userId ?: return
        val muted = state.isMuted
        viewModelScope.launch {
            runCatching {
                repository.setMuted(peerId, !muted)
                if (muted && state.isChatMuted) repository.setChatMuted(chatId.value, false)
            }.onFailure { _events.trySend(ChatEvent.Failure(it.asLoadError())) }
        }
    }

    fun onLeaveGroup() {
        val chatId = chatId.value
        viewModelScope.launch {
            try {
                wasGroup = false
                repository.leaveGroup(chatId)
                _events.trySend(ChatEvent.ChatDeleted)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                wasGroup = _uiState.value.isGroup
                groupFailureOf(error, GroupOperation.LEAVE)?.let { _events.trySend(ChatEvent.GroupFailed(it)) }
            }
        }
    }

    fun onDeleteChat() {
        val chatId = chatId.value
        wasGroup = false
        viewModelScope.launch {
            runCatching { repository.deleteChat(chatId) }
            _events.trySend(ChatEvent.ChatDeleted)
        }
    }

    private fun lockFor(peer: ChatPeer?, isBlocked: Boolean): ComposerLock = when {
        peer?.isDeleted == true -> ComposerLock.PEER_DELETED
        isBlocked -> ComposerLock.BLOCKED_BY_ME
        else -> ComposerLock.NONE
    }
}

private fun Throwable.asLoadError(): LoadError =
    (this as? Exception)?.toLoadError() ?: LoadError.UNKNOWN
