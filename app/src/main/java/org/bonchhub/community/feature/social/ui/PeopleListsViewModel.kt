package org.bonchhub.community.feature.social.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.feature.social.data.SocialRepository
import org.bonchhub.community.feature.social.domain.SocialAction
import org.bonchhub.community.feature.social.domain.SocialListKind
import org.bonchhub.community.feature.social.domain.SocialPerson
import org.bonchhub.community.feature.social.domain.afterAction
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import javax.inject.Inject

@Immutable
data class PeopleListsUiState(
    val initial: SocialListKind,
    val friends: PeopleListState = PeopleListState(),
    val followers: PeopleListState = PeopleListState(),
    val following: PeopleListState = PeopleListState(),
    val busy: Set<String> = emptySet(),
) {
    fun list(kind: SocialListKind): PeopleListState = when (kind) {
        SocialListKind.FRIENDS -> friends
        SocialListKind.FOLLOWERS -> followers
        SocialListKind.FOLLOWING -> following
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PeopleListsViewModel @Inject constructor(
    private val social: SocialRepository,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) : ViewModel() {
    private class Session(val initial: SocialListKind, val scope: CoroutineScope, fetch: (SocialListKind) -> SocialPeopleList) {
        val lists: Map<SocialListKind, SocialPeopleList> = SocialListKind.entries.associateWith(fetch)
        val busy = MutableStateFlow<Set<String>>(emptySet())
    }

    private val session = MutableStateFlow<Session?>(null)

    private val eventChannel = Channel<Exception>(1, BufferOverflow.DROP_OLDEST)

    val failures: Flow<Exception> = eventChannel.receiveAsFlow()

    val uiState: StateFlow<PeopleListsUiState?> = session.flatMapLatest { session ->
        if (session == null) {
            flowOf(null)
        } else {
            combine(
                session.lists.getValue(SocialListKind.FRIENDS).state,
                session.lists.getValue(SocialListKind.FOLLOWERS).state,
                session.lists.getValue(SocialListKind.FOLLOWING).state,
                session.busy,
            ) { friends, followers, following, busy ->
                PeopleListsUiState(session.initial, friends, followers, following, busy)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun open(userId: String, initial: SocialListKind) {
        if (userId.isEmpty() || session.value != null) return
        val scope = viewModelScope + Job(viewModelScope.coroutineContext[Job])
        val opened = Session(initial, scope) { kind ->
            SocialPeopleList(scope) { offset, limit -> social.people(userId, kind, offset, limit) }
        }
        session.value = opened
        scope.launch {
            social.changes.collect { change ->
                if (change.peerUserId == null || change.peerUserId !in opened.busy.value) {
                    opened.lists.values.filter { it.state.value.phase != PeoplePhase.IDLE }.forEach { it.reload() }
                }
            }
        }
    }

    fun close() {
        session.value?.scope?.cancel()
        session.value = null
    }

    fun onListComposed(kind: SocialListKind) {
        session.value?.lists?.get(kind)?.loadIfNeeded()
    }

    fun onLoadMore(kind: SocialListKind) {
        session.value?.lists?.get(kind)?.loadMore()
    }

    fun perform(action: SocialAction, person: SocialPerson) {
        val opened = session.value ?: return
        val id = person.userId
        if (id in opened.busy.value) return
        val lists = opened.lists.values
        val previous = person.relation
        previous?.let { relation -> lists.forEach { it.update(id, relation.afterAction(action)) } }
        opened.busy.update { it + id }
        opened.scope.launch {
            try {
                val relation = applicationScope.async { social.perform(id, action) }.await()
                lists.forEach { it.update(id, relation) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                previous?.let { relation -> lists.forEach { it.update(id, relation) } }
                if (!error.isShownAsRateLimitAlert) eventChannel.trySend(error)
            } finally {
                opened.busy.update { it - id }
            }
        }
    }
}
