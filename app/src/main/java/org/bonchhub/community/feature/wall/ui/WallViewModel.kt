package org.bonchhub.community.feature.wall.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.messenger.data.MessengerRepository
import org.bonchhub.community.feature.username.domain.UsernameDirectory
import org.bonchhub.community.feature.wall.data.WallPostStore
import org.bonchhub.community.feature.wall.data.WallReports
import org.bonchhub.community.feature.wall.data.WallRepository
import org.bonchhub.community.feature.wall.data.wallTopic
import org.bonchhub.community.feature.wall.domain.WallCapabilities
import org.bonchhub.community.feature.wall.domain.WallEvent
import org.bonchhub.community.feature.wall.domain.WallFeedOrder
import org.bonchhub.community.feature.wall.domain.WallPage
import org.bonchhub.community.feature.wall.domain.WallPost
import org.bonchhub.community.navigation.PublicProfileDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

enum class WallPhase { LOADING, LOADED, FAILED }

@Immutable
data class WallUiState(
    val ownerUserId: String? = null,
    val viewerId: String? = null,
    val phase: WallPhase = WallPhase.LOADING,
    val failure: Exception? = null,
    val posts: List<WallPost> = emptyList(),
    val postsCount: Int? = null,
    val capabilities: WallCapabilities = WallCapabilities.Unknown,
    val isLoadingMore: Boolean = false,
    val canLoadMore: Boolean = false,
    val editingPostId: Long? = null,
    val now: Instant = Instant.EPOCH,
) {
    val isLoaded: Boolean get() = phase == WallPhase.LOADED
}

sealed interface WallUiEvent {
    data class ActionFailed(val error: Exception) : WallUiEvent
    data object ReportSent : WallUiEvent
}

abstract class WallViewModel(
    private val repository: WallRepository,
    private val store: WallPostStore,
    private val composers: WallComposers,
    private val reports: WallReports,
    messenger: MessengerRepository,
    private val clock: AppClock,
    private val applicationScope: CoroutineScope,
) : ViewModel(), WallActions {
    private data class Feed(
        val ownerUserId: String? = null,
        val phase: WallPhase = WallPhase.LOADING,
        val failure: Exception? = null,
        val order: WallFeedOrder = WallFeedOrder(),
        val capabilities: WallCapabilities = WallCapabilities.Unknown,
        val postsCount: Int? = null,
        val isLoadingMore: Boolean = false,
    )

    private val feed = MutableStateFlow(Feed())
    private val _editor = MutableStateFlow<WallComposer?>(null)
    private val _composer = MutableStateFlow<WallComposer?>(null)
    private val events = Channel<WallUiEvent>(Channel.BUFFERED)
    private val _isRefreshing = MutableStateFlow(false)

    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val topicOwner = "wall-feed:${UUID.randomUUID()}"
    private var firstPageJob: Job? = null

    val composer: StateFlow<WallComposer?> = _composer.asStateFlow()

    val editor: StateFlow<WallComposer?> = _editor.asStateFlow()

    val uiEvents: Flow<WallUiEvent> = events.receiveAsFlow()

    val reactionFailures: Flow<Exception> = store.reactionFailures

    val uiState: StateFlow<WallUiState> = combine(
        feed,
        store.posts,
        repository.viewerId,
        messenger.observeRelations().map { it.blocked },
        _editor,
    ) { feed, posts, viewerId, blocked, editor ->
        val owner = feed.ownerUserId
        val visible = if (owner == null) emptyList() else feed.order.visible(owner, blocked) { posts[it]?.author?.userId }
        WallUiState(
            ownerUserId = owner,
            viewerId = viewerId,
            phase = feed.phase,
            failure = feed.failure,
            posts = visible.mapNotNull(posts::get),
            postsCount = feed.postsCount,
            capabilities = feed.capabilities,
            isLoadingMore = feed.isLoadingMore,
            canLoadMore = feed.phase == WallPhase.LOADED && feed.order.canLoadMore,
            editingPostId = editor?.editingPostId,
            now = clock.instant(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WallUiState())

    protected abstract val ownerUserId: Flow<String?>

    protected fun start() {
        viewModelScope.launch {
            ownerUserId.distinctUntilChanged().collectLatest { owner ->
                firstPageJob?.cancel()
                cancelEditing()
                feed.value = Feed(ownerUserId = owner)
                _composer.value = owner?.let(composers::draft)
                if (owner == null) return@collectLatest
                try {
                    follow(owner)
                } finally {
                    repository.unfollow(topicOwner)
                }
            }
        }
    }

    private suspend fun follow(owner: String) = coroutineScope {
        repository.follow(topicOwner, setOf(wallTopic(owner)))
        launch { repository.wallEvents(owner).collect { apply(it, owner) } }
        launch { repository.resubscribed.collect { refreshNow() } }
        reload()
    }

    override fun reload() {
        firstPageJob?.cancel()
        firstPageJob = viewModelScope.launch { loadFirstPage() }
    }

    fun refresh() {
        if (feed.value.ownerUserId == null) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                refreshNow()
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private suspend fun refreshNow() {
        firstPageJob?.cancel()
        val job = viewModelScope.launch { loadFirstPage() }
        firstPageJob = job
        job.join()
    }

    private suspend fun loadFirstPage() {
        val owner = feed.value.ownerUserId ?: return
        if (feed.value.phase != WallPhase.LOADED) feed.update { it.copy(phase = WallPhase.LOADING, failure = null) }
        try {
            apply(repository.page(owner, beforeId = null, limit = PAGE_SIZE))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            if (feed.value.phase != WallPhase.LOADED) {
                feed.update { it.copy(phase = WallPhase.FAILED, failure = error) }
            }
        }
    }

    private fun apply(page: WallPage) {
        if (page.ownerUserId != feed.value.ownerUserId) return
        store.merge(page.posts + listOfNotNull(page.pinned))
        feed.update {
            it.copy(
                phase = WallPhase.LOADED,
                failure = null,
                order = it.order.withFirstPage(page.posts.map(WallPost::id), page.pinned?.id, page.nextBeforeId, page.hasMore),
                capabilities = page.capabilities,
                postsCount = page.postsCount ?: it.postsCount,
            )
        }
    }

    override fun loadMore() {
        val current = feed.value
        val owner = current.ownerUserId ?: return
        val cursor = current.order.nextBeforeId
        if (current.phase != WallPhase.LOADED || !current.order.canLoadMore || current.isLoadingMore || cursor == null) return
        feed.update { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            try {
                val page = repository.page(owner, beforeId = cursor, limit = PAGE_SIZE)
                store.merge(page.posts)
                feed.update { it.copy(order = it.order.withOlderPage(page.posts.map(WallPost::id), page.nextBeforeId, page.hasMore)) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
            } finally {
                feed.update { it.copy(isLoadingMore = false) }
            }
        }
    }

    private fun apply(event: WallEvent, owner: String) {
        when (event) {
            is WallEvent.Created -> {
                store.merge(listOf(event.post))
                feed.update { it.copy(order = it.order.withNewPost(event.post.id), postsCount = event.postsCount) }
            }
            is WallEvent.Updated -> if (store.post(event.post.id) != null) store.merge(listOf(event.post))
            is WallEvent.Deleted -> forget(event.postId, event.postsCount)
            is WallEvent.Pinned -> setPinnedLocally(event.postId, owner)
            is WallEvent.Reactions -> store.applyBroadcast(event.reactions, event.postId)
            is WallEvent.CommentsCount -> store.applyCommentsCount(event.count, event.postId)
            WallEvent.CapabilitiesChanged -> reload()
        }
    }

    private fun forget(postId: Long, postsCount: Int) {
        if (_editor.value?.editingPostId == postId) cancelEditing()
        feed.update { it.copy(order = it.order.without(postId), postsCount = postsCount) }
        store.remove(postId)
    }

    private fun setPinnedLocally(postId: Long?, owner: String) {
        feed.update { it.copy(order = it.order.withPinned(postId)) }
        store.applyPinned(postId, owner)
    }

    override fun publish() {
        val composer = _composer.value ?: return
        val owner = feed.value.ownerUserId ?: return
        applicationScope.launch {
            composer.submit { body, photoIds ->
                val post = repository.createPost(owner, body, photoIds)
                store.merge(listOf(post))
                feed.update {
                    if (post.id in it.order.postIds) {
                        it
                    } else {
                        it.copy(order = it.order.withNewPost(post.id), postsCount = (it.postsCount ?: 0) + 1)
                    }
                }
            }
        }
    }

    override fun beginEditing(post: WallPost) {
        if (_editor.value?.editingPostId == post.id) return
        _editor.value?.discard()
        _editor.value = composers.editor(post)
    }

    override fun cancelEditing() {
        _editor.value?.discard()
        _editor.value = null
    }

    override fun saveEditing() {
        val editor = _editor.value ?: return
        val postId = editor.editingPostId ?: return
        viewModelScope.launch {
            val saved = editor.submit { body, photoIds ->
                store.merge(listOf(repository.updatePost(postId, body, photoIds)))
            }
            if (saved && _editor.value === editor) _editor.value = null
        }
    }

    override fun delete(post: WallPost) {
        if (_editor.value?.editingPostId == post.id) cancelEditing()
        perform {
            val count = repository.deletePost(post.id)
            forget(post.id, count)
        }
    }

    override fun togglePin(post: WallPost) {
        val owner = feed.value.ownerUserId ?: return
        perform {
            val pinned = repository.setPinned(post.id, pinned = !post.isPinned)
            setPinnedLocally(pinned, owner)
        }
    }

    override fun toggleReaction(emoji: String, postId: Long) {
        if (!feed.value.capabilities.canReact) return
        store.toggleReaction(emoji, postId)
    }

    override fun report(post: WallPost, description: String) {
        perform {
            reports.reportPost(post, description)
            events.send(WallUiEvent.ReportSent)
        }
    }

    private fun perform(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                if (!error.isShownAsRateLimitAlert) events.send(WallUiEvent.ActionFailed(error))
            }
        }
    }

    override fun onCleared() {
        _editor.value?.discard()
        repository.unfollow(topicOwner)
    }

    private companion object {
        const val PAGE_SIZE = 20
    }
}

@HiltViewModel
class OwnWallViewModel @Inject constructor(
    repository: WallRepository,
    store: WallPostStore,
    composers: WallComposers,
    reports: WallReports,
    messenger: MessengerRepository,
    clock: AppClock,
    @ApplicationScope applicationScope: CoroutineScope,
) : WallViewModel(repository, store, composers, reports, messenger, clock, applicationScope) {
    override val ownerUserId: Flow<String?> = repository.viewerId

    init {
        start()
    }
}

@HiltViewModel
class PublicWallViewModel @Inject constructor(
    repository: WallRepository,
    store: WallPostStore,
    composers: WallComposers,
    reports: WallReports,
    messenger: MessengerRepository,
    clock: AppClock,
    @ApplicationScope applicationScope: CoroutineScope,
    usernames: UsernameDirectory,
    savedStateHandle: SavedStateHandle,
) : WallViewModel(repository, store, composers, reports, messenger, clock, applicationScope) {
    private val route = savedStateHandle.toRoute<PublicProfileDestination>()

    private val resolvedOwner = MutableStateFlow(
        route.userId.ifEmpty { usernames.peek(route.username)?.userId.orEmpty() }.ifEmpty { null },
    )

    override val ownerUserId: Flow<String?> = resolvedOwner

    init {
        start()
        if (resolvedOwner.value == null && route.username.isNotEmpty()) {
            viewModelScope.launch {
                try {
                    resolvedOwner.value = usernames.profile(route.username)?.userId
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                }
            }
        }
    }
}
