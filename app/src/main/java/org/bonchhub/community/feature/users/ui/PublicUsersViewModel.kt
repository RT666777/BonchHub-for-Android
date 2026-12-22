package org.bonchhub.community.feature.users.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.toLoadError
import org.bonchhub.community.feature.presence.data.PresenceRepository
import org.bonchhub.community.feature.presence.domain.RosterName
import org.bonchhub.community.feature.presence.domain.UserPresence
import org.bonchhub.community.feature.presence.domain.onlineShortNames
import org.bonchhub.community.feature.users.data.PublicUsersRepository
import org.bonchhub.community.feature.users.domain.PublicUser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

private const val SEARCH_DEBOUNCE_MS = 350L

private const val PRESENCE_SETTLE_MS = 150L

@Immutable
data class PublicUsersUiState(
    val users: List<PublicUser> = emptyList(),
    val query: String = "",
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    val hasMore: Boolean = true,
    val error: LoadError? = null,
    val hasLoadedOnce: Boolean = false,
    val presence: Map<String, UserPresence> = emptyMap(),
    val online: List<PublicUser> = emptyList(),
    val onlineLabels: Map<String, String> = emptyMap(),
)

@HiltViewModel
class PublicUsersViewModel @Inject constructor(
    private val repository: PublicUsersRepository,
    private val presence: PresenceRepository,
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val state = MutableStateFlow(PublicUsersUiState())

    private val presenceOwner = "public-users:${UUID.randomUUID()}"

    private val shownUsers = MutableStateFlow(emptySet<String>())

    private var page = 1
    private var loadJob: Job? = null

    val uiState: StateFlow<PublicUsersUiState> = combine(
        state,
        query,
        presence.presence,
        presence.roster,
    ) { state, query, presence, roster ->
        state.copy(
            query = query,
            presence = presence,
            online = roster,
            onlineLabels = onlineShortNames(
                roster.map { RosterName(it.userId, it.firstName, it.lastName, fallback = it.displayName) },
            ),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PublicUsersUiState(),
    )

    init {
        viewModelScope.launch {
            repository.readFirstPage()?.let { cached ->
                if (state.value.users.isEmpty()) {
                    state.update {
                        it.copy(
                            users = cached.users,
                            hasMore = cached.hasMore,
                            hasLoadedOnce = true,
                        )
                    }
                    page = 2
                }
            }
        }

        @OptIn(FlowPreview::class)
        viewModelScope.launch {
            query
                .debounce(SEARCH_DEBOUNCE_MS)
                .map { it.trim() }
                .distinctUntilChanged()
                .collect { reload(isRefresh = false) }
        }

        @OptIn(FlowPreview::class)
        viewModelScope.launch {
            shownUsers
                .debounce(PRESENCE_SETTLE_MS)
                .distinctUntilChanged()
                .collect { presence.watch(presenceOwner, it) }
        }
        presence.openRoster(presenceOwner)
    }

    fun onUserShown(userId: String) {
        shownUsers.update { it + userId }
    }

    fun onUserHidden(userId: String) {
        shownUsers.update { it - userId }
    }

    override fun onCleared() {
        presence.release(presenceOwner)
        presence.closeRoster(presenceOwner)
    }

    fun onQueryChanged(value: String) {
        query.value = value
    }

    fun onRefresh() {
        reload(isRefresh = true)
        presence.refreshRoster()
    }

    fun onRetry() = reload(isRefresh = false)

    fun onLoadMore() {
        val current = state.value
        if (!current.hasMore || loadJob?.isActive == true) return

        loadJob = viewModelScope.launch {
            state.update { it.copy(isLoadingMore = true, error = null) }
            try {
                val result = repository.fetchPage(page, query.value.trim().ifBlank { null })
                val existing = state.value.users.map { it.userId }.toSet()
                state.update { previous ->
                    previous.copy(
                        users = previous.users + result.users.filterNot { it.userId in existing },
                        hasMore = result.hasMore,
                        isLoadingMore = false,
                    )
                }
                page += 1
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                state.update { it.copy(isLoadingMore = false, error = error.toLoadError()) }
            }
        }
    }

    private fun reload(isRefresh: Boolean) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            page = 1
            state.update {
                it.copy(
                    isLoading = it.users.isEmpty(),
                    isRefreshing = isRefresh,
                    error = null,
                )
            }
            try {
                val result = repository.fetchPage(1, query.value.trim().ifBlank { null })
                state.update {
                    it.copy(
                        users = result.users,
                        hasMore = result.hasMore,
                        isLoading = false,
                        isRefreshing = false,
                        hasLoadedOnce = true,
                    )
                }
                page = 2
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                state.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = error.toLoadError(),
                    )
                }
            }
        }
    }
}
