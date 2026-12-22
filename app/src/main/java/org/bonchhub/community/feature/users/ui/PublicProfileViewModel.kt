package org.bonchhub.community.feature.users.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.core.ui.LoadTrigger
import org.bonchhub.community.core.ui.ScreenLoader
import org.bonchhub.community.core.ui.toLoadError
import org.bonchhub.community.feature.messenger.data.MessengerRepository
import org.bonchhub.community.feature.presence.data.PresenceRepository
import org.bonchhub.community.feature.presence.domain.PresenceLabel
import org.bonchhub.community.feature.presence.domain.presenceLabel
import org.bonchhub.community.feature.social.data.SocialRepository
import org.bonchhub.community.feature.social.domain.FollowCircle
import org.bonchhub.community.feature.social.domain.FollowEntry
import org.bonchhub.community.feature.social.domain.SocialAction
import org.bonchhub.community.feature.social.domain.SocialCounts
import org.bonchhub.community.feature.social.domain.followCircle
import org.bonchhub.community.feature.social.domain.isFollowing
import org.bonchhub.community.feature.username.domain.UsernameDirectory
import org.bonchhub.community.feature.users.data.PublicUsersRepository
import org.bonchhub.community.feature.users.domain.PublicUser
import org.bonchhub.community.navigation.PublicProfileDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

@Immutable
data class PublicProfileUiState(
    val user: PublicUser? = null,
    val status: LoadStatus = LoadStatus(),
    val isSelf: Boolean = false,
    val presence: PresenceLabel? = null,
    val actions: ProfileActions? = null,
    val counts: SocialCounts? = null,
)

@Immutable
data class ProfileActions(
    val isMuted: Boolean = false,
    val isBlocked: Boolean = false,
    val chatId: Long? = null,
    val isUpdatingMute: Boolean = false,
    val isUpdatingBlock: Boolean = false,
    val isDeletingChat: Boolean = false,
    val follow: FollowCircle? = null,
    val hasIncomingRequest: Boolean = false,
) {
    val isBusyWithChat: Boolean get() = isDeletingChat
}

sealed interface PublicProfileEvent {
    data class ActionFailed(val error: LoadError) : PublicProfileEvent

    data class FollowFailed(val error: Exception) : PublicProfileEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PublicProfileViewModel @Inject constructor(
    private val repository: PublicUsersRepository,
    private val usernames: UsernameDirectory,
    private val messenger: MessengerRepository,
    private val presenceRepository: PresenceRepository,
    private val social: SocialRepository,
    private val clock: AppClock,
    accounts: AccountRepository,
    @ApplicationScope private val applicationScope: CoroutineScope,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<PublicProfileDestination>()

    private val loader = ScreenLoader(viewModelScope)

    private val profile = MutableStateFlow(
        if (route.userId.isNotEmpty()) {
            repository.peekProfile(route.userId)
        } else {
            usernames.peek(route.username)
        },
    )

    private val userId = MutableStateFlow(route.userId.ifEmpty { profile.value?.userId.orEmpty() })

    private val busy = MutableStateFlow(ProfileActions())

    private val presenceOwner = "public-profile:${UUID.randomUUID()}"

    private val eventChannel = Channel<PublicProfileEvent>(1, BufferOverflow.DROP_OLDEST)
    val events: Flow<PublicProfileEvent> = eventChannel.receiveAsFlow()

    private val now: Flow<Instant> = flow {
        while (true) {
            emit(clock.instant())
            delay(PRESENCE_TICK_MILLIS)
        }
    }

    private val presenceLabel: Flow<PresenceLabel?> = combine(
        userId.flatMapLatest { id ->
            if (id.isEmpty()) flowOf(null) else presenceRepository.presence.map { it[id] }
        }.distinctUntilChanged(),
        now,
    ) { presence, instant -> presenceLabel(presence, instant) }
        .distinctUntilChanged()

    private val socialEntry: Flow<FollowEntry?> = userId.flatMapLatest { id ->
        if (id.isEmpty()) flowOf(null) else social.entry(id)
    }

    private val signedInAs: Flow<String?> = accounts.account.map { it?.userId }.distinctUntilChanged()

    private val actions: Flow<ProfileActions?> = combine(signedInAs, userId) { me, id -> me to id }
        .flatMapLatest { (me, id) ->
            if (me == null || id.isEmpty() || me == id) {
                flowOf(null)
            } else {
                combine(
                    messenger.observeRelations(),
                    messenger.observeChatWithPeer(id),
                    busy,
                    socialEntry,
                ) { relations, chatId, inFlight, entry ->
                    inFlight.copy(
                        isMuted = relations.isMuted(id),
                        isBlocked = relations.isBlocked(id),
                        chatId = chatId,
                        follow = followCircle(entry),
                        hasIncomingRequest = entry?.summary?.relation?.hasIncomingRequest == true,
                    )
                }
            }
        }

    val uiState: StateFlow<PublicProfileUiState> = combine(
        combine(profile, userId, loader.status, signedInAs, ::ProfileParts),
        presenceLabel,
        actions,
        socialEntry,
    ) { parts, presence, actions, entry ->
        val isSelf = parts.userId.isNotEmpty() && parts.signedInAs == parts.userId
        PublicProfileUiState(
            user = parts.profile,
            status = parts.status,
            isSelf = isSelf,
            presence = presence,
            actions = actions,
            counts = if (isSelf) null else entry?.summary?.counts,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PublicProfileUiState(user = profile.value),
    )

    init {
        load(if (profile.value == null) LoadTrigger.INITIAL else LoadTrigger.BACKGROUND)

        viewModelScope.launch {
            userId.collect { id ->
                presenceRepository.watch(presenceOwner, if (id.isEmpty()) emptySet() else setOf(id))
            }
        }

        viewModelScope.launch {
            combine(userId, signedInAs) { id, me -> id to me }
                .distinctUntilChanged()
                .collectLatest { (id, me) ->
                    if (id.isNotEmpty() && id != me) social.refreshSummary(id)
                }
        }

        viewModelScope.launch {
            if (signedInAs.first() != null) {
                try {
                    messenger.refreshRelations()
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                }
            }
        }
    }

    fun onRefresh() = load(LoadTrigger.USER)

    fun onRetry() = load(LoadTrigger.USER)

    fun onToggleMuted() {
        val state = uiState.value.actions ?: return
        if (state.isUpdatingMute || state.isBusyWithChat) return
        act(
            mark = { it.copy(isUpdatingMute = true) },
            clear = { it.copy(isUpdatingMute = false) },
        ) { id -> messenger.setMuted(id, !state.isMuted) }
    }

    fun onToggleBlocked() {
        val state = uiState.value.actions ?: return
        if (state.isUpdatingBlock || state.isBusyWithChat) return
        act(
            mark = { it.copy(isUpdatingBlock = true) },
            clear = { it.copy(isUpdatingBlock = false) },
        ) { id ->
            messenger.setBlocked(id, !state.isBlocked)
            viewModelScope.launch { social.refreshSummary(id) }
        }
    }

    fun onToggleFollow() {
        val id = userId.value.takeIf { it.isNotEmpty() } ?: return
        val circle = uiState.value.actions?.follow ?: return
        if (!circle.enabled || circle.isBusy) return
        val target = !circle.isFollowing
        applicationScope.launch {
            try {
                social.setFollowing(id, target)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                if (!error.isShownAsRateLimitAlert) eventChannel.trySend(PublicProfileEvent.FollowFailed(error))
            }
        }
    }

    fun onDismissRequest() {
        val id = userId.value.takeIf { it.isNotEmpty() } ?: return
        val state = uiState.value.actions ?: return
        if (!state.hasIncomingRequest || state.follow?.isBusy == true) return
        applicationScope.launch {
            try {
                social.perform(id, SocialAction.DISMISS_REQUEST)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                if (!error.isShownAsRateLimitAlert) eventChannel.trySend(PublicProfileEvent.FollowFailed(error))
            }
        }
    }

    fun onDeleteChat() {
        val state = uiState.value.actions ?: return
        val chatId = state.chatId ?: return
        if (state.isBusyWithChat) return
        act(
            mark = { it.copy(isDeletingChat = true) },
            clear = { it.copy(isDeletingChat = false) },
        ) {
            try {
                messenger.deleteChat(chatId)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
            }
        }
    }

    override fun onCleared() {
        presenceRepository.release(presenceOwner)
    }

    private fun act(
        mark: (ProfileActions) -> ProfileActions,
        clear: (ProfileActions) -> ProfileActions,
        request: suspend (userId: String) -> Unit,
    ) {
        val id = userId.value.takeIf { it.isNotEmpty() } ?: return
        busy.update(mark)
        viewModelScope.launch {
            try {
                request(id)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                if (!error.isShownAsRateLimitAlert) {
                    eventChannel.trySend(PublicProfileEvent.ActionFailed(error.toLoadError()))
                }
            } finally {
                busy.update(clear)
            }
        }
    }

    private fun load(trigger: LoadTrigger) {
        loader.load(trigger, hasContent = profile.value != null) {
            val answer = userId.value
                .takeIf { it.isNotEmpty() }
                ?.let { repository.fetchProfile(it) }
                ?: usernames.profile(route.username)

            profile.value = answer
            answer?.userId?.takeIf { it.isNotEmpty() }?.let { userId.value = it }
        }
    }

    private data class ProfileParts(
        val profile: PublicUser?,
        val userId: String,
        val status: LoadStatus,
        val signedInAs: String?,
    )

    private companion object {
        const val PRESENCE_TICK_MILLIS = 30_000L
    }
}
