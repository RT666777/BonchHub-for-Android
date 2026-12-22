package org.bonchhub.community.feature.feed.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.feed.data.FeedImpressionTracker
import org.bonchhub.community.feature.feed.data.FeedStore
import org.bonchhub.community.feature.feed.data.FeedSync
import org.bonchhub.community.feature.feed.data.FeedWriter
import org.bonchhub.community.feature.feed.domain.FeedPost
import org.bonchhub.community.feature.feed.domain.FeedRefresh
import org.bonchhub.community.feature.feed.domain.FeedRow
import org.bonchhub.community.feature.feed.domain.FeedSection
import org.bonchhub.community.feature.feed.domain.FeedViewer
import org.bonchhub.community.feature.feed.domain.feedRows
import org.bonchhub.community.feature.feed.domain.wallRows
import org.bonchhub.community.feature.messenger.data.MessengerRepository
import org.bonchhub.community.feature.wall.data.WallPostStore
import org.bonchhub.community.feature.wall.domain.WallPost
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class FeedUiState(
    val viewer: FeedViewer = FeedViewer.Unknown,
    val section: FeedSection = FeedSection.FOR_YOU,
    val rows: List<FeedRow> = emptyList(),
    val didLoad: Boolean = false,
    val failure: Exception? = null,
    val signedOut: Boolean = false,
    val isRefreshing: Boolean = false,
    val now: Instant = Instant.EPOCH,
) {
    val isSignedIn: Boolean get() = viewer is FeedViewer.SignedIn
    val viewerId: String? get() = (viewer as? FeedViewer.SignedIn)?.userId
}

sealed interface FeedUiEvent {
    data class Failed(val error: Exception) : FeedUiEvent
    data object PostDeleted : FeedUiEvent
}

@HiltViewModel
class FeedViewModel @Inject constructor(
    private val store: FeedStore,
    private val sync: FeedSync,
    private val writer: FeedWriter,
    private val repository: org.bonchhub.community.feature.feed.data.FeedRepository,
    private val wallPosts: WallPostStore,
    private val impressions: FeedImpressionTracker,
    messenger: MessengerRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val selectedSection = MutableStateFlow(FeedSection.FOR_YOU)
    private val refreshing = MutableStateFlow(false)
    private val events = Channel<FeedUiEvent>(Channel.BUFFERED)
    val uiEvents: Flow<FeedUiEvent> = events.receiveAsFlow()
    val writeFailures: Flow<Exception> = store.writeFailures

    private data class Content(
        val store: org.bonchhub.community.feature.feed.data.FeedStoreState,
        val walls: Map<Long, WallPost>,
        val viewer: FeedViewer,
        val section: FeedSection,
        val refreshing: Boolean,
    )

    private val content = combine(
        store.state,
        wallPosts.posts,
        repository.viewer,
        selectedSection,
        refreshing,
    ) { state, walls, viewer, section, isRefreshing ->
        Content(state, walls, viewer, section, isRefreshing)
    }

    val uiState: StateFlow<FeedUiState> = combine(
        content,
        messenger.observeRelations().map { it.blocked },
    ) { current, blocked ->
        val scope = current.section.postScope
        val now = clock.instant()
        if (scope != null) {
            val scoped = current.store.scope(scope)
            FeedUiState(
                viewer = current.viewer,
                section = current.section,
                rows = feedRows(scoped, current.store.posts),
                didLoad = scoped.didLoad,
                failure = scoped.failure,
                signedOut = scoped.signedOut,
                isRefreshing = current.refreshing,
                now = now,
            )
        } else {
            val walls = current.store.walls
            FeedUiState(
                viewer = current.viewer,
                section = current.section,
                rows = wallRows(walls, current.walls, current.store.wallExtras, blocked),
                didLoad = walls.didLoad,
                failure = walls.failure,
                isRefreshing = current.refreshing,
                now = now,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FeedUiState())

    init {
        viewModelScope.launch {
            combine(repository.viewer, selectedSection, ::Pair)
                .distinctUntilChanged()
                .collectLatest { (_, section) ->
                    val scope = section.postScope
                    if (scope != null) sync.refresh(scope, FeedRefresh.SOFT) else sync.refreshWalls()
                }
        }
    }

    fun selectSection(section: FeedSection) {
        selectedSection.value = section
    }

    fun refresh() {
        val scope = selectedSection.value.postScope
        if (scope != null && scope.requiresAccount && repository.viewer.value !is FeedViewer.SignedIn) return
        viewModelScope.launch {
            refreshing.value = true
            try {
                if (scope != null) sync.pull(scope) else sync.pullWalls()
            } finally {
                refreshing.value = false
            }
        }
    }

    fun retry() {
        val scope = selectedSection.value.postScope
        if (scope != null) {
            sync.clearThrottle(scope)
            viewModelScope.launch { sync.refresh(scope, FeedRefresh.HARD) }
        } else {
            sync.clearWallsThrottle()
            viewModelScope.launch { sync.refreshWalls() }
        }
    }

    fun loadMore(lastVisibleOrdinal: Int) {
        val state = store.state.value
        val scope = selectedSection.value.postScope
        viewModelScope.launch {
            if (scope != null) {
                if (state.scope(scope).needsMore(lastVisibleOrdinal)) sync.loadMore(scope)
            } else if (state.walls.needsMore(lastVisibleOrdinal)) {
                sync.loadMoreWalls()
            }
        }
    }

    fun opened(postId: Long) = impressions.opened(postId)

    fun toggleReaction(post: FeedPost, emoji: String) {
        if (post.capabilities.canReact) store.toggleReaction(post.id, emoji)
    }

    fun toggleWallReaction(post: WallPost, canReact: Boolean, emoji: String) {
        if (canReact) wallPosts.toggleReaction(emoji, post.id)
    }

    fun vote(post: FeedPost, optionId: Long) {
        if (!post.capabilities.canReact) return
        if (post.poll?.myVote == optionId) store.retractVote(post.id) else store.vote(post.id, optionId)
    }

    fun retractVote(postId: Long) = store.retractVote(postId)

    fun hide(post: FeedPost) = writer.hide(post)

    fun mute(post: FeedPost) = writer.mute(post.author.userId, post.author.name)

    fun mute(post: WallPost) = writer.mute(post.author.userId, post.author.name)

    fun delete(post: FeedPost) = perform {
        writer.deletePost(post.id)
        events.send(FeedUiEvent.PostDeleted)
    }

    fun report(post: FeedPost, description: String) = writer.reportPost(post, description)

    fun report(post: WallPost, description: String) = writer.reportWall(post, description)

    private fun perform(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                if (!error.isShownAsRateLimitAlert) events.send(FeedUiEvent.Failed(error))
            }
        }
    }
}
