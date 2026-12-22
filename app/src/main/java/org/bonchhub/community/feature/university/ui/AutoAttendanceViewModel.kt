package org.bonchhub.community.feature.university.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.ui.AccountSection
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.core.ui.toLoadError
import org.bonchhub.community.feature.university.data.UniversityRepository
import org.bonchhub.community.feature.university.domain.AutomarkConfig
import org.bonchhub.community.feature.university.domain.AutomarkSubject
import org.bonchhub.community.feature.university.domain.SubjectSelection
import org.bonchhub.community.feature.university.domain.buildAutomarkSubjects
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class AutoAttendanceContent(
    val automark: AutomarkConfig,
    val subjects: List<AutomarkSubject>,
)

@Immutable
data class AutoAttendanceUiState(
    val content: AutoAttendanceContent? = null,
    val status: LoadStatus = LoadStatus(),
    val subjectsFailed: Boolean = false,
)

sealed interface AutoAttendanceEvent {
    data class SaveFailed(val error: LoadError) : AutoAttendanceEvent
}

@HiltViewModel
class AutoAttendanceViewModel @Inject constructor(
    private val repository: UniversityRepository,
    private val accounts: AccountRepository,
) : ViewModel() {
    private val automark = AccountSection(viewModelScope, accounts, repository.automarkSection)
    private val catalog = AccountSection(viewModelScope, accounts, repository.subjectsSection)

    private val eventChannel = Channel<AutoAttendanceEvent>(1, BufferOverflow.DROP_OLDEST)
    val events: Flow<AutoAttendanceEvent> = eventChannel.receiveAsFlow()

    private val subjectRows: Flow<List<AutomarkSubject>> =
        combine(automark.content, catalog.content) { config, subjects ->
            config?.rules.orEmpty() to subjects.orEmpty()
        }.scan(emptyList<AutomarkSubject>()) { previous, (rules, subjects) ->
            buildAutomarkSubjects(subjects, rules, keeping = previous.map { it.name })
        }

    private val subjects: Flow<Subjects> =
        combine(subjectRows, catalog.content, catalog.status) { rows, catalog, status ->
            Subjects(rows = rows, failed = catalog == null && status.hasFailed)
        }

    val uiState: StateFlow<AutoAttendanceUiState> = combine(
        automark.content,
        automark.status,
        subjects,
    ) { automarkConfig, automarkStatus, subjects ->
        AutoAttendanceUiState(
            content = automarkConfig?.let { AutoAttendanceContent(automark = it, subjects = subjects.rows) },
            status = automarkStatus,
            subjectsFailed = subjects.failed,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = AutoAttendanceUiState(),
    )

    init {
        automark.onOpened()
        catalog.onOpened()
    }

    fun onRefresh() {
        automark.onRefresh()
        catalog.onRefresh()
    }

    fun onRetry() {
        automark.onRetry()
        catalog.onRetry()
    }

    fun onAutomarkChanged(isEnabled: Boolean) = save {
        repository.setAutomarkEnabled(it, isEnabled)
    }

    fun onSelectionChanged(subject: String, selection: SubjectSelection) = save {
        repository.setSelection(it, subject, selection)
    }

    fun onClearSelection() = save { repository.clearSelection(it) }

    private fun save(block: suspend (userId: String) -> Unit) {
        viewModelScope.launch {
            val userId = accounts.account.first()?.userId ?: return@launch
            try {
                block(userId)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                eventChannel.trySend(AutoAttendanceEvent.SaveFailed(error.toLoadError()))
            }
        }
    }

    private data class Subjects(
        val rows: List<AutomarkSubject>,
        val failed: Boolean,
    )

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
