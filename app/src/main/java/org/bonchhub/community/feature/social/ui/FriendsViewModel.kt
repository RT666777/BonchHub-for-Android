package org.bonchhub.community.feature.social.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.search.SearchQuery
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.presence.data.PresenceRepository
import org.bonchhub.community.feature.presence.domain.PresenceLabel
import org.bonchhub.community.feature.presence.domain.UserPresence
import org.bonchhub.community.feature.presence.domain.presenceLabel
import org.bonchhub.community.feature.social.data.SocialRepository
import org.bonchhub.community.feature.social.data.SocialStore
import org.bonchhub.community.feature.social.domain.SocialAction
import org.bonchhub.community.feature.social.domain.SocialListKind
import org.bonchhub.community.feature.social.domain.SocialPerson
import org.bonchhub.community.feature.social.domain.SocialRequestDirection
import org.bonchhub.community.feature.social.domain.matching
import org.bonchhub.community.navigation.ProfileFriendsDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

enum class FriendsSection { FRIENDS, REQUESTS, FOLLOWERS, FOLLOWING }

enum class RequestOutcome { ACCEPTED, KEPT_AS_FOLLOWER }

@Immutable
data class FriendsUiState(
    val isSearching: Boolean = false,
    val friendsOnline: List<SocialPerson> = emptyList(),
    val friendsOthers: List<SocialPerson> = emptyList(),
    val friends: PeopleListState = PeopleListState(),
    val incoming: PeopleListState = PeopleListState(),
    val outgoing: PeopleListState = PeopleListState(),
    val followers: PeopleListState = PeopleListState(),
    val following: PeopleListState = PeopleListState(),
    val presence: Map<String, UserPresence> = emptyMap(),
    val presenceLabels: Map<String, PresenceLabel> = emptyMap(),
    val outcomes: Map<String, RequestOutcome> = emptyMap(),
    val busy: Set<String> = emptySet(),
    val incomingRequests: Int = 0,
    val isRefreshing: Boolean = false,
    val now: Instant = Instant.EPOCH,
)

sealed interface FriendsEvent {
    data class ActionFailed(val error: Exception) : FriendsEvent
}

@OptIn(FlowPreview::class)
@HiltViewModel
class FriendsViewModel @Inject constructor(
    private val social: SocialRepository,
    private val store: SocialStore,
    private val presence: PresenceRepository,
    private val clock: AppClock,
    private val accounts: AccountRepository,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val initialSection: FriendsSection =
        if (savedStateHandle.toRoute<ProfileFriendsDestination>().requests) FriendsSection.REQUESTS else FriendsSection.FRIENDS

    private fun ownList(kind: SocialListKind) = SocialPeopleList(viewModelScope) { offset, limit ->
        val me = accounts.account.first()?.userId.orEmpty()
        social.people(me, kind, offset, limit)
    }

    private fun requestList(direction: SocialRequestDirection) = SocialPeopleList(viewModelScope) { offset, limit ->
        social.requests(direction, offset, limit)
    }

    private val friends = ownList(SocialListKind.FRIENDS)
    private val followers = ownList(SocialListKind.FOLLOWERS)
    private val following = ownList(SocialListKind.FOLLOWING)
    private val incoming = requestList(SocialRequestDirection.INCOMING)
    private val outgoing = requestList(SocialRequestDirection.OUTGOING)
    private val all = listOf(friends, incoming, outgoing, followers, following)

    private val query = MutableStateFlow("")
    private val outcomes = MutableStateFlow<Map<String, RequestOutcome>>(emptyMap())
    private val busy = MutableStateFlow<Set<String>>(emptySet())
    private val refreshing = MutableStateFlow(false)

    private val shownUsers = MutableStateFlow(emptySet<String>())

    private val presenceOwner = "friends:${UUID.randomUUID()}"

    private var shownSection: FriendsSection? = null

    private val eventChannel = Channel<FriendsEvent>(1, BufferOverflow.DROP_OLDEST)
    val events: Flow<FriendsEvent> = eventChannel.receiveAsFlow()

    private val now = flow {
        while (true) {
            emit(clock.instant())
            delay(PRESENCE_TICK_MILLIS)
        }
    }

    private val lists = combine(
        friends.state,
        incoming.state,
        outgoing.state,
        followers.state,
        following.state,
    ) { friends, incoming, outgoing, followers, following -> Lists(friends, incoming, outgoing, followers, following) }

    private val marks = combine(outcomes, busy, refreshing, store.me.map { it?.incomingRequests ?: 0 }, ::Marks)

    val uiState: StateFlow<FriendsUiState> = combine(
        lists,
        query.map(SearchQuery::of).distinctUntilChanged(),
        marks,
        presence.presence,
        now,
    ) { lists, search, marks, presence, instant ->
        val friends = lists.friends.people.matching(search)
        val (online, others) = friends.partition { presence[it.userId]?.online == true }
        FriendsUiState(
            isSearching = !search.isEmpty,
            friendsOnline = online,
            friendsOthers = others,
            friends = lists.friends.copy(people = friends),
            incoming = lists.incoming.shown(search),
            outgoing = lists.outgoing.shown(search),
            followers = lists.followers.shown(search),
            following = lists.following.shown(search),
            presence = presence,
            presenceLabels = buildMap {
                friends.forEach { person ->
                    presenceLabel(presence[person.userId], instant)?.let { put(person.userId, it) }
                }
            },
            outcomes = marks.outcomes,
            busy = marks.busy,
            incomingRequests = marks.incomingRequests,
            isRefreshing = marks.isRefreshing,
            now = instant,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FriendsUiState())

    init {
        viewModelScope.launch {
            social.changes.debounce(RELOAD_DEBOUNCE_MILLIS).collect {
                all.filter { it.state.value.phase != PeoplePhase.IDLE }.forEach { it.reload() }
            }
        }

        viewModelScope.launch {
            combine(shownUsers, friends.state.map { state -> state.people.mapTo(LinkedHashSet()) { it.userId } }) { shown, friends ->
                friends + shown
            }
                .debounce(PRESENCE_SETTLE_MILLIS)
                .distinctUntilChanged()
                .collect { presence.watch(presenceOwner, it) }
        }
    }

    override fun onCleared() {
        presence.release(presenceOwner)
    }

    fun onSectionComposed(section: FriendsSection) {
        listsOf(section).forEach { list ->
            list.loadIfNeeded()
            if (query.value.isNotBlank()) list.loadAll()
        }
    }

    fun onSectionShown(section: FriendsSection) {
        val previous = shownSection
        shownSection = section
        if (section != FriendsSection.REQUESTS || previous == FriendsSection.REQUESTS) return

        val reload = if (outcomes.value.isNotEmpty()) {
            outcomes.value = emptyMap()
            incoming.retained = emptySet()
            incoming.reload()
        } else {
            null
        }
        viewModelScope.launch {
            reload?.join()
            incoming.state.first { it.phase == PeoplePhase.LOADED || it.phase == PeoplePhase.FAILED }
            store.markRequestsSeen()
        }
    }

    fun onQueryChanged(value: String) {
        query.value = value
        if (value.isNotBlank()) all.filter { it.state.value.isLoaded }.forEach { it.loadAll() }
    }

    fun onLoadMore(section: FriendsSection) {
        if (query.value.isBlank()) listsOf(section).forEach { it.loadMore() }
    }

    fun onRetry(section: FriendsSection) = listsOf(section).forEach { it.loadIfNeeded() }

    fun onRefresh() {
        if (refreshing.value) return
        refreshing.value = true
        store.refresh()
        viewModelScope.launch {
            try {
                all.filter { it.state.value.phase != PeoplePhase.IDLE }.map { it.reload() }.joinAll()
            } finally {
                refreshing.value = false
            }
        }
    }

    fun onUserShown(userId: String) = shownUsers.update { it + userId }

    fun onUserHidden(userId: String) = shownUsers.update { it - userId }

    fun perform(action: SocialAction, person: SocialPerson, section: FriendsSection) {
        val id = person.userId
        if (id in busy.value) return
        val undo = ArrayList<() -> Unit>()

        fun takeOut(list: SocialPeopleList) {
            val (removed, index) = list.remove(id) ?: return
            undo += { list.restore(removed, index) }
        }

        when {
            section == FriendsSection.REQUESTS && id in incoming &&
                (action == SocialAction.FOLLOW || action == SocialAction.DISMISS_REQUEST) -> {
                incoming.retained += id
                outcomes.update {
                    it + (id to if (action == SocialAction.FOLLOW) RequestOutcome.ACCEPTED else RequestOutcome.KEPT_AS_FOLLOWER)
                }
                undo += {
                    outcomes.update { it - id }
                    incoming.retained -= id
                }
            }
            section == FriendsSection.FRIENDS && action == SocialAction.UNFOLLOW -> takeOut(friends)
            action == SocialAction.UNFOLLOW -> {
                takeOut(outgoing)
                takeOut(following)
            }
            section == FriendsSection.FOLLOWERS &&
                (action == SocialAction.FOLLOW || action == SocialAction.REMOVE_FOLLOWER) -> takeOut(followers)
        }

        busy.update { it + id }
        viewModelScope.launch {
            try {
                val relation = applicationScope.async { social.perform(id, action) }.await()
                all.forEach { it.update(id, relation) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                undo.asReversed().forEach { it() }
                if (!error.isShownAsRateLimitAlert) eventChannel.trySend(FriendsEvent.ActionFailed(error))
            } finally {
                busy.update { it - id }
            }
        }
    }

    private fun listsOf(section: FriendsSection): List<SocialPeopleList> = when (section) {
        FriendsSection.FRIENDS -> listOf(friends)
        FriendsSection.REQUESTS -> listOf(incoming, outgoing)
        FriendsSection.FOLLOWERS -> listOf(followers)
        FriendsSection.FOLLOWING -> listOf(following)
    }

    private fun PeopleListState.shown(search: SearchQuery): PeopleListState =
        if (search.isEmpty) this else copy(people = people.matching(search))

    private data class Lists(
        val friends: PeopleListState,
        val incoming: PeopleListState,
        val outgoing: PeopleListState,
        val followers: PeopleListState,
        val following: PeopleListState,
    )

    private data class Marks(
        val outcomes: Map<String, RequestOutcome>,
        val busy: Set<String>,
        val isRefreshing: Boolean,
        val incomingRequests: Int,
    )

    private companion object {
        const val RELOAD_DEBOUNCE_MILLIS = 350L
        const val PRESENCE_SETTLE_MILLIS = 300L
        const val PRESENCE_TICK_MILLIS = 30_000L
    }
}
