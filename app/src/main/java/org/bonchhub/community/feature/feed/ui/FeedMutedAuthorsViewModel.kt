package org.bonchhub.community.feature.feed.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.feature.feed.data.FeedRepository
import org.bonchhub.community.feature.feed.data.FeedWriter
import org.bonchhub.community.feature.feed.domain.FeedMutedAuthor
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class FeedMutedAuthorsUiState(
    val authors: List<FeedMutedAuthor>? = null,
    val failure: Exception? = null,
    val busy: Set<String> = emptySet(),
)

@HiltViewModel
class FeedMutedAuthorsViewModel @Inject constructor(
    private val repository: FeedRepository,
    private val writer: FeedWriter,
) : ViewModel() {
    private val _uiState = MutableStateFlow(FeedMutedAuthorsUiState())
    val uiState: StateFlow<FeedMutedAuthorsUiState> = _uiState.asStateFlow()
    private val events = Channel<Exception>(Channel.BUFFERED)
    val failures: Flow<Exception> = events.receiveAsFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(failure = null) }
            try {
                val authors = repository.mutedAuthors()
                _uiState.update { it.copy(authors = authors) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _uiState.update { it.copy(failure = error) }
            }
        }
    }

    fun unmute(author: FeedMutedAuthor) {
        if (author.userId in _uiState.value.busy) return
        _uiState.update { it.copy(busy = it.busy + author.userId) }
        viewModelScope.launch {
            try {
                writer.unmuteAwaiting(author.userId)
                _uiState.update { state ->
                    state.copy(authors = state.authors?.filterNot { it.userId == author.userId })
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                events.send(error)
            } finally {
                _uiState.update { it.copy(busy = it.busy - author.userId) }
            }
        }
    }
}
