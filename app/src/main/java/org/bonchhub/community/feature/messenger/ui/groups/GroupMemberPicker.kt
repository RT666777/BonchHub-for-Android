package org.bonchhub.community.feature.messenger.ui.groups

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.feature.messenger.data.MessengerRepository
import org.bonchhub.community.feature.messenger.domain.CandidateSection
import org.bonchhub.community.feature.messenger.domain.GroupCandidate
import org.bonchhub.community.feature.messenger.domain.candidateSections
import org.bonchhub.community.feature.messenger.domain.toggled
import org.bonchhub.community.feature.social.data.SocialRemoteDataSource
import org.bonchhub.community.feature.social.domain.SocialListKind
import org.bonchhub.community.feature.username.domain.Username
import org.bonchhub.community.feature.users.data.PublicUsersRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class MemberPickerState(
    val query: String = "",
    val selected: List<GroupCandidate> = emptyList(),
    val sections: List<CandidateSection> = emptyList(),
    val existingMemberIds: Set<String> = emptySet(),
    val isLoadingSuggestions: Boolean = true,
    val isSearching: Boolean = false,
    val searchFailed: Boolean = false,
) {
    val selectedIds: Set<String> get() = selected.mapTo(HashSet()) { it.userId }

    fun nameOf(userId: String): String? = selected.firstOrNull { it.userId == userId }?.name
}

class GroupMemberPicker(
    private val scope: CoroutineScope,
    private val messenger: MessengerRepository,
    private val social: SocialRemoteDataSource,
    private val directory: PublicUsersRepository,
    private val accounts: AccountRepository,
    existingMemberIds: Set<String>,
) {
    private val _state = MutableStateFlow(MemberPickerState(existingMemberIds = existingMemberIds))
    val state: StateFlow<MemberPickerState> = _state.asStateFlow()

    private val friends = MutableStateFlow<List<GroupCandidate>>(emptyList())
    private val recents = MutableStateFlow<List<GroupCandidate>>(emptyList())
    private val found = MutableStateFlow<List<GroupCandidate>>(emptyList())
    private val query = MutableStateFlow("")
    private var searchJob: Job? = null

    init {
        scope.launch {
            combine(query, friends, recents, found) { query, friends, recents, found ->
                candidateSections(query, friends, recents, found)
            }.collect { sections -> _state.update { it.copy(sections = sections) } }
        }
        scope.launch {
            val me = accounts.account.first()?.userId
            val relations = messenger.observeRelations().first()
            recents.value = messenger.observeChats().first()
                .filter { !it.isGroup && !it.isDraft && !it.peer.isDeleted }
                .map { it.peer }
                .filter { it.userId.isNotBlank() && it.userId != me && !relations.isBlocked(it.userId) }
                .distinctBy { it.userId }
                .map { GroupCandidate(it.userId, it.displayName, it.avatarUrl, it.status) }
        }
        scope.launch {
            val me = accounts.account.first()?.userId
            try {
                if (me != null) {
                    friends.value = social.people(me, SocialListKind.FRIENDS, offset = 0, limit = FRIENDS_LIMIT).users
                        .filter { it.userId != me }
                        .map { person ->
                            GroupCandidate(
                                userId = person.userId,
                                name = person.name?.trim()?.takeIf { it.isNotEmpty() } ?: person.username.orEmpty(),
                                avatarUrl = person.avatarUrl?.takeIf { it.isNotBlank() },
                                subtitle = person.username?.takeIf { it.isNotBlank() }?.let(Username::display),
                                username = person.username,
                            )
                        }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
            } finally {
                _state.update { it.copy(isLoadingSuggestions = false) }
            }
        }
    }

    fun onQueryChanged(value: String) {
        if (value == _state.value.query) return
        _state.update { it.copy(query = value) }
        query.value = value
        searchJob?.cancel()
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            found.value = emptyList()
            _state.update { it.copy(isSearching = false, searchFailed = false) }
            return
        }
        _state.update { it.copy(isSearching = true, searchFailed = false) }
        searchJob = scope.launch {
            delay(SEARCH_DEBOUNCE_MILLIS)
            try {
                found.value = directory.fetchPage(1, trimmed).users.map { user ->
                    GroupCandidate(
                        userId = user.userId,
                        name = user.displayName,
                        avatarUrl = user.avatarUrl,
                        subtitle = user.username?.let(Username::display) ?: user.status,
                        username = user.username,
                    )
                }
                _state.update { it.copy(isSearching = false) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                found.value = emptyList()
                _state.update { it.copy(isSearching = false, searchFailed = true) }
            }
        }
    }

    fun toggle(candidate: GroupCandidate) {
        _state.update { it.copy(selected = it.selected.toggled(candidate, it.existingMemberIds)) }
    }

    fun setExistingMembers(userIds: Set<String>) {
        _state.update { state ->
            state.copy(existingMemberIds = userIds, selected = state.selected.filterNot { it.userId in userIds })
        }
    }

    fun deselect(userIds: Collection<String>) {
        val ids = userIds.toSet()
        _state.update { state -> state.copy(selected = state.selected.filterNot { it.userId in ids }) }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MILLIS = 300L
        const val FRIENDS_LIMIT = 100
    }
}

class GroupMemberPickerFactory @Inject constructor(
    private val messenger: MessengerRepository,
    private val social: SocialRemoteDataSource,
    private val directory: PublicUsersRepository,
    private val accounts: AccountRepository,
) {
    fun create(scope: CoroutineScope, existingMemberIds: Set<String> = emptySet()): GroupMemberPicker =
        GroupMemberPicker(scope, messenger, social, directory, accounts, existingMemberIds)
}
