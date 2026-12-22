package org.bonchhub.community.feature.search.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.feature.search.data.SEARCH_RECENTS_SHOWN
import org.bonchhub.community.feature.search.data.SearchCatalogSource
import org.bonchhub.community.feature.search.data.SearchHistoryStore
import org.bonchhub.community.feature.search.data.SearchRemoteDataSource
import org.bonchhub.community.feature.search.domain.SearchItem
import org.bonchhub.community.feature.search.domain.SearchReach
import org.bonchhub.community.feature.search.domain.SearchResponse
import org.bonchhub.community.feature.search.domain.fittedToThisBuild
import org.bonchhub.community.feature.search.domain.normalizedSearchQuery
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.NoDate
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject

enum class SearchNotice {
    OFFLINE,

    UNAVAILABLE,
}

@Immutable
data class MenuSearchUiState(
    val isActive: Boolean = false,
    val response: SearchResponse? = null,
    val shownQuery: String = "",
    val isLoading: Boolean = false,
    val notice: SearchNotice? = null,
    val recents: List<SearchItem> = emptyList(),
    val isSignedIn: Boolean = false,
    val today: LocalDate = NoDate,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MenuSearchViewModel @Inject constructor(
    accounts: AccountRepository,
    private val remote: SearchRemoteDataSource,
    private val catalogs: SearchCatalogSource,
    private val history: SearchHistoryStore,
    private val savedState: SavedStateHandle,
    private val clock: AppClock,
) : ViewModel() {
    private val userId: StateFlow<String?> = accounts.account
        .map { it?.userId }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val search = MutableStateFlow(MenuSearchUiState(isActive = savedState[KEY_ACTIVE] ?: false))

    val uiState: StateFlow<MenuSearchUiState> = combine(
        search,
        userId.flatMapLatest { id -> history.observe(id) },
        userId,
    ) { state, recents, id ->
        val reach = searchReachability(isSignedIn = id != null)
        state.copy(
            recents = recents.filter { reach.reach(it) != SearchReach.NOWHERE }.take(SEARCH_RECENTS_SHOWN),
            isSignedIn = id != null,
            today = clock.today(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), search.value)

    private var request: Job? = null

    private var currentQuery = ""

    private val cache = object : LinkedHashMap<String, SearchResponse>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SearchResponse>?) = size > CACHE_CAPACITY
    }

    private var wantsFocus = false

    private val isSignedIn: Boolean get() = userId.value != null

    private val usesServer: Boolean get() = isSignedIn && !BuildConfig.USE_MOCK_DATA

    init {
        viewModelScope.launch { catalogs.catalog() }
        viewModelScope.launch {
            userId.drop(1).collect {
                cache.clear()
                if (currentQuery.isNotEmpty()) restart()
            }
        }
    }

    fun activate() {
        if (search.value.isActive) return
        wantsFocus = true
        savedState[KEY_ACTIVE] = true
        search.update { it.copy(isActive = true) }
    }

    fun consumeFocusRequest(): Boolean = wantsFocus.also { wantsFocus = false }

    fun deactivate() {
        savedState[KEY_ACTIVE] = false
        cancelRequest()
        currentQuery = ""
        cache.clear()
        search.value = MenuSearchUiState()
    }

    fun onQueryChanged(text: String) {
        val query = normalizedSearchQuery(text)
        if (query == currentQuery) return
        currentQuery = query
        cancelRequest()
        if (query.isEmpty()) {
            search.update { it.copy(response = null, shownQuery = "", notice = null, isLoading = false) }
            return
        }
        request = viewModelScope.launch {
            val signedIn = isSignedIn
            if (!usesServer) {
                show(local(query, signedIn), query)
                return@launch
            }
            cache[query]?.let {
                show(it, query)
                return@launch
            }
            if (search.value.response == null) show(local(query, signedIn), query)
            fetch(query, signedIn, delayMillis = if (query.length < 2) 0 else TYPING_PAUSE_MILLIS)
        }
    }

    fun retry() {
        if (currentQuery.isEmpty() || !usesServer) return
        restart()
    }

    private fun restart() {
        val query = currentQuery
        cancelRequest()
        request = viewModelScope.launch {
            if (!usesServer) show(local(query, isSignedIn), query) else fetch(query, isSignedIn, delayMillis = 0)
        }
    }

    private suspend fun fetch(query: String, signedIn: Boolean, delayMillis: Long) {
        search.update { it.copy(isLoading = true) }
        if (delayMillis > 0) delay(delayMillis)
        try {
            val response = remote.search(query).fittedToThisBuild(searchReachability(signedIn))
            cache[query] = response
            search.update { it.copy(isLoading = false, notice = null) }
            show(response, query)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            val local = local(query, signedIn)
            search.update { state ->
                when {
                    failure is ApiException && failure.statusCode == 429 ->
                        state.copy(isLoading = false).let { if (it.response == null) it.shown(local, query) else it }
                    failure is ApiException && failure.statusCode == 401 -> state.copy(isLoading = false).shown(local, query)
                    failure is IOException && failure !is ApiException ->
                        state.copy(isLoading = false, notice = SearchNotice.OFFLINE).shown(local, query)
                    else -> state.copy(isLoading = false, notice = SearchNotice.UNAVAILABLE).shown(local, query)
                }
            }
        }
    }

    private suspend fun local(query: String, signedIn: Boolean): SearchResponse =
        catalogs.catalog().search(query, searchReachability(signedIn))

    private fun show(response: SearchResponse, query: String) {
        search.update { it.shown(response, query) }
    }

    private fun MenuSearchUiState.shown(response: SearchResponse, query: String) =
        copy(response = response, shownQuery = query)

    private fun cancelRequest() {
        request?.cancel()
        request = null
        search.update { it.copy(isLoading = false) }
    }

    fun onOpened(item: SearchItem) {
        viewModelScope.launch { history.record(userId.value, item) }
    }

    fun removeRecent(item: SearchItem) {
        viewModelScope.launch { history.remove(userId.value, item) }
    }

    fun clearRecents() {
        viewModelScope.launch { history.clear(userId.value) }
    }

    private companion object {
        const val KEY_ACTIVE = "menu_search_active"
        const val CACHE_CAPACITY = 40
        const val TYPING_PAUSE_MILLIS = 250L
    }
}
