package org.bonchhub.community.feature.wall.ui.thread

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.messenger.data.MessengerRepository
import org.bonchhub.community.feature.wall.data.PreparedPhoto
import org.bonchhub.community.feature.wall.data.UploadedCommentPhoto
import org.bonchhub.community.feature.wall.data.WallPostStore
import org.bonchhub.community.feature.wall.data.WallReports
import org.bonchhub.community.feature.wall.data.WallRepository
import org.bonchhub.community.feature.wall.data.wallPostTopic
import org.bonchhub.community.feature.wall.domain.CommentPhoto
import org.bonchhub.community.feature.wall.domain.CommentThreadEvent
import org.bonchhub.community.feature.wall.domain.CommentThreadLedger
import org.bonchhub.community.feature.wall.domain.CommentThreadPage
import org.bonchhub.community.feature.wall.domain.ReactionCatalog
import org.bonchhub.community.feature.wall.domain.ThreadComment
import org.bonchhub.community.feature.wall.domain.WallCapabilities
import org.bonchhub.community.feature.wall.domain.WallException
import org.bonchhub.community.feature.wall.domain.WallPost
import org.bonchhub.community.feature.wall.domain.WallPostThreadEvent
import org.bonchhub.community.feature.wall.ui.WallPhase
import org.bonchhub.community.navigation.WallPostDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

@Immutable
data class CommentPhotoDraftState(
    val uri: String,
    val width: Int?,
    val height: Int?,
    val isUploading: Boolean,
    val failure: Exception?,
)

@Immutable
data class WallThreadUiState(
    val postId: Long = 0,
    val post: WallPost? = null,
    val isPostGone: Boolean = false,
    val capabilities: WallCapabilities = WallCapabilities.Unknown,
    val phase: WallPhase = WallPhase.LOADING,
    val failure: Exception? = null,
    val comments: List<ThreadComment> = emptyList(),
    val canLoadHistory: Boolean = false,
    val isLoadingHistory: Boolean = false,
    val viewerId: String? = null,
    val photoDraft: CommentPhotoDraftState? = null,
    val now: Instant = Instant.EPOCH,
) {
    val canComment: Boolean get() = capabilities.canComment && !isPostGone
}

sealed interface WallThreadEvent {
    data class ActionFailed(val error: Exception) : WallThreadEvent
    data object ReportSent : WallThreadEvent
    data object PostDeleted : WallThreadEvent
}

@HiltViewModel
class WallThreadViewModel @Inject constructor(
    private val repository: WallRepository,
    private val store: WallPostStore,
    private val reports: WallReports,
    messenger: MessengerRepository,
    private val clock: AppClock,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val postId = savedStateHandle.toRoute<WallPostDestination>().postId

    private data class Thread(
        val phase: WallPhase = WallPhase.LOADING,
        val failure: Exception? = null,
        val comments: List<ThreadComment> = emptyList(),
        val canLoadHistory: Boolean = false,
        val isLoadingHistory: Boolean = false,
        val capabilities: WallCapabilities = WallCapabilities.Unknown,
        val isPostGone: Boolean = false,
    )

    private val ledger = CommentThreadLedger()
    private val thread = MutableStateFlow(Thread())
    private val reactionRequestsInFlight = HashSet<Long>()
    private val events = Channel<WallThreadEvent>(Channel.BUFFERED)
    private val topicOwner = "wall-thread:${UUID.randomUUID()}"

    private var photoDraft: PhotoDraft? = null
    private val _photoDraft = MutableStateFlow<CommentPhotoDraftState?>(null)

    val uiEvents: Flow<WallThreadEvent> = events.receiveAsFlow()
    val reactionFailures: Flow<Exception> = store.reactionFailures

    val uiState: StateFlow<WallThreadUiState> = combine(
        thread,
        store.posts.map { it[postId] },
        repository.viewerId,
        messenger.observeRelations().map { it.blocked },
        _photoDraft,
    ) { thread, post, viewerId, blocked, draft ->
        WallThreadUiState(
            postId = postId,
            post = post.takeUnless { thread.isPostGone },
            isPostGone = thread.isPostGone,
            capabilities = thread.capabilities,
            phase = thread.phase,
            failure = thread.failure,
            comments = thread.comments.filter { it.authorUserId !in blocked },
            canLoadHistory = thread.canLoadHistory,
            isLoadingHistory = thread.isLoadingHistory,
            viewerId = viewerId,
            photoDraft = draft,
            now = clock.instant(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WallThreadUiState(postId = postId))

    init {
        repository.follow(topicOwner, setOf(wallPostTopic(postId)))
        viewModelScope.launch { repository.threadEvents(postId).collect(::apply) }
        viewModelScope.launch {
            repository.resubscribed.collect {
                launch { refreshPost() }
                catchUpAfterReconnect()
            }
        }
        viewModelScope.launch { refreshPost() }
        viewModelScope.launch { loadFirstPage() }
    }

    private suspend fun refreshPost() {
        try {
            val (post, capabilities) = repository.post(postId)
            store.merge(listOf(post))
            thread.update { it.copy(capabilities = capabilities) }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: WallException.NotFound) {
            markGone()
        } catch (_: Exception) {
        }
    }

    fun retry() {
        viewModelScope.launch { loadFirstPage() }
    }

    private suspend fun loadFirstPage() {
        thread.update { it.copy(phase = WallPhase.LOADING, failure = null) }
        try {
            val page = page(beforeId = null)
            ledger.reset(page)
            publish { it.copy(phase = WallPhase.LOADED) }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            thread.update { it.copy(phase = WallPhase.FAILED, failure = error) }
        }
    }

    fun loadHistory() {
        val cursor = ledger.nextHistoryBeforeId
        if (!ledger.hasMoreHistory || cursor == null || thread.value.isLoadingHistory) return
        thread.update { it.copy(isLoadingHistory = true) }
        viewModelScope.launch {
            try {
                ledger.prependHistory(page(beforeId = cursor))
                publish()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
            } finally {
                thread.update { it.copy(isLoadingHistory = false) }
            }
        }
    }

    private suspend fun page(beforeId: Long?): CommentThreadPage = try {
        val (page, capabilities) = repository.comments(postId, beforeId, PAGE_SIZE)
        thread.update { it.copy(capabilities = capabilities) }
        page
    } catch (notFound: WallException.NotFound) {
        markGone()
        throw notFound
    }

    private suspend fun catchUpAfterReconnect() {
        if (thread.value.phase == WallPhase.LOADING) return
        val collected = ArrayList<ThreadComment>()
        var beforeId: Long? = null
        var oldest: CommentThreadPage? = null
        for (attempt in 0 until CATCH_UP_PAGE_CAP) {
            val page = try {
                page(beforeId)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                return
            }
            oldest = page
            collected.addAll(0, page.comments)
            if (ledger.intersects(page.comments) || !page.hasMore) {
                ledger.merge(collected)
                publish()
                return
            }
            beforeId = page.nextBeforeId ?: break
        }
        val last = oldest ?: return
        ledger.reset(CommentThreadPage(collected, last.nextBeforeId, last.hasMore))
        publish()
    }

    private fun apply(event: WallPostThreadEvent) {
        when (event) {
            is WallPostThreadEvent.Comment -> when (val comment = event.event) {
                is CommentThreadEvent.Created -> {
                    ledger.upsert(comment.comment)
                    store.applyCommentsCount(comment.commentsCount, postId)
                }
                is CommentThreadEvent.Deleted -> {
                    ledger.markDeleted(comment.commentId)
                    store.applyCommentsCount(comment.commentsCount, postId)
                }
                is CommentThreadEvent.Reactions -> ledger.applyBroadcastReactions(comment.commentId, comment.reactions)
            }
            is WallPostThreadEvent.PostUpdated -> store.merge(listOf(event.post))
            is WallPostThreadEvent.PostReactions -> store.applyBroadcast(event.reactions, postId)
            WallPostThreadEvent.PostDeleted -> markGone()
        }
        publish()
    }

    private fun markGone() {
        if (thread.value.isPostGone) return
        thread.update { it.copy(isPostGone = true) }
        store.remove(postId)
    }

    fun pickPhoto(uri: Uri) {
        photoDraft?.cancel()
        val draft = PhotoDraft(uri.toString())
        photoDraft = draft
        _photoDraft.value = CommentPhotoDraftState(uri.toString(), null, null, isUploading = true, failure = null)
        draft.upload = applicationScope.async {
            val prepared = repository.preparePhoto(uri)
            draft.prepared = prepared
            if (photoDraft === draft) {
                _photoDraft.update { it?.copy(width = prepared.width, height = prepared.height) }
            }
            repository.uploadCommentPhoto(prepared)
        }
        viewModelScope.launch {
            val failure = try {
                draft.upload?.await()
                null
            } catch (cancellation: CancellationException) {
                if (draft.isCancelled) return@launch
                throw cancellation
            } catch (error: Exception) {
                error
            }
            if (photoDraft === draft) _photoDraft.update { it?.copy(isUploading = false, failure = failure) }
        }
    }

    fun removePhoto() {
        photoDraft?.cancel()
        photoDraft = null
        _photoDraft.value = null
    }

    fun send(body: String): Boolean {
        val draft = photoDraft
        val trimmed = body.trim()
        if (trimmed.isEmpty() && draft == null) return false
        if (!thread.value.capabilities.canComment) return false
        photoDraft = null
        _photoDraft.value = null

        viewModelScope.launch {
            val viewer = repository.currentViewer() ?: return@launch
            val localPhoto = draft?.prepared?.let { CommentPhoto.Local(draft.uri, it.width, it.height) }
                ?: draft?.let { CommentPhoto.Local(it.uri, 1, 1) }
            val pending = ThreadComment.pending(
                postId = postId,
                clientCommentId = UUID.randomUUID().toString(),
                authorUserId = viewer.userId,
                authorName = viewer.name,
                authorAvatarUrl = viewer.avatarUrl,
                body = trimmed,
                photo = localPhoto,
                now = clock.instant(),
            )
            ledger.upsert(pending)
            publish()
            confirm(pending, draft)
        }
        return true
    }

    private suspend fun confirm(pending: ThreadComment, draft: PhotoDraft?) {
        val key = pending.clientCommentId ?: return
        val result = applicationScope.async {
            val photoId = draft?.upload?.await()?.photoId
            repository.createComment(postId, pending.body, photoId, key)
        }
        try {
            val created = result.await()
            val countCameFromSocket = ledger.containsConfirmed(created.key)
            ledger.upsert(created)
            if (!countCameFromSocket) {
                store.post(postId)?.let { store.applyCommentsCount(it.commentsCount + 1, postId) }
            }
            publish()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            ledger.removeIfPending(pending.key)
            publish()
            if (!error.isShownAsRateLimitAlert) events.send(WallThreadEvent.ActionFailed(error))
        }
    }

    fun toggleCommentReaction(emoji: String, commentKey: String) {
        if (!thread.value.capabilities.canReact) return
        val comment = ledger.comments.firstOrNull { it.key == commentKey } ?: return
        val serverId = comment.serverId ?: return
        if (comment.isDeleted) return
        val canonical = ReactionCatalog.canonical(emoji)
        val current = comment.reactions.knownMine
        ledger.beginReaction(serverId, if (current == canonical) null else canonical)
        publish()
        if (reactionRequestsInFlight.add(serverId)) {
            viewModelScope.launch { syncCommentReaction(serverId) }
        }
    }

    private suspend fun syncCommentReaction(serverId: Long) {
        try {
            while (true) {
                val desired = ledger.desiredReaction(serverId) ?: return
                try {
                    val update = repository.setCommentReaction(serverId, postId, desired.emoji?.let(ReactionCatalog::display))
                    val settled = ledger.applyReactionResponse(serverId, update.reactions)
                    publish()
                    if (settled) return
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    ledger.abandonReaction(serverId)
                    publish()
                    if (!error.isShownAsRateLimitAlert && error !is WallException.NotFound && error !is WallException.Refused) {
                        events.send(WallThreadEvent.ActionFailed(error))
                    }
                    return
                }
            }
        } finally {
            reactionRequestsInFlight.remove(serverId)
        }
    }

    fun togglePostReaction(emoji: String) {
        if (!thread.value.capabilities.canReact) return
        store.toggleReaction(emoji, postId)
    }

    fun deleteComment(comment: ThreadComment) {
        val serverId = comment.serverId ?: return
        perform {
            val deletion = repository.deleteComment(serverId)
            ledger.markDeleted(deletion.commentId)
            store.applyCommentsCount(deletion.commentsCount, postId)
            publish()
        }
    }

    fun deletePost() {
        perform {
            repository.deletePost(postId)
            markGone()
            events.send(WallThreadEvent.PostDeleted)
        }
    }

    fun reportComment(comment: ThreadComment, description: String) = perform {
        reports.reportComment(comment, description)
        events.send(WallThreadEvent.ReportSent)
    }

    fun reportPost(description: String) {
        val post = store.post(postId) ?: return
        perform {
            reports.reportPost(post, description)
            events.send(WallThreadEvent.ReportSent)
        }
    }

    private fun perform(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                if (!error.isShownAsRateLimitAlert) events.send(WallThreadEvent.ActionFailed(error))
            }
        }
    }

    private fun publish(change: (Thread) -> Thread = { it }) {
        thread.update {
            change(it).copy(
                comments = ledger.comments,
                canLoadHistory = ledger.hasMoreHistory && ledger.nextHistoryBeforeId != null,
            )
        }
    }

    override fun onCleared() {
        repository.unfollow(topicOwner)
        photoDraft?.cancel()
    }

    private class PhotoDraft(val uri: String) {
        @Volatile var prepared: PreparedPhoto? = null
        var upload: Deferred<UploadedCommentPhoto>? = null
        var isCancelled = false
            private set

        fun cancel() {
            isCancelled = true
            upload?.cancel()
        }
    }

    private companion object {
        const val PAGE_SIZE = 30

        const val CATCH_UP_PAGE_CAP = 3
    }
}
