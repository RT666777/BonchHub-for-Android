package org.bonchhub.community.feature.feed.ui

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.feed.data.FeedNotice
import org.bonchhub.community.feature.feed.data.FeedNotices
import org.bonchhub.community.feature.feed.data.FeedPostDraft
import org.bonchhub.community.feature.feed.data.FeedRepository
import org.bonchhub.community.feature.feed.data.FeedSync
import org.bonchhub.community.feature.feed.data.FeedWriter
import org.bonchhub.community.feature.feed.domain.FeedAudience
import org.bonchhub.community.feature.feed.domain.FeedDraftContent
import org.bonchhub.community.feature.feed.domain.FeedLesson
import org.bonchhub.community.feature.feed.domain.FeedPollDuration
import org.bonchhub.community.feature.feed.domain.FeedPost
import org.bonchhub.community.feature.feed.domain.FeedReplyPolicy
import org.bonchhub.community.feature.feed.domain.FeedViewer
import org.bonchhub.community.feature.feed.domain.canPublishNew
import org.bonchhub.community.feature.feed.domain.canSaveEdit
import org.bonchhub.community.feature.feed.domain.cleanFeedBody
import org.bonchhub.community.feature.feed.domain.cleanPollOptions
import org.bonchhub.community.feature.feed.domain.hasEdits
import org.bonchhub.community.feature.feed.domain.isDraftEmpty
import org.bonchhub.community.feature.feed.domain.isOutcomeUnknown
import org.bonchhub.community.feature.feed.domain.upcomingFeedLessons
import org.bonchhub.community.feature.tasks.data.TaskLessonCatalog
import org.bonchhub.community.feature.wall.data.AttachmentItem
import org.bonchhub.community.feature.wall.domain.WallException
import org.bonchhub.community.navigation.FeedComposerDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class FeedComposerUiState(
    val isLoading: Boolean = true,
    val isEditRoute: Boolean = false,
    val original: FeedPost? = null,
    val values: FeedComposerValues = FeedComposerValues(),
    val photos: List<AttachmentItem> = emptyList(),
    val lessons: List<FeedLesson> = emptyList(),
    val isPublishing: Boolean = false,
    val failure: Exception? = null,
) {
    val isEditing: Boolean get() = original != null

    val content: FeedDraftContent
        get() = FeedDraftContent(
            text = values.text,
            photoCount = photos.size,
            media = photos.map { it.mediaRef },
            pollOptions = values.pollOptions,
            lesson = values.lesson,
        )

    val canSubmit: Boolean
        get() = !isLoading && !isPublishing && original?.let { canSaveEdit(content, it) } ?: canPublishNew(content)

    val hasUnsavedContent: Boolean
        get() = original?.let { hasEdits(content, it) } ?: !isDraftEmpty(content)
}

sealed interface FeedComposerEvent {
    data object Close : FeedComposerEvent
    data object SignIn : FeedComposerEvent
}

@HiltViewModel
class FeedComposerViewModel @Inject constructor(
    private val repository: FeedRepository,
    private val sync: FeedSync,
    private val writer: FeedWriter,
    private val drafts: FeedComposerDrafts,
    private val notices: FeedNotices,
    private val clock: AppClock,
    lessons: TaskLessonCatalog,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val postId = savedStateHandle.toRoute<FeedComposerDestination>().postId
    private val session = MutableStateFlow<FeedComposerSession?>(null)
    private var sessionKey: String? = null
    private val local = MutableStateFlow(Local())
    private val events = Channel<FeedComposerEvent>(Channel.BUFFERED)
    val uiEvents: Flow<FeedComposerEvent> = events.receiveAsFlow()

    private data class Local(
        val loading: Boolean = true,
        val original: FeedPost? = null,
        val publishing: Boolean = false,
        val failure: Exception? = null,
    )

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val values = session.flatMapLatest { it?.values ?: flowOf(FeedComposerValues()) }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val photos = session.flatMapLatest { it?.attachments?.items ?: flowOf(emptyList()) }

    val uiState: StateFlow<FeedComposerUiState> = combine(
        local,
        values,
        photos,
        lessons.observeUpcoming().map(::upcomingFeedLessons),
    ) { current, values, photos, lessons ->
        FeedComposerUiState(
            isLoading = current.loading,
            isEditRoute = postId != 0L,
            original = current.original,
            values = values,
            photos = photos,
            lessons = lessons,
            isPublishing = current.publishing,
            failure = current.failure,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FeedComposerUiState())

    init {
        viewModelScope.launch { open() }
        viewModelScope.launch {
            repository.viewer.drop(1).collect {
                local.update { it.copy(loading = true, failure = null) }
                open()
            }
        }
    }

    fun retry() {
        local.update { it.copy(loading = true, failure = null) }
        viewModelScope.launch { open() }
    }

    private suspend fun open() {
        val viewer = repository.viewer.first { it !is FeedViewer.Unknown }
        val userId = (viewer as? FeedViewer.SignedIn)?.userId
        if (userId == null) {
            events.send(FeedComposerEvent.SignIn)
            return
        }
        val original = if (postId != 0L) {
            try {
                sync.loadPost(postId)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                local.update { it.copy(loading = false, failure = error) }
                return
            }
        } else {
            null
        }
        sessionKey = if (original == null) "new:$userId" else "edit:$userId:${original.id}"
        session.value = drafts.session(sessionKey!!, original)
        local.update { it.copy(loading = false, original = original) }
    }

    private fun editValues(change: (FeedComposerValues) -> FeedComposerValues) {
        session.value?.values?.update(change)
        local.update { it.copy(failure = null) }
    }

    fun changeText(text: String) = editValues { it.copy(text = text) }

    fun addPhotos(uris: List<Uri>) = session.value?.attachments?.add(uris)

    val acceptsVideos: Boolean get() = repository.acceptsVideos

    fun removePhoto(id: String) = session.value?.attachments?.remove(id)

    fun retryPhoto(id: String) = session.value?.attachments?.retry(id)

    fun makePhotoFirst(id: String) {
        val attachments = session.value?.attachments ?: return
        val index = attachments.items.value.indexOfFirst { it.id == id }
        if (index > 0) attachments.move(index, 0)
    }

    fun addPoll() = editValues { it.copy(pollOptions = listOf("", "")) }

    fun removePoll() = editValues { it.copy(pollOptions = null) }

    fun changePollOption(index: Int, text: String) = editValues { current ->
        current.copy(pollOptions = current.pollOptions?.mapIndexed { at, option -> if (at == index) text else option })
    }

    fun addPollOption() = editValues { current ->
        current.copy(pollOptions = current.pollOptions?.takeIf { it.size < 4 }?.plus(""))
    }

    fun removePollOption(index: Int) = editValues { current ->
        current.copy(pollOptions = current.pollOptions?.filterIndexed { at, _ -> at != index })
    }

    fun selectPollDuration(duration: FeedPollDuration) = editValues { it.copy(pollDuration = duration) }

    fun selectLesson(lesson: FeedLesson?) = editValues { it.copy(lesson = lesson) }

    fun selectAudience(audience: FeedAudience) = editValues { it.copy(audience = audience) }

    fun selectReplyPolicy(policy: FeedReplyPolicy) = editValues { it.copy(replyPolicy = policy) }

    fun submit() {
        val currentSession = session.value ?: return
        val state = uiState.value
        if (!state.canSubmit) return
        local.update { it.copy(publishing = true, failure = null) }
        applicationScope.launch {
            try {
                val values = currentSession.values.value
                val body = cleanFeedBody(values.text)
                val media = currentSession.attachments.uploadedMedia()
                val original = state.original
                if (original != null) {
                    try {
                        writer.edit(original.id, body, media)
                    } catch (_: WallException.PhotoUnavailable) {
                        currentSession.attachments.invalidateUploads()
                        writer.edit(original.id, body, currentSession.attachments.uploadedMedia())
                    }
                } else {
                    try {
                        writer.publish(
                            FeedPostDraft(
                                body = body,
                                media = media,
                                pollOptions = values.pollOptions?.let(::cleanPollOptions),
                                pollDuration = values.pollDuration,
                                lesson = values.lesson,
                                audience = values.audience,
                                replyPolicy = values.replyPolicy,
                                clientPostId = values.clientPostId,
                            ),
                            isRetry = values.isRetry,
                        )
                    } catch (_: WallException.PhotoUnavailable) {
                        currentSession.attachments.invalidateUploads()
                        val retried = currentSession.attachments.uploadedMedia()
                        writer.publish(
                            FeedPostDraft(
                                body = body,
                                media = retried,
                                pollOptions = values.pollOptions?.let(::cleanPollOptions),
                                pollDuration = values.pollDuration,
                                lesson = values.lesson,
                                audience = values.audience,
                                replyPolicy = values.replyPolicy,
                                clientPostId = values.clientPostId,
                            ),
                            isRetry = true,
                        )
                    }
                }
                sessionKey?.let { drafts.discard(it, sent = true) }
                events.send(FeedComposerEvent.Close)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                if (state.original == null && isOutcomeUnknown(error)) {
                    currentSession.values.update { it.copy(isRetry = true) }
                }
                local.update { it.copy(failure = error) }
                if (state.original == null && !error.isShownAsRateLimitAlert) {
                    notices.post(FeedNotice.DraftKept(clockMillis()))
                }
            } finally {
                local.update { it.copy(publishing = false) }
            }
        }
    }

    fun discard() {
        sessionKey?.let(drafts::discard)
        session.value = null
        applicationScope.launch { events.send(FeedComposerEvent.Close) }
    }

    private fun clockMillis(): Long = clock.instant().toEpochMilli()
}
