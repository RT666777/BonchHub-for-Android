package org.bonchhub.community.feature.recordbook.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.ui.AccountSection
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.feature.recordbook.data.RecordBookRepository
import org.bonchhub.community.feature.recordbook.domain.RecordBook
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@Immutable
data class RecordBookUiState(
    val recordBook: RecordBook? = null,
    val status: LoadStatus = LoadStatus(),
)

@HiltViewModel
class RecordBookViewModel @Inject constructor(
    repository: RecordBookRepository,
    accounts: AccountRepository,
) : ViewModel() {
    private val section = AccountSection(viewModelScope, accounts, repository.section)

    val uiState: StateFlow<RecordBookUiState> = combine(
        section.content,
        section.status,
    ) { book, status ->
        RecordBookUiState(recordBook = book, status = status)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RecordBookUiState(),
    )

    init {
        section.onOpened()
    }

    fun onRefresh() = section.onRefresh()

    fun onRetry() = section.onRetry()
}
