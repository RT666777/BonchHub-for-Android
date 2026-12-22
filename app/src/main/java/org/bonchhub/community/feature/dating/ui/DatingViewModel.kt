package org.bonchhub.community.feature.dating.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.R
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.report.ReportRequest
import org.bonchhub.community.core.report.ReportsRemoteDataSource
import org.bonchhub.community.feature.dating.data.DatingRepository
import org.bonchhub.community.feature.dating.data.DatingState
import org.bonchhub.community.feature.dating.data.StoredWizard
import org.bonchhub.community.feature.dating.data.needsDatingMessage
import org.bonchhub.community.feature.dating.domain.DatingFilters
import org.bonchhub.community.feature.dating.domain.DatingIncomingLike
import org.bonchhub.community.feature.dating.domain.DatingLikeTarget
import org.bonchhub.community.feature.dating.domain.DatingMatch
import org.bonchhub.community.feature.dating.domain.DatingProfile
import org.bonchhub.community.feature.dating.domain.DatingSentLike
import org.bonchhub.community.feature.messenger.data.MessengerRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import javax.inject.Inject

sealed interface DatingEvent {
    data class Message(@param:StringRes val text: Int, val args: List<Any> = emptyList()) : DatingEvent
    data class Failure(val error: Throwable) : DatingEvent

    data class OpenChat(val peerUserId: String) : DatingEvent

    data object Close : DatingEvent
}

@Immutable
data class DatingLikeDraft(
    val profile: DatingProfile,
    val target: DatingLikeTarget,
    val isSending: Boolean = false,
    val isSent: Boolean = false,
    val error: Throwable? = null,
)

@HiltViewModel
class DatingViewModel @Inject constructor(
    private val repository: DatingRepository,
    private val reports: ReportsRemoteDataSource,
    private val messenger: MessengerRepository,
    @param:ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    val state: StateFlow<DatingState> = repository.state

    val wizard: StateFlow<StoredWizard> = repository.wizard

    private val eventChannel = Channel<DatingEvent>(Channel.BUFFERED)
    val events: Flow<DatingEvent> = eventChannel.receiveAsFlow()

    private val mutableLike = MutableStateFlow<DatingLikeDraft?>(null)
    val likeDraft: StateFlow<DatingLikeDraft?> = mutableLike.asStateFlow()

    private val mutableBusy = MutableStateFlow<Set<String>>(emptySet())

    val busy: StateFlow<Set<String>> = mutableBusy.asStateFlow()

    init {
        viewModelScope.launch { repository.start() }
    }

    fun refresh() {
        viewModelScope.launch { repository.start() }
    }

    fun retry() {
        viewModelScope.launch { repository.retry() }
    }

    fun setFilters(filters: DatingFilters) = repository.setFilters(filters)

    fun reloadDeck() {
        viewModelScope.launch { repository.reloadDeck() }
    }

    fun skip(profile: DatingProfile) {
        if (mutableLike.value != null) return
        repository.skip(profile)
    }

    fun undoSkip() = repository.undoSkip()

    fun showSkippedAgain() = act { repository.showSkippedAgain() }

    fun requestLike(profile: DatingProfile, target: DatingLikeTarget) {
        val state = repository.state.value
        if (state.deck.firstOrNull()?.id != profile.id) return
        val quota = state.quota
        if (quota != null && quota.isExhausted) {
            eventChannel.trySend(DatingEvent.Message(R.string.dating_quota_toast, listOf(resetTimeText(quota.resetsAt))))
            return
        }
        mutableLike.value = DatingLikeDraft(profile, target)
    }

    fun sendLike(comment: String) {
        val draft = mutableLike.value ?: return
        if (draft.isSending || draft.isSent) return
        mutableLike.value = draft.copy(isSending = true, error = null)
        viewModelScope.launch {
            try {
                repository.like(draft.profile, draft.target, comment.trim().takeIf { it.isNotEmpty() })
                mutableLike.update { it?.copy(isSending = false, isSent = true) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                mutableLike.update { it?.copy(isSending = false, error = error.takeIf { e -> e.needsDatingMessage }) }
            }
        }
    }

    fun finishLike() {
        val draft = mutableLike.value ?: return
        mutableLike.value = null
        if (draft.isSent) repository.completeLike(draft.profile.id)
    }

    fun markLikesSeen() = repository.markLikesSeen()

    fun reloadLikes() {
        viewModelScope.launch { repository.reloadLikes() }
    }

    suspend fun reloadLikesNow() = repository.reloadLikes()

    fun reloadConnections() {
        viewModelScope.launch { repository.reloadConnections() }
    }

    fun respond(like: DatingIncomingLike) = busyWhile("respond") {
        try {
            repository.respond(like)
            eventChannel.send(DatingEvent.Close)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            report(error)
        }
    }

    fun dismiss(like: DatingIncomingLike, closePage: Boolean = false) {
        repository.dismiss(like)
        if (closePage) eventChannel.trySend(DatingEvent.Close)
    }

    fun withdraw(like: DatingSentLike, closePage: Boolean = false) {
        if (closePage) eventChannel.trySend(DatingEvent.Close)
        appScope.launch {
            try {
                repository.withdraw(like)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                report(error)
            }
        }
    }

    fun dismissMatch() = repository.dismissPresentedMatch()

    fun sendFirstMessageIfNeeded(match: DatingMatch) {
        val comment = match.comment?.takeIf { it.isNotBlank() } ?: return
        if (!match.startedByMe || !firstMessagesSent.add(match.id)) return
        appScope.launch {
            runCatching {
                val chatId = messenger.openDirectChat(match.peerUserId)
                messenger.sendMessage(chatId, comment)
            }
        }
    }

    fun openChat(peerUserId: String) = busyWhile("chat") {
        if (prepareChat(peerUserId)) {
            eventChannel.send(DatingEvent.OpenChat(peerUserId))
        } else {
            eventChannel.send(DatingEvent.Message(R.string.dating_chat_failed))
        }
    }

    suspend fun prepareChat(peerUserId: String): Boolean = try {
        messenger.openDirectChat(peerUserId)
        true
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        false
    }

    fun block(profile: DatingProfile, closePage: Boolean = false) = act {
        repository.block(profile)
        eventChannel.send(DatingEvent.Message(R.string.dating_blocked_toast))
        if (closePage) eventChannel.send(DatingEvent.Close)
    }

    fun unblock(profile: DatingProfile) = busyWhile("unblock:${profile.id}") {
        try {
            repository.unblock(profile)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            report(error)
        }
    }

    fun loadBlocked() {
        viewModelScope.launch { repository.loadBlocked() }
    }

    fun report(profile: DatingProfile, description: String, screen: String, leavesDeck: Boolean) = act {
        reports.create(
            ReportRequest(
                subject = REPORT_SUBJECT,
                description = description,
                locationType = "dating_profile",
                locationId = profile.id,
                metadata = buildJsonObject {
                    put("profile_user_id", JsonPrimitive(profile.id))
                    put("first_name", JsonPrimitive(profile.firstName))
                    put("screen", JsonPrimitive(screen))
                },
            ),
        )
        if (leavesDeck) repository.reported(profile)
        eventChannel.send(DatingEvent.Message(R.string.dating_report_sent))
    }

    fun setVisible(visible: Boolean) = busyWhile("paused") {
        try {
            repository.setPaused(!visible)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            report(error)
        }
    }

    fun setHidesFromClassmates(hides: Boolean) = busyWhile("classmates") {
        val content = repository.state.value.own?.content ?: return@busyWhile
        try {
            repository.update(content.copy(hidesFromClassmates = hides))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            report(error)
        }
    }

    fun deleteProfile() = busyWhile("delete") {
        try {
            repository.deleteProfile()
            eventChannel.send(DatingEvent.Close)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            report(error)
        }
    }

    private fun act(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                report(error)
            }
        }
    }

    private fun busyWhile(key: String, block: suspend () -> Unit) {
        if (key in mutableBusy.value) return
        mutableBusy.update { it + key }
        viewModelScope.launch {
            try {
                block()
            } finally {
                mutableBusy.update { it - key }
            }
        }
    }

    private suspend fun report(error: Throwable) {
        if (error.needsDatingMessage) eventChannel.send(DatingEvent.Failure(error))
    }

    private companion object {
        val firstMessagesSent: MutableSet<String> = java.util.Collections.synchronizedSet(mutableSetOf())

        const val REPORT_SUBJECT = "Жалоба на анкету знакомств"
    }
}
