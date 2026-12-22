package org.bonchhub.community.feature.teacherchats.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.core.ui.LoadTrigger
import org.bonchhub.community.core.ui.ScreenLoader
import org.bonchhub.community.core.ui.toLoadError
import android.net.Uri
import org.bonchhub.community.feature.teacherchats.data.AttachmentReader
import org.bonchhub.community.feature.teacherchats.data.TeacherAttachment
import org.bonchhub.community.feature.teacherchats.data.LetterOutcomeUnknownException
import org.bonchhub.community.feature.teacherchats.data.TeacherChatsRepository
import org.bonchhub.community.feature.teacherchats.domain.TeacherLetter
import org.bonchhub.community.feature.teacherchats.domain.TeacherRecipient
import org.bonchhub.community.feature.teacherchats.domain.TeacherThread
import org.bonchhub.community.navigation.TeacherComposeDestination
import org.bonchhub.community.navigation.TeacherThreadDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.bonchhub.community.core.time.NoDate
import java.time.LocalDate
import javax.inject.Inject

@Immutable
data class TeacherThreadsUiState(
    val threads: List<TeacherThread>? = null,
    val isSignedIn: Boolean = false,
    val status: LoadStatus = LoadStatus(),
    val today: LocalDate = NoDate,
)

sealed interface TeacherChatsEvent {
    data class Failure(val error: LoadError) : TeacherChatsEvent

    data object LetterMaybeSent : TeacherChatsEvent
}

@HiltViewModel
class TeacherThreadsViewModel @Inject constructor(
    private val repository: TeacherChatsRepository,
    private val accounts: AccountRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val loader = ScreenLoader(viewModelScope)

    private val userId = accounts.account.map { it?.userId }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val threads: Flow<List<TeacherThread>?> = userId.flatMapLatest { id ->
        if (id == null) flowOf(null) else repository.observeThreads(id)
    }

    val uiState: StateFlow<TeacherThreadsUiState> = combine(
        threads,
        accounts.isLinked,
        loader.status,
    ) { threads, isSignedIn, status ->
        TeacherThreadsUiState(
            threads = threads,
            isSignedIn = isSignedIn,
            status = status,
            today = clock.today(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TeacherThreadsUiState(today = clock.today()),
    )

    init {
        viewModelScope.launch {
            if (userId.first() != null) repository.primeDirectory()
        }
    }

    fun onOpened() {
        viewModelScope.launch {
            val id = userId.first() ?: return@launch
            val cached = repository.mailbox.peek(id)
            when {
                cached == null -> load(LoadTrigger.INITIAL)
                !repository.isMailboxFresh(id) -> load(LoadTrigger.BACKGROUND)
            }
        }
    }

    fun onRefresh() = load(LoadTrigger.USER)

    fun onRetry() = load(LoadTrigger.INITIAL)

    private fun load(trigger: LoadTrigger) {
        viewModelScope.launch {
            val id = userId.first() ?: return@launch
            loader.load(trigger, hasContent = uiState.value.threads?.isNotEmpty() == true) {
                repository.refresh(id)
            }
        }
    }
}

@Immutable
data class TeacherThreadUiState(
    val thread: TeacherThread? = null,
    val today: LocalDate = NoDate,
    val loadingBodies: Set<String> = emptySet(),
    val hasSettled: Boolean = false,
    val recipients: List<TeacherRecipient> = emptyList(),
) {
    val replyTo: TeacherRecipient?
        get() = thread?.counterparty?.recipientId?.let { id ->
            recipients.firstOrNull { it.id == id }
        }
}

@HiltViewModel
class TeacherThreadViewModel @Inject constructor(
    private val repository: TeacherChatsRepository,
    private val accounts: AccountRepository,
    private val clock: AppClock,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val threadId = savedStateHandle.toRoute<TeacherThreadDestination>().threadId
    private val loadingBodies = MutableStateFlow<Set<String>>(emptySet())
    private val settled = MutableStateFlow(false)

    private val userId = accounts.account.map { it?.userId }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<TeacherThreadUiState> = combine(
        userId.flatMapLatest { id ->
            if (id == null) flowOf(null) else repository.observeThreads(id)
        },
        userId.flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else {
                repository.mailbox.observe(id).map { it?.recipients.orEmpty() }
            }
        },
        loadingBodies,
        settled,
    ) { threads, recipients, loading, settled ->
        TeacherThreadUiState(
            thread = threads?.firstOrNull { it.id == threadId },
            today = clock.today(),
            loadingBodies = loading,
            hasSettled = settled || threads != null,
            recipients = recipients,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TeacherThreadUiState(today = clock.today()),
    )

    init {
        viewModelScope.launch {
            val id = userId.first() ?: return@launch
            repository.primeDirectory()
            try {
                repository.refreshIfNeeded(id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
            } finally {
                settled.value = true
            }
        }
        loadMissingBodies()
    }

    private fun loadMissingBodies() {
        viewModelScope.launch {
            val id = userId.first() ?: return@launch
            val thread = uiState.first { it.thread != null }.thread ?: return@launch
            settled.value = true

            thread.letters
                .asReversed()
                .filter { it.needsBody }
                .take(MAX_BODIES_PER_VISIT)
                .forEach { letter -> fetchBody(id, letter) }
        }
    }

    fun onLetterOpened(letter: TeacherLetter) {
        if (!letter.needsBody || letter.id in loadingBodies.value) return
        viewModelScope.launch {
            val id = userId.first() ?: return@launch
            fetchBody(id, letter)
        }
    }

    private suspend fun fetchBody(userId: String, letter: TeacherLetter) {
        loadingBodies.update { it + letter.id }
        runCatching { repository.loadBody(userId, letter) }
        loadingBodies.update { it - letter.id }
    }

    private companion object {
        const val MAX_BODIES_PER_VISIT = 12
    }
}

@Immutable
data class TeacherComposeUiState(
    val recipients: List<TeacherRecipient> = emptyList(),
    val isSending: Boolean = false,
    val sentTo: String? = null,
)

@HiltViewModel
class TeacherComposeViewModel @Inject constructor(
    private val repository: TeacherChatsRepository,
    private val accounts: AccountRepository,
    private val attachments: AttachmentReader,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    suspend fun readAttachments(uris: List<Uri>): List<TeacherAttachment> = attachments.read(uris)

    val initialRecipientId: String =
        savedStateHandle.toRoute<TeacherComposeDestination>().recipientId

    private val isSending = MutableStateFlow(false)
    private val sentTo = MutableStateFlow<String?>(null)

    private val _events = Channel<TeacherChatsEvent>(Channel.BUFFERED, BufferOverflow.DROP_OLDEST)
    val events: Flow<TeacherChatsEvent> = _events.receiveAsFlow()

    private val userId = accounts.account.map { it?.userId }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<TeacherComposeUiState> = combine(
        userId.flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else {
                repository.mailbox.observe(id).map { it?.recipients.orEmpty() }
            }
        },
        isSending,
        sentTo,
    ) { recipients, sending, sent ->
        TeacherComposeUiState(recipients = recipients, isSending = sending, sentTo = sent)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TeacherComposeUiState(),
    )

    fun onSend(
        recipient: TeacherRecipient,
        title: String,
        text: String,
        files: List<TeacherAttachment>,
    ) {
        if (isSending.value) return
        viewModelScope.launch {
            val id = userId.first() ?: return@launch
            isSending.value = true
            try {
                repository.send(id, recipient.id, title.trim(), text.trim(), files)
                sentTo.value = recipient.name
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: LetterOutcomeUnknownException) {
                _events.trySend(TeacherChatsEvent.LetterMaybeSent)
            } catch (error: Exception) {
                _events.trySend(TeacherChatsEvent.Failure(error.toLoadError()))
            } finally {
                isSending.value = false
            }
        }
    }
}
