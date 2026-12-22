package org.bonchhub.community.feature.roadmap.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.core.ui.LoadTrigger
import org.bonchhub.community.core.ui.ScreenLoader
import org.bonchhub.community.feature.roadmap.data.RoadmapRepository
import org.bonchhub.community.feature.roadmap.domain.RoadmapTimelineEntry
import org.bonchhub.community.feature.roadmap.domain.roadmapTimeline
import org.bonchhub.community.feature.roadmap.domain.shownRoadmap
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class RoadmapUiState(
    val timeline: List<RoadmapTimelineEntry>? = null,
    val status: LoadStatus = LoadStatus(),
)

@HiltViewModel
class RoadmapViewModel @Inject constructor(
    private val repository: RoadmapRepository,
) : ViewModel() {
    private val loader = ScreenLoader(viewModelScope)

    val uiState: StateFlow<RoadmapUiState> = combine(
        repository.section.observe(repository.sharedKey),
        loader.status,
    ) { cached, status ->
        RoadmapUiState(timeline = roadmapTimeline(shownRoadmap(cached)), status = status)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RoadmapUiState(),
    )

    init {
        viewModelScope.launch {
            if (!repository.section.isFresh(repository.sharedKey)) load(LoadTrigger.BACKGROUND)
        }
    }

    fun onRefresh() = load(LoadTrigger.USER)

    private fun load(trigger: LoadTrigger) {
        loader.load(trigger, hasContent = true) {
            repository.section.refresh(repository.sharedKey)
        }
    }
}
