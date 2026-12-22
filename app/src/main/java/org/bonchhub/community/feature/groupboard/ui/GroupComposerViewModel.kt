package org.bonchhub.community.feature.groupboard.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import org.bonchhub.community.R
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.groupboard.data.GroupAttachmentFiles
import org.bonchhub.community.feature.groupboard.data.GroupBoardRepository
import org.bonchhub.community.feature.groupboard.data.GroupPostDraft
import org.bonchhub.community.feature.groupboard.domain.GroupBoardLimits
import org.bonchhub.community.feature.groupboard.domain.GroupBoardRules
import org.bonchhub.community.feature.groupboard.domain.GroupOverview
import org.bonchhub.community.feature.groupboard.domain.GroupPerson
import org.bonchhub.community.feature.groupboard.domain.GroupPost
import org.bonchhub.community.feature.groupboard.domain.GroupPostKind
import org.bonchhub.community.feature.schedule.domain.ScheduleRepository
import org.bonchhub.community.feature.tasks.data.TaskLessonCatalog
import org.bonchhub.community.feature.tasks.data.TasksRepository
import org.bonchhub.community.feature.tasks.domain.TaskLessonKey
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import org.bonchhub.community.feature.tasks.domain.taskLessonLink
import org.bonchhub.community.navigation.GroupComposerDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.inject.Inject

enum class ComposerMode { CREATE, EDIT, RESOLVE }

@Immutable
data class GroupComposerUiState(
    val mode: ComposerMode,
    val kind: GroupPostKind,
    val isReady: Boolean = false,
    val isMissing: Boolean = false,
    val title: String = "",
    val body: String = "",
    val subgroup: Int = 0,
    val lesson: TaskLessonLink? = null,
    val bindsLesson: Boolean = false,
    val isImportant: Boolean = false,
    val expiresAt: LocalDateTime = LocalDateTime.MIN,
    val expiryTouched: Boolean = false,
    val expiryRevives: Boolean = false,
    val baseline: ComposerBaseline = ComposerBaseline(),
    val proposer: GroupPerson? = null,
    val overview: GroupOverview? = null,
    val lessons: List<TaskLessonLink> = emptyList(),
    val existing: List<GroupPost> = emptyList(),
    val uploads: List<UploadItem> = emptyList(),
    val isSending: Boolean = false,
    val original: GroupPost? = null,
    val now: Instant = Instant.EPOCH,
) {
    val isStaff: Boolean get() = overview?.isStaff == true

    val isProposal: Boolean get() = mode == ComposerMode.CREATE && !isStaff

    val trimmedTitle: String get() = title.trim()

    val isUploading: Boolean get() = uploads.any(UploadItem::isUploading)

    val canSend: Boolean
        get() = trimmedTitle.isNotEmpty() && !isSending && !isUploading && !isMissing &&
            (kind == GroupPostKind.ANNOUNCEMENT || lesson != null) &&
            (mode != ComposerMode.EDIT || hasChanges)

    val hasChanges: Boolean
        get() {
            val original = original ?: return trimmedTitle != baseline.title.trim() ||
                body.trim() != baseline.body.trim() ||
                uploads.isNotEmpty() ||
                subgroup != 0 ||
                isImportant ||
                expiryTouched ||
                lesson?.key != baseline.lessonKey ||
                bindsLesson != (baseline.lessonKey != null)
            return original.title != trimmedTitle ||
                (original.body ?: "") != body.trim() ||
                (original.subgroup ?: 0) != subgroup ||
                original.lesson?.key != lesson?.key ||
                original.isImportant != isImportant ||
                expiryTouched ||
                original.attachments.map { it.id } != uploads.mapNotNull { it.attachment?.id }
        }

    val showsExisting: Boolean get() = kind == GroupPostKind.HOMEWORK && (isProposal || mode == ComposerMode.RESOLVE)
}

@Immutable
data class ComposerBaseline(val title: String = "", val body: String = "", val lessonKey: TaskLessonKey? = null)

sealed interface ComposerEvent {
    data class Done(@param:StringRes val notice: Int) : ComposerEvent
    data class Failed(val text: String?) : ComposerEvent
}

@HiltViewModel
class GroupComposerViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repository: GroupBoardRepository,
    private val tasks: TasksRepository,
    private val catalog: TaskLessonCatalog,
    private val schedule: ScheduleRepository,
    files: GroupAttachmentFiles,
    private val clock: AppClock,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<GroupComposerDestination>()

    private val clientId: String = savedStateHandle.get<String>(KEY_CLIENT_ID)
        ?: UUID.randomUUID().toString().also { savedStateHandle[KEY_CLIENT_ID] = it }

    private var sourceTaskId: Long? = null

    val uploads = GroupAttachmentUploads(repository, files, viewModelScope)

    private val state = MutableStateFlow(
        GroupComposerUiState(
            mode = when {
                route.postId > 0 && route.resolve -> ComposerMode.RESOLVE
                route.postId > 0 -> ComposerMode.EDIT
                else -> ComposerMode.CREATE
            },
            kind = GroupPostKind.of(route.kind) ?: GroupPostKind.HOMEWORK,
            expiresAt = defaultExpiry(null),
        ),
    )

    private val events = Channel<ComposerEvent>(Channel.BUFFERED)
    val eventFlow: Flow<ComposerEvent> = events.receiveAsFlow()

    val uiState: StateFlow<GroupComposerUiState> = combine(
        state,
        repository.observe(),
        catalog.observeUpcoming(),
        uploads.items,
    ) { current, board, upcoming, uploads ->
        val groupId = board.overview?.group?.id
        current.copy(
            overview = board.overview,
            lessons = upcoming.filter { it.groupId == groupId },
            uploads = uploads,
            now = clock.instant(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), state.value)

    init {
        viewModelScope.launch { seed() }
    }

    private suspend fun seed() {
        if (route.postId > 0) {
            val board = repository.observe().filter { it.isLoaded }.first()
            val post = board.posts[route.postId] ?: repository.post(route.postId)
            if (post == null) {
                state.update { it.copy(isReady = true, isMissing = true) }
                return
            }
            uploads.seed(post.attachments)
            val now = clock.instant()
            val expired = post.isAnnouncement && post.expiresAt != null && post.expiresAt <= now
            state.update {
                it.copy(
                    isReady = true,
                    kind = post.kind,
                    original = post,
                    title = post.title,
                    body = post.body.orEmpty(),
                    subgroup = post.subgroup ?: 0,
                    lesson = post.lesson,
                    bindsLesson = post.lesson != null,
                    isImportant = post.isImportant,
                    expiresAt = post.expiresAt?.takeUnless { expired }?.atZone(UniversityZone)?.toLocalDateTime()
                        ?: defaultExpiry(post.lesson),
                    expiryRevives = expired,
                    proposer = post.proposedBy,
                )
            }
            post.lesson?.let(::loadExisting)
            return
        }
        var lesson: TaskLessonLink? = route.lessonId.takeIf(String::isNotEmpty)?.let { id ->
            val found = schedule.observeLesson(id).firstOrNull()
            val group = catalog.group.first()
            if (found != null && group != null) taskLessonLink(found, group) else null
        }
        var title = ""
        var body = ""
        route.sourceTask.takeIf(String::isNotEmpty)?.let { reference ->
            tasks.find(reference)?.let { task ->
                title = task.title
                body = task.notes.orEmpty()
                lesson = lesson ?: task.lesson
                sourceTaskId = task.serverId
            }
        }
        state.update {
            it.copy(
                isReady = true,
                title = title,
                body = body,
                lesson = lesson,
                bindsLesson = lesson != null,
                expiresAt = defaultExpiry(lesson),
                baseline = ComposerBaseline(title, body, lesson?.key),
            )
        }
        lesson?.let(::loadExisting)
    }

    private fun defaultExpiry(lesson: TaskLessonLink?): LocalDateTime =
        GroupBoardRules.defaultExpiry(lesson, clock.instant()).atZone(UniversityZone).toLocalDateTime().truncatedTo(ChronoUnit.MINUTES)

    private fun loadExisting(lesson: TaskLessonLink) {
        if (state.value.kind != GroupPostKind.HOMEWORK || state.value.mode == ComposerMode.EDIT) return
        viewModelScope.launch {
            val existing = runCatching { repository.lessonHomework(lesson) }.getOrDefault(emptyList())
                .filterNot { it.id == route.postId }
            state.update { current -> if (current.lesson?.key == lesson.key) current.copy(existing = existing) else current }
        }
    }

    fun onTitle(value: String) = state.update { it.copy(title = value) }
    fun onBody(value: String) = state.update { it.copy(body = value) }
    fun onSubgroup(value: Int) = state.update { it.copy(subgroup = value.coerceIn(0, GroupBoardLimits.MAX_SUBGROUP)) }
    fun onImportant(value: Boolean) = state.update { it.copy(isImportant = value) }
    fun onBindsLesson(value: Boolean) = state.update { current ->
        val pair = current.lesson?.takeIf { value }
        current.copy(bindsLesson = value, expiresAt = if (current.expiryTouched) current.expiresAt else defaultExpiry(pair))
    }

    fun onExpiry(value: LocalDateTime) = state.update { it.copy(expiresAt = value, expiryTouched = true, expiryRevives = false) }

    fun onLesson(link: TaskLessonLink) {
        state.update { current ->
            current.copy(
                lesson = link,
                bindsLesson = true,
                existing = emptyList(),
                expiresAt = if (current.expiryTouched) current.expiresAt else defaultExpiry(link),
            )
        }
        if (state.value.showsExisting) loadExisting(link)
    }

    fun onSend() {
        val current = uiState.value
        if (!current.canSend) return
        state.update { it.copy(isSending = true) }
        val body = current.body.trim().ifEmpty { null }
        val draft = GroupPostDraft(
            kind = current.kind,
            title = current.trimmedTitle,
            body = body,
            subgroup = current.subgroup,
            lesson = if (current.kind == GroupPostKind.HOMEWORK || current.bindsLesson) current.lesson else null,
            isImportant = current.isImportant,
            expiresAt = current.expiresAt.atZone(UniversityZone).toInstant(),
            attachmentIds = uploads.attachmentIds,
        )
        viewModelScope.launch {
            val failure = attempt {
                when (current.mode) {
                    ComposerMode.CREATE -> repository.create(draft, clientId, sourceTaskId)
                    ComposerMode.EDIT -> repository.update(route.postId, draft)
                    ComposerMode.RESOLVE -> repository.resolve(route.postId, approve = true, draft = draft)
                }
            }
            state.update { it.copy(isSending = false) }
            val notice = when (current.mode) {
                ComposerMode.CREATE -> if (current.isProposal) R.string.group_board_proposed else R.string.group_board_published
                ComposerMode.EDIT -> R.string.group_board_saved
                ComposerMode.RESOLVE -> R.string.group_board_approved
            }
            events.trySend(if (failure == null) ComposerEvent.Done(notice) else ComposerEvent.Failed(failureText(failure, "")))
        }
    }

    fun onReject() {
        if (state.value.mode != ComposerMode.RESOLVE || state.value.isSending) return
        state.update { it.copy(isSending = true) }
        viewModelScope.launch {
            val failure = attempt { repository.resolve(route.postId, approve = false) }
            state.update { it.copy(isSending = false) }
            events.trySend(if (failure == null) ComposerEvent.Done(R.string.group_board_rejected) else ComposerEvent.Failed(failureText(failure, "")))
        }
    }

    private companion object {
        const val KEY_CLIENT_ID = "client_id"
    }
}
