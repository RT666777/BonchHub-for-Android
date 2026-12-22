package org.bonchhub.community.feature.feedback.ui

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.toLoadError
import org.bonchhub.community.feature.feedback.data.SuggestionRepository
import org.bonchhub.community.feature.feedback.data.SuggestionVideoException
import org.bonchhub.community.feature.feedback.data.SuggestionVideoUploads
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class SuggestionUiState(
    val isSending: Boolean = false,
    val isSent: Boolean = false,
    val isWaitingForVideos: Boolean = false,
)

sealed interface SuggestionEvent {
    data class Failed(val error: LoadError) : SuggestionEvent

    data class VideoFailed(val error: Exception?) : SuggestionEvent
}

@HiltViewModel
class SuggestionViewModel @Inject constructor(
    private val repository: SuggestionRepository,
    val videos: SuggestionVideoUploads,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SuggestionUiState())
    val uiState: StateFlow<SuggestionUiState> = _uiState.asStateFlow()

    private val eventChannel = Channel<SuggestionEvent>(1, BufferOverflow.DROP_OLDEST)
    val events: Flow<SuggestionEvent> = eventChannel.receiveAsFlow()

    fun send(text: String, images: List<Uri>) {
        if (_uiState.value.isSending) return
        viewModelScope.launch {
            _uiState.value = SuggestionUiState(isSending = true, isWaitingForVideos = videos.items.value.isNotEmpty())
            try {
                val videoIds = videos.uploadedVideoIds()
                _uiState.value = SuggestionUiState(isSending = true)
                repository.send(text, images, videoIds)
                isSent = true
                _uiState.value = SuggestionUiState(isSent = true)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: SuggestionVideoException) {
                _uiState.value = SuggestionUiState()
                eventChannel.trySend(SuggestionEvent.VideoFailed(error.reason))
            } catch (error: Exception) {
                _uiState.value = SuggestionUiState()
                eventChannel.trySend(SuggestionEvent.Failed(error.toLoadError()))
            }
        }
    }

    private var isSent = false

    override fun onCleared() {
        videos.discard(sent = isSent)
    }
}
