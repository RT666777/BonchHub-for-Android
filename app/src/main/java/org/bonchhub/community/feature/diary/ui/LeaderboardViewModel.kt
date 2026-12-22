package org.bonchhub.community.feature.diary.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.core.ui.LoadTrigger
import org.bonchhub.community.core.ui.ScreenLoader
import org.bonchhub.community.feature.diary.data.LeaderboardBoard
import org.bonchhub.community.feature.diary.data.LeaderboardEntry
import org.bonchhub.community.feature.diary.data.LeaderboardRepository
import org.bonchhub.community.feature.diary.data.LeaderboardSeason
import org.bonchhub.community.feature.diary.data.LeaderboardSeasonSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class LeaderboardUiState(
    val entries: List<LeaderboardEntry>? = null,
    val season: LeaderboardSeason? = null,
    val seasons: List<LeaderboardSeasonSummary> = emptyList(),
    val selfUserId: String? = null,
    val status: LoadStatus = LoadStatus(),
) {
    val selfEntry: LeaderboardEntry? =
        selfUserId?.let { id -> entries?.firstOrNull { it.userId == id } }

    val isSelfUnranked: Boolean = selfUserId != null && entries != null && selfEntry == null

    val isArchive: Boolean = season?.isClosed == true

    val hasArchive: Boolean = seasons.any { it.season.isClosed }
}

@HiltViewModel
class LeaderboardViewModel @Inject constructor(
    private val repository: LeaderboardRepository,
    accounts: AccountRepository,
) : ViewModel() {
    private val loader = ScreenLoader(viewModelScope)

    private val selectedSeason = MutableStateFlow<String?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val board: StateFlow<LeaderboardBoard?> = selectedSeason
        .flatMapLatest { key -> repository.observeBoard(key) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val seasons: StateFlow<List<LeaderboardSeasonSummary>?> = repository.observeSeasons()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val uiState: StateFlow<LeaderboardUiState> = combine(
        board,
        seasons,
        selectedSeason,
        accounts.account,
        loader.status,
    ) { board, seasons, selectedKey, account, status ->
        val summaries = seasons.orEmpty()
        LeaderboardUiState(
            entries = board?.entries,
            season = board?.season ?: summaries.firstOrNull { it.season.key == selectedKey }?.season,
            seasons = summaries,
            selfUserId = account?.userId,
            status = status,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LeaderboardUiState(),
    )

    init {
        viewModelScope.launch { openSeason(null, isSwitch = false) }
    }

    fun onSeasonSelected(seasonKey: String?) {
        val normalised = seasonKey?.takeIf { it != currentSeasonKey() }
        if (normalised == selectedSeason.value) return
        selectedSeason.value = normalised
        viewModelScope.launch { openSeason(normalised, isSwitch = true) }
    }

    fun onRefresh() = load(LoadTrigger.USER)

    fun onRetry() = load(LoadTrigger.INITIAL)

    private suspend fun openSeason(seasonKey: String?, isSwitch: Boolean) {
        val cached = repository.peekBoard(seasonKey)
        when {
            cached == null -> load(LoadTrigger.INITIAL, hasContent = false)
            !repository.isBoardFresh(seasonKey) -> load(LoadTrigger.BACKGROUND)
            isSwitch -> Unit
            else -> refreshSeasonsIfStale()
        }
    }

    private fun load(trigger: LoadTrigger, hasContent: Boolean = board.value != null) {
        val seasonKey = selectedSeason.value
        loader.load(trigger, hasContent = hasContent) {
            repository.refreshBoard(seasonKey)
            runCatching { repository.refreshSeasons() }
        }
    }

    private suspend fun refreshSeasonsIfStale() {
        if (repository.peekSeasons() == null) load(LoadTrigger.BACKGROUND)
    }

    private fun currentSeasonKey(): String? =
        uiState.value.seasons.firstOrNull { it.season.isCurrent }?.season?.key
}
