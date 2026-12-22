package org.bonchhub.community.feature.schedule.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.NoDate
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.core.ui.LoadTrigger
import org.bonchhub.community.core.ui.ScreenLoader
import org.bonchhub.community.feature.schedule.data.ScheduleChangesRepository
import org.bonchhub.community.feature.schedule.domain.groupScheduleChanges
import org.bonchhub.community.feature.schedule.domain.model.ScheduleChange
import org.bonchhub.community.feature.schedule.domain.model.ScheduleChangeDay
import org.bonchhub.community.feature.schedule.domain.model.StudyGroup
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

@Immutable
data class ScheduleChangesUiState(
    val days: List<ScheduleChangeDay>? = null,
    val newSince: Instant? = null,
    val hasGroup: Boolean = true,
    val today: LocalDate = NoDate,
    val status: LoadStatus = LoadStatus(),
)

@HiltViewModel
class ScheduleChangesViewModel @Inject constructor(
    private val repository: ScheduleChangesRepository,
    userPreferences: UserPreferencesRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val loader = ScreenLoader(viewModelScope)

    private val group: StateFlow<SelectedGroup?> = userPreferences.selectedGroup
        .map(::SelectedGroup)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val changes: StateFlow<List<ScheduleChange>?> = group
        .flatMapLatest { selected ->
            selected?.value?.let { repository.observe(it.id) } ?: flowOf(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val newSince = MutableStateFlow<Instant?>(null)

    val uiState: StateFlow<ScheduleChangesUiState> = combine(
        changes,
        group,
        newSince,
        loader.status,
    ) { changes, selected, newSince, status ->
        val hasGroup = selected == null || selected.value != null
        val today = clock.today()

        ScheduleChangesUiState(
            days = when {
                changes != null -> groupScheduleChanges(changes, today)
                !hasGroup -> emptyList()
                else -> null
            },
            newSince = newSince,
            hasGroup = hasGroup,
            today = today,
            status = status,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ScheduleChangesUiState(),
    )

    init {
        viewModelScope.launch {
            group.filterNotNull()
                .map { it.value?.id }
                .distinctUntilChanged()
                .collectLatest { groupId ->
                    if (groupId == null) return@collectLatest
                    newSince.value = repository.lastSeen(groupId).first()
                    open(groupId)
                    repository.observe(groupId)
                        .filterNotNull()
                        .collect { repository.markSeen(groupId, it) }
                }
        }
    }

    fun onRefresh() = load(LoadTrigger.USER)

    fun onRetry() = load(LoadTrigger.INITIAL)

    private suspend fun open(groupId: String) {
        when {
            repository.peek(groupId) == null -> load(LoadTrigger.INITIAL, hasContent = false)
            !repository.isFresh(groupId) -> load(LoadTrigger.BACKGROUND)
            else -> Unit
        }
    }

    private fun load(trigger: LoadTrigger, hasContent: Boolean = changes.value != null) {
        val groupId = group.value?.value?.id ?: return
        loader.load(trigger, hasContent = hasContent) { repository.refresh(groupId) }
    }
}

@JvmInline
private value class SelectedGroup(val value: StudyGroup?)
