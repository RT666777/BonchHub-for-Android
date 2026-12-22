package org.bonchhub.community.feature.teachers.ui

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.core.ui.LoadTrigger
import org.bonchhub.community.core.ui.ScreenLoader
import org.bonchhub.community.feature.lesson.data.RoomPhotosRepository
import org.bonchhub.community.feature.lesson.domain.RoomPhoto
import org.bonchhub.community.feature.navigator.data.RoomLocator
import org.bonchhub.community.feature.schedule.domain.formatRooms
import org.bonchhub.community.feature.teachers.data.TeacherDetails
import org.bonchhub.community.feature.teachers.data.TeachersRepository
import org.bonchhub.community.feature.teachers.domain.OwnReviewSnapshot
import org.bonchhub.community.feature.teachers.domain.OwnTeacherReview
import org.bonchhub.community.feature.teachers.domain.ReviewContent
import org.bonchhub.community.feature.teachers.domain.ReviewLimits
import org.bonchhub.community.feature.teachers.domain.ReviewRefusal
import org.bonchhub.community.feature.teachers.domain.ReviewRefusedException
import org.bonchhub.community.feature.teachers.domain.TeacherLesson
import org.bonchhub.community.feature.teachers.domain.TeacherReview
import org.bonchhub.community.feature.teachers.domain.TeacherSummaryBlock
import org.bonchhub.community.feature.teachers.domain.teacherSummaryBlockOf
import org.bonchhub.community.feature.teachers.domain.asRefusal
import org.bonchhub.community.feature.teachers.domain.withOwnFirst
import org.bonchhub.community.feature.teachertags.ui.TeacherTagsController
import org.bonchhub.community.feature.teachertags.ui.TeacherTagsControllerFactory
import org.bonchhub.community.navigation.TeacherDetailDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

enum class TeacherTab { REVIEWS, LESSONS }

@Immutable
data class TeacherDetailUiState(
    val details: TeacherDetails? = null,
    val lessons: List<TeacherLesson>? = null,
    val status: LoadStatus = LoadStatus(),
    val tab: TeacherTab = TeacherTab.REVIEWS,
    val canWriteReview: Boolean = false,
    val summary: TeacherSummaryBlock = TeacherSummaryBlock.Hidden,
    val today: LocalDate = LocalDate.MIN,
    val reviews: List<TeacherReview> = emptyList(),
    val ownReview: OwnReviewState = OwnReviewState(),
    val composer: ReviewComposerState? = null,
    val openLesson: TeacherLesson? = null,
    val room: RoomState = RoomState(),
)

@Immutable
data class RoomState(
    val photos: List<RoomPhoto>? = null,
    val isUploading: Boolean = false,
    val submitted: Boolean = false,
    val isOnTheMap: Boolean = false,
)

@Immutable
data class OwnReviewState(
    val review: OwnTeacherReview? = null,
    val isKnown: Boolean = false,
    val limits: ReviewLimits = ReviewLimits.Unknown,
    val isWriting: Boolean = false,
    val now: Instant = Instant.EPOCH,
) {
    val canEdit: Boolean get() = limits.canEdit(now)
}

sealed interface ReviewComposerMode {
    data object Create : ReviewComposerMode
    data class Edit(val reviewId: Int, val original: ReviewContent) : ReviewComposerMode
}

@Immutable
data class ReviewComposerState(
    val mode: ReviewComposerMode,
    val refusal: ReviewRefusal? = null,
)

sealed interface TeacherDetailEvent {
    data object ReviewPublished : TeacherDetailEvent
    data object ReviewSaved : TeacherDetailEvent
    data object ReviewDeleted : TeacherDetailEvent
    data class ReviewRefused(val refusal: ReviewRefusal, val now: Instant) : TeacherDetailEvent
    data object PhotoSent : TeacherDetailEvent
    data object PhotoRejected : TeacherDetailEvent
    data object PhotoFailed : TeacherDetailEvent
}

@HiltViewModel
class TeacherDetailViewModel @Inject constructor(
    private val repository: TeachersRepository,
    private val roomPhotos: RoomPhotosRepository,
    private val roomLocator: RoomLocator,
    private val accounts: AccountRepository,
    private val clock: AppClock,
    tagsFactory: TeacherTagsControllerFactory,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val teacherId = savedStateHandle.toRoute<TeacherDetailDestination>().teacherId

    private val loader = ScreenLoader(viewModelScope)
    private val tab = MutableStateFlow(TeacherTab.REVIEWS)
    private val isWritingReview = MutableStateFlow(false)
    private val composer = MutableStateFlow<ReviewComposerState?>(null)

    private val userId: StateFlow<String?> = accounts.account
        .map { it?.userId }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val openLessonId = MutableStateFlow<String?>(null)

    private val localRoom = MutableStateFlow(LocalRoom())

    private val lessonsCheckFoundNothing = MutableStateFlow(false)

    private var lessonsCheck: Job? = null
    private var roomCheck: Job? = null

    private val eventChannel = Channel<TeacherDetailEvent>(1, BufferOverflow.DROP_OLDEST)
    val events: Flow<TeacherDetailEvent> = eventChannel.receiveAsFlow()

    private val details: StateFlow<TeacherDetails?> =
        repository.details(teacherId).observe(repository.sharedKey)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val tags: TeacherTagsController = tagsFactory.create(
        scope = viewModelScope,
        teachers = details.map { mapOf(teacherId to it?.profile?.fullName.orEmpty()) },
    )

    private val lessons: StateFlow<List<TeacherLesson>?> =
        repository.lessons(teacherId).observe(repository.sharedKey)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private val openLesson: StateFlow<TeacherLesson?> =
        combine(lessons, openLessonId) { list, id ->
            if (id == null) null else list?.firstOrNull { it.id == id }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ownSnapshot: StateFlow<OwnReviewSnapshot?> = userId
        .flatMapLatest { user ->
            if (user == null) flowOf(null) else repository.ownReview(teacherId).observe(user)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private val ownReviewState: Flow<OwnReviewState> =
        combine(ownSnapshot, isWritingReview) { snapshot, writing ->
            OwnReviewState(
                review = snapshot?.review,
                isKnown = snapshot != null,
                limits = snapshot?.limits ?: ReviewLimits.Unknown,
                isWriting = writing,
                now = clock.instant(),
            )
        }

    val uiState: StateFlow<TeacherDetailUiState> = combine(
        details,
        combine(lessons, lessonsCheckFoundNothing, ::Pair),
        loader.status,
        combine(tab, ownReviewState, composer, ::Triple),
        combine(accounts.isLinked, openLesson, roomState(), ::Triple),
    ) { details, (lessons, foundNothing), status, (tab, own, composer), (isLinked, open, room) ->
        TeacherDetailUiState(
            details = details,
            lessons = when {
                lessons != null -> lessons
                foundNothing -> emptyList()
                else -> null
            },
            status = status,
            tab = tab,
            canWriteReview = isLinked,
            summary = if (details == null) {
                TeacherSummaryBlock.Hidden
            } else {
                teacherSummaryBlockOf(
                    summary = details.summary,
                    reviewCount = maxOf(details.profile.reviewCount, details.reviews.size),
                )
            },
            today = clock.today(),
            reviews = details?.reviews.orEmpty().withOwnFirst(own.review, fallbackDate = clock.today()),
            ownReview = own,
            composer = composer,
            openLesson = open,
            room = room,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = TeacherDetailUiState(),
    )

    init {
        viewModelScope.launch {
            val section = repository.details(teacherId)
            when {
                section.peek(repository.sharedKey) == null -> load(LoadTrigger.INITIAL)
                !section.isFresh(repository.sharedKey) -> load(LoadTrigger.BACKGROUND)
            }
        }
        viewModelScope.launch {
            userId.collect { user -> if (user != null) refreshOwnReview(user, force = false) }
        }
    }

    fun onLessonOpened(lessonId: String) {
        if (openLessonId.value != lessonId) {
            openLessonId.value = lessonId
            localRoom.value = LocalRoom()
        }
        roomCheck?.cancel()
        roomCheck = viewModelScope.launch {
            val lesson = openLesson.first { it?.id == lessonId } ?: return@launch
            localRoom.update { it.copy(mapPlaceId = roomLocator.locate(lesson.rooms)) }

            val room = lesson.photoRoom() ?: return@launch
            try {
                val section = roomPhotos.photosSection(room)
                if (!section.isFresh()) section.refresh()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
            }
        }
    }

    fun onLessonClosed() {
        roomCheck?.cancel()
        openLessonId.value = null
    }

    fun mapPlaceId(): String? = localRoom.value.mapPlaceId

    fun onPhotoPicked(uri: Uri) {
        val room = openLesson.value?.photoRoom() ?: return
        if (localRoom.value.isUploading) return

        viewModelScope.launch {
            val user = accounts.account.first()?.userId ?: return@launch
            localRoom.update { it.copy(isUploading = true) }
            try {
                roomPhotos.suggest(userId = user, roomName = room, image = uri)
                localRoom.update { it.copy(submitted = true) }
                eventChannel.trySend(TeacherDetailEvent.PhotoSent)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                eventChannel.trySend(
                    if (error is ApiException && error.statusCode == FORBIDDEN) {
                        TeacherDetailEvent.PhotoRejected
                    } else {
                        TeacherDetailEvent.PhotoFailed
                    },
                )
            } finally {
                localRoom.update { it.copy(isUploading = false) }
            }
        }
    }

    fun onTabSelected(value: TeacherTab) {
        tab.value = value
        if (value == TeacherTab.LESSONS) loadLessons()
    }

    fun onRefresh() {
        load(LoadTrigger.USER)
        tags.refresh()
        if (tab.value == TeacherTab.LESSONS) loadLessons(force = true)
        userId.value?.let { viewModelScope.launch { refreshOwnReview(it, force = true) } }
    }

    fun onRetry() = load(LoadTrigger.INITIAL)

    fun onWriteReview() {
        val own = ownSnapshot.value
        if (own?.review != null) return onEditReview()
        val now = clock.instant()
        own?.limits?.activeCreateBlock(now)?.let { block ->
            eventChannel.trySend(TeacherDetailEvent.ReviewRefused(block.asRefusal(), now))
            return
        }
        composer.value = ReviewComposerState(ReviewComposerMode.Create)
    }

    fun onEditReview() {
        val snapshot = ownSnapshot.value ?: return
        val review = snapshot.review ?: return
        val now = clock.instant()
        if (!snapshot.limits.canEdit(now)) {
            eventChannel.trySend(
                TeacherDetailEvent.ReviewRefused(
                    ReviewRefusal.EditLimit(snapshot.limits.editsPerDay, snapshot.limits.editAvailableAt),
                    now,
                ),
            )
            return
        }
        composer.value = ReviewComposerState(ReviewComposerMode.Edit(review.id, review.content))
    }

    fun onComposerDismissed() {
        composer.value = null
    }

    fun onComposerSubmitted(content: ReviewContent) {
        val state = composer.value ?: return
        if (isWritingReview.value) return
        composer.value = state.copy(refusal = null)

        writeReview(
            onRefused = { refusal ->
                val open = composer.value
                if (open?.mode == state.mode) {
                    composer.value = open.copy(refusal = refusal)
                } else {
                    eventChannel.trySend(TeacherDetailEvent.ReviewRefused(refusal, clock.instant()))
                }
            },
        ) { user ->
            when (val mode = state.mode) {
                ReviewComposerMode.Create -> {
                    repository.createReview(user, teacherId, content)
                    TeacherDetailEvent.ReviewPublished
                }

                is ReviewComposerMode.Edit -> {
                    repository.updateReview(user, teacherId, mode.reviewId, content)
                    TeacherDetailEvent.ReviewSaved
                }
            }.also { if (composer.value?.mode == state.mode) composer.value = null }
        }
    }

    fun onDeleteReview() {
        val review = ownSnapshot.value?.review ?: return
        writeReview(
            onRefused = { refusal ->
                eventChannel.trySend(TeacherDetailEvent.ReviewRefused(refusal, clock.instant()))
            },
        ) { user ->
            repository.deleteReview(user, teacherId, review.id)
            TeacherDetailEvent.ReviewDeleted
        }
    }

    private fun writeReview(
        onRefused: (ReviewRefusal) -> Unit,
        write: suspend (userId: String) -> TeacherDetailEvent,
    ) {
        if (isWritingReview.value) return
        isWritingReview.value = true
        viewModelScope.launch {
            try {
                val user = userId.value ?: throw ReviewRefusedException(ReviewRefusal.SignInRequired)
                eventChannel.trySend(write(user))
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (refused: ReviewRefusedException) {
                onRefused(refused.refusal)
            } catch (error: Exception) {
                if (error.isShownAsRateLimitAlert) return@launch
                onRefused(
                    if (error is ApiException && error.isUnauthorized) {
                        ReviewRefusal.SignInRequired
                    } else {
                        ReviewRefusal.Unavailable
                    },
                )
            } finally {
                isWritingReview.value = false
            }
        }
    }

    private suspend fun refreshOwnReview(user: String, force: Boolean) {
        try {
            val section = repository.ownReview(teacherId)
            if (force || !section.isFresh(user)) section.refresh(user)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
        }
    }

    private fun load(trigger: LoadTrigger) {
        loader.load(trigger, hasContent = details.value != null) {
            repository.details(teacherId).refresh(repository.sharedKey)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun photos(): Flow<List<RoomPhoto>?> = openLesson
        .map { it?.photoRoom().orEmpty() }
        .distinctUntilChanged()
        .flatMapLatest { room ->
            if (room.isEmpty()) flowOf(null) else roomPhotos.photosSection(room).observe()
        }

    private fun roomState(): Flow<RoomState> = combine(photos(), localRoom) { photos, local ->
        RoomState(
            photos = photos,
            isUploading = local.isUploading,
            submitted = local.submitted,
            isOnTheMap = local.mapPlaceId != null,
        )
    }

    private fun TeacherLesson.photoRoom(): String? =
        if (hasSplitRooms) null else formatRooms(rooms).takeIf { it.isNotEmpty() }

    private fun loadLessons(force: Boolean = false) {
        if (!force && lessonsCheck?.isActive == true) return
        lessonsCheckFoundNothing.value = false
        lessonsCheck = viewModelScope.launch {
            try {
                val section = repository.lessons(teacherId)
                val cached = section.peek(repository.sharedKey)
                if (force || cached == null || !section.isFresh(repository.sharedKey)) {
                    section.refresh(repository.sharedKey)
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                lessonsCheckFoundNothing.value = true
            }
        }
    }

    private data class LocalRoom(
        val isUploading: Boolean = false,
        val submitted: Boolean = false,
        val mapPlaceId: String? = null,
    )

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val FORBIDDEN = 403
    }
}
