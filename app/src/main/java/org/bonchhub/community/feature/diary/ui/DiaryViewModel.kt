package org.bonchhub.community.feature.diary.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.ui.AccountSection
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.feature.diary.data.DiaryRepository
import org.bonchhub.community.feature.diary.domain.DiarySubject
import org.bonchhub.community.feature.diary.domain.JournalEntry
import org.bonchhub.community.feature.diary.domain.buildDiarySubjects
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

@Immutable
data class DiaryUiState(
    val subjects: List<DiarySubject>? = null,
    val status: LoadStatus = LoadStatus(),
    val replayToken: Int = 0,
)

@HiltViewModel
class DiaryViewModel @Inject constructor(
    repository: DiaryRepository,
    accounts: AccountRepository,
) : ViewModel() {
    private val section = AccountSection(viewModelScope, accounts, repository.section)
    private val replayToken = MutableStateFlow(0)

    private val subjects: StateFlow<List<DiarySubject>?> = section.content
        .runningFold<List<JournalEntry>?, DiarySnapshot?>(null) { previous, entries ->
            if (entries == null) {
                null
            } else {
                DiarySnapshot(entries, buildDiarySubjects(entries, previous?.entries))
            }
        }
        .map { it?.subjects }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val uiState: StateFlow<DiaryUiState> = combine(
        subjects,
        section.status,
        replayToken,
    ) { subjects, status, replay ->
        DiaryUiState(subjects = subjects, status = status, replayToken = replay)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DiaryUiState(),
    )

    init {
        section.onOpened()
    }

    fun onRefresh() = section.onRefresh()

    fun onRetry() = section.onRetry()

    fun onReplay() = replayToken.update { it + 1 }

    fun subject(name: String): DiarySubject? = subjects.value?.firstOrNull { it.name == name }

    private data class DiarySnapshot(
        val entries: List<JournalEntry>,
        val subjects: List<DiarySubject>,
    )
}
