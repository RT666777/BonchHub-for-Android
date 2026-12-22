package org.bonchhub.community.feature.feed.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.feed.data.FeedRepository
import org.bonchhub.community.feature.feed.data.FeedStore
import org.bonchhub.community.feature.feed.data.FeedSync
import org.bonchhub.community.feature.feed.data.FeedWriter
import org.bonchhub.community.feature.feed.domain.FEED_REPLY_MAX_LENGTH
import org.bonchhub.community.feature.feed.domain.FeedPost
import org.bonchhub.community.feature.feed.domain.FeedPostRow
import org.bonchhub.community.feature.feed.domain.FeedRefresh
import org.bonchhub.community.feature.feed.domain.FeedReply
import org.bonchhub.community.feature.feed.domain.FeedReplySort
import org.bonchhub.community.feature.feed.domain.FeedScope
import org.bonchhub.community.feature.feed.domain.FeedViewer
import org.bonchhub.community.feature.feed.domain.cleanFeedBody
import org.bonchhub.community.feature.feed.domain.feedPostRows
import org.bonchhub.community.feature.feed.domain.feedTextLength
import org.bonchhub.community.feature.feed.domain.liveReplyTarget
import org.bonchhub.community.feature.feed.domain.showsFollow
import org.bonchhub.community.feature.messenger.data.MessengerRepository
import org.bonchhub.community.feature.social.data.SocialRepository
import org.bonchhub.community.feature.social.domain.effectiveFollowing
import org.bonchhub.community.navigation.FeedPostDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class FeedPostUiState(
    val postId: Long = 0,
    val post: FeedPost? = null,
    val isGone: Boolean = false,
    val failure: Exception? = null,
    val rows: List<FeedPostRow> = emptyList(),
    val sort: FeedReplySort = FeedReplySort.TOP,
    val replyTarget: FeedReply? = null,
    val replyText: String = "",
    val isSendingReply: Boolean = false,
    val viewerId: String? = null,
    val followsAuthor: Boolean = false,
    val followInFlight: Boolean = false,
    val showsFollow: Boolean = false,
    val shouldFocusReply: Boolean = false,
    val now: Instant = Instant.EPOCH,
)

sealed interface FeedPostUiEvent {
    data class Failed(val error: Exception) : FeedPostUiEvent
    data object ReplyFailed : FeedPostUiEvent
    data object PostDeleted : FeedPostUiEvent
    data object SignIn : FeedPostUiEvent
    data class ScrollToReply(val replyId: Long) : FeedPostUiEvent
    data object FocusReply : FeedPostUiEvent
}

@HiltViewModel
class FeedPostViewModel @Inject constructor(
    private val repository: FeedRepository,
    private val store: FeedStore,
    private val sync: FeedSync,
    private val writer: FeedWriter,
    private val social: SocialRepository,
    messenger: MessengerRepository,
    private val clock: AppClock,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<FeedPostDestination>()
    private val postId = route.postId
    private val topicOwner = "feed-post:${UUID.randomUUID()}"
    private val events = Channel<FeedPostUiEvent>(Channel.BUFFERED)
    val uiEvents: Flow<FeedPostUiEvent> = events.receiveAsFlow()

    private data class Local(
        val failure: Exception? = null,
        val repliesFailure: Exception? = null,
        val sort: FeedReplySort = FeedReplySort.TOP,
        val expanded: Set<Long> = emptySet(),
        val pinned: Set<Long> = emptySet(),
        val target: FeedReply? = null,
        val replyText: String = "",
        val sending: Boolean = false,
        val followBusy: Boolean = false,
        val focusReply: Boolean = false,
    )

    private val local = MutableStateFlow(Local(focusReply = route.startReply))
    private val blocked = messenger.observeRelations().map { it.blocked }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val followEntry = store.state.map { it.posts[postId]?.author?.userId }
        .distinctUntilChanged()
        .flatMapLatest { userId -> if (userId == null) flowOf(null) else social.entry(userId) }

    val uiState: StateFlow<FeedPostUiState> = combine(
        store.state,
        repository.viewer,
        local,
        followEntry,
        blocked,
    ) { state, viewer, current, follow, blockedIds ->
        val post = state.posts[postId]
        val target = liveReplyTarget(current.target, state.threads[postId])
        FeedPostUiState(
            postId = postId,
            post = post,
            isGone = postId in state.gone,
            failure = current.failure,
            rows = if (post == null) {
                emptyList()
            } else {
                feedPostRows(
                    post = post,
                    thread = state.threads[postId],
                    shownSort = current.sort,
                    expanded = current.expanded,
                    pinned = current.pinned,
                    repliesFailure = current.repliesFailure,
                    blocked = blockedIds,
                )
            },
            sort = current.sort,
            replyTarget = target,
            replyText = current.replyText,
            isSendingReply = current.sending,
            viewerId = (viewer as? FeedViewer.SignedIn)?.userId,
            followsAuthor = post?.let { effectiveFollowing(follow, it) } == true,
            followInFlight = current.followBusy || follow?.inFlight == true,
            showsFollow = post?.let { showsFollow(it, (viewer as? FeedViewer.SignedIn)?.userId) } == true,
            shouldFocusReply = current.focusReply && post?.acceptsReplies == true,
            now = clock.instant(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FeedPostUiState(postId = postId))

    init {
        repository.follow(topicOwner, postId)
        viewModelScope.launch {
            repository.events(postId).collect { store.apply(it, blocked.value) }
        }
        viewModelScope.launch {
            repository.resubscribed.collect {
                refreshPost()
                loadReplies(keepPaged = true)
            }
        }
        viewModelScope.launch { refreshPost() }
        viewModelScope.launch { loadReplies(keepPaged = false) }
        viewModelScope.launch {
            repository.viewer.drop(1).collect {
                refreshPost()
                loadReplies(keepPaged = false)
            }
        }
        viewModelScope.launch {
            store.state.map { it.posts[postId]?.author?.userId }.distinctUntilChanged().collect { author ->
                if (author != null) social.refreshSummary(author)
            }
        }
    }

    fun retry() {
        local.update { it.copy(failure = null, repliesFailure = null) }
        viewModelScope.launch { refreshPost() }
        viewModelScope.launch { loadReplies(keepPaged = true) }
    }

    fun refresh() {
        viewModelScope.launch {
            sync.clearThrottle()
            refreshPost()
            loadReplies(keepPaged = true)
        }
    }

    private suspend fun refreshPost() {
        try {
            sync.loadPost(postId, keepsReplyCount = true)
            local.update { it.copy(failure = null) }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            if (store.state.value.posts[postId] == null) local.update { it.copy(failure = error) }
        }
    }

    private suspend fun loadReplies(sort: FeedReplySort = local.value.sort, keepPaged: Boolean) {
        try {
            sync.loadReplies(postId, sort, keepPaged)
            local.update { it.copy(repliesFailure = null) }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            local.update { it.copy(repliesFailure = error) }
        }
    }

    fun selectSort(sort: FeedReplySort) {
        if (sort == local.value.sort) return
        local.update { it.copy(sort = sort, repliesFailure = null) }
        viewModelScope.launch { loadReplies(sort, keepPaged = false) }
    }

    fun loadMoreReplies() = viewModelScope.launch { sync.loadMoreReplies(postId) }

    fun toggleThread(rootId: Long) {
        local.update {
            it.copy(expanded = if (rootId in it.expanded) it.expanded - rootId else it.expanded + rootId)
        }
    }

    fun openReplyReference(replyId: Long) {
        val thread = store.state.value.threads[postId] ?: return
        val reply = thread.roots.firstNotNullOfOrNull { root ->
            if (root.id == replyId) root else root.children.firstOrNull { it.id == replyId }
        } ?: return
        local.update { it.copy(pinned = it.pinned + reply.id, expanded = it.expanded + (reply.rootId ?: reply.id)) }
        viewModelScope.launch { events.send(FeedPostUiEvent.ScrollToReply(reply.id)) }
    }

    fun answerTo(reply: FeedReply?) {
        local.update { it.copy(target = reply, focusReply = reply != null) }
        if (reply != null) viewModelScope.launch { events.send(FeedPostUiEvent.FocusReply) }
    }

    fun replyFocused() = local.update { it.copy(focusReply = false) }

    fun changeReplyText(text: String) = local.update { it.copy(replyText = text) }

    fun sendReply() {
        val current = local.value
        val body = cleanFeedBody(current.replyText)
        if (current.sending || body.isEmpty() || feedTextLength(body) > FEED_REPLY_MAX_LENGTH) return
        if (store.state.value.posts[postId]?.acceptsReplies != true) return
        local.update { it.copy(sending = true) }
        viewModelScope.launch {
            try {
                val reply = writer.sendReply(postId, body, current.target?.id)
                local.update {
                    it.copy(
                        sending = false,
                        replyText = "",
                        target = null,
                        pinned = it.pinned + reply.id,
                        expanded = it.expanded + (reply.rootId ?: reply.id),
                    )
                }
                events.send(FeedPostUiEvent.ScrollToReply(reply.id))
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                local.update { it.copy(sending = false) }
                if (!error.isShownAsRateLimitAlert) events.send(FeedPostUiEvent.Failed(error))
            }
        }
    }

    fun togglePostReaction(emoji: String) {
        val post = store.state.value.posts[postId] ?: return
        if (post.capabilities.canReact) store.toggleReaction(postId, emoji)
    }

    fun toggleReplyReaction(reply: FeedReply, emoji: String) {
        val post = store.state.value.posts[postId] ?: return
        if (post.capabilities.canReact && !reply.isDeleted) store.toggleReplyReaction(reply.id, emoji)
    }

    fun vote(optionId: Long) {
        val post = store.state.value.posts[postId] ?: return
        if (post.poll?.myVote == optionId) store.retractVote(postId) else store.vote(postId, optionId)
    }

    fun retractVote() = store.retractVote(postId)

    fun toggleFollow() {
        val post = store.state.value.posts[postId] ?: return
        if (uiState.value.viewerId == null) {
            viewModelScope.launch { events.send(FeedPostUiEvent.SignIn) }
            return
        }
        if (local.value.followBusy) return
        local.update { it.copy(followBusy = true) }
        viewModelScope.launch {
            try {
                social.setFollowing(post.author.userId, !uiState.value.followsAuthor)
                sync.clearThrottle(FeedScope.FOLLOWING)
                sync.refresh(FeedScope.FOLLOWING, FeedRefresh.SOFT)
                refreshPost()
                loadReplies(keepPaged = true)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                if (!error.isShownAsRateLimitAlert) events.send(FeedPostUiEvent.Failed(error))
            } finally {
                local.update { it.copy(followBusy = false) }
            }
        }
    }

    fun deletePost() = perform {
        writer.deletePost(postId)
        events.send(FeedPostUiEvent.PostDeleted)
    }

    fun deleteReply(reply: FeedReply) = perform { writer.deleteReply(postId, reply.id) }

    fun reportPost(description: String) {
        writer.reportPost(store.state.value.posts[postId] ?: return, description)
    }

    fun reportReply(reply: FeedReply, description: String) = writer.reportReply(postId, reply, description)

    private fun perform(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                if (!error.isShownAsRateLimitAlert) events.send(FeedPostUiEvent.Failed(error))
            }
        }
    }

    override fun onCleared() {
        repository.unfollow(topicOwner)
    }
}
