package org.bonchhub.community.feature.schedule.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.feature.schedule.data.ScheduleChangesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ScheduleChangesBadgeViewModel @Inject constructor(
    private val repository: ScheduleChangesRepository,
    private val userPreferences: UserPreferencesRepository,
) : ViewModel() {
    @OptIn(ExperimentalCoroutinesApi::class)
    val unseenCount: StateFlow<Int> = userPreferences.selectedGroup
        .distinctUntilChanged()
        .flatMapLatest { group ->
            group?.let { repository.observeUnseenCount(it.id) } ?: flowOf(0)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    init {
        sync()
    }

    fun onScreenResumed() = sync()

    private fun sync() {
        viewModelScope.launch {
            val groupId = userPreferences.selectedGroup.first()?.id ?: return@launch

            if (!repository.isFresh(groupId)) {
                runCatching { repository.refresh(groupId) }
            }

            repository.markBaseline(groupId)
        }
    }
}
