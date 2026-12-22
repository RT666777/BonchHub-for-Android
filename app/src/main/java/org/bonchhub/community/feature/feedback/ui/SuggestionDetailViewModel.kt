package org.bonchhub.community.feature.feedback.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import coil3.ImageLoader
import org.bonchhub.community.core.media.PrivateImageLoader
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.ui.AccountSection
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.feature.feedback.data.SuggestionRepository
import org.bonchhub.community.feature.feedback.domain.Suggestion
import org.bonchhub.community.navigation.ProfileSuggestionDetailDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import org.bonchhub.community.core.video.domain.VideoStream
import org.bonchhub.community.feature.feedback.data.videoStream
import javax.inject.Inject

@Immutable
data class SuggestionDetailUiState(
    val suggestion: Suggestion? = null,
    val status: LoadStatus = LoadStatus(),
)

@HiltViewModel
class SuggestionDetailViewModel @Inject constructor(
    private val repository: SuggestionRepository,
    accounts: AccountRepository,
    savedStateHandle: SavedStateHandle,
    @PrivateImageLoader val imageLoader: ImageLoader,
) : ViewModel() {
    private val suggestionId =
        savedStateHandle.toRoute<ProfileSuggestionDetailDestination>().suggestionId

    private val section = AccountSection(viewModelScope, accounts, repository.section)

    val uiState: StateFlow<SuggestionDetailUiState> = combine(
        section.content,
        section.status,
    ) { suggestions, status ->
        SuggestionDetailUiState(
            suggestion = suggestions?.firstOrNull { it.id == suggestionId },
            status = status,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SuggestionDetailUiState(),
    )

    init {
        section.onOpened()
    }

    fun onRefresh() = section.onRefresh()

    fun onRetry() = section.onRetry()

    fun videoStream(videoId: Long): VideoStream = repository.videoStream(videoId)
}
