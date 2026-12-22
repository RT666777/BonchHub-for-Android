package org.bonchhub.community.feature.feedback.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.ui.AccountSection
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.feature.feedback.data.SuggestionRepository
import org.bonchhub.community.feature.feedback.domain.Suggestion
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@Immutable
data class MySuggestionsUiState(
    val suggestions: List<Suggestion>? = null,
    val status: LoadStatus = LoadStatus(),
)

@HiltViewModel
class MySuggestionsViewModel @Inject constructor(
    repository: SuggestionRepository,
    accounts: AccountRepository,
) : ViewModel() {
    private val section = AccountSection(viewModelScope, accounts, repository.section)

    val uiState: StateFlow<MySuggestionsUiState> = combine(
        section.content,
        section.status,
    ) { suggestions, status ->
        MySuggestionsUiState(suggestions = suggestions, status = status)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MySuggestionsUiState(),
    )

    init {
        section.onOpened()
    }

    fun onRefresh() = section.onRefresh()

    fun onRetry() = section.onRetry()
}
