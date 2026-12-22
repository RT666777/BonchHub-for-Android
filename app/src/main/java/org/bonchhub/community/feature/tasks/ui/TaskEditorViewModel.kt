package org.bonchhub.community.feature.tasks.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.groupboard.data.GroupAttachmentFiles
import org.bonchhub.community.feature.groupboard.data.GroupBoardRepository
import org.bonchhub.community.feature.groupboard.data.GroupPostDraft
import org.bonchhub.community.feature.groupboard.domain.GroupOverview
import org.bonchhub.community.feature.groupboard.domain.GroupPost
import org.bonchhub.community.feature.groupboard.domain.GroupPostKind
import org.bonchhub.community.feature.groupboard.ui.GroupAttachmentUploads
import org.bonchhub.community.feature.groupboard.ui.UploadItem
import org.bonchhub.community.feature.groupboard.ui.attempt
import org.bonchhub.community.feature.groupboard.ui.failureText
import org.bonchhub.community.feature.schedule.domain.ScheduleRepository
import org.bonchhub.community.feature.tasks.data.TaskLessonCatalog
import org.bonchhub.community.feature.tasks.data.TasksRepository
import org.bonchhub.community.feature.tasks.domain.TaskDue
import org.bonchhub.community.feature.tasks.domain.TaskItem
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import org.bonchhub.community.feature.tasks.domain.TaskReminder
import org.bonchhub.community.feature.tasks.domain.quickTaskLessons
import org.bonchhub.community.feature.tasks.domain.taskLessonLink
import org.bonchhub.community.navigation.TaskEditorDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject

enum class DueKind { NONE, LESSON, DATE }

enum class ReminderChoice { NONE, HOUR_BEFORE, MORNING, EVENING_BEFORE, CUSTOM }

@Immutable
data class TaskDraft(
    val title: String = "",
    val notes: String = "",
    val dueKind: DueKind = DueKind.NONE,
    val lesson: TaskLessonLink? = null,
    val date: LocalDate,
    val hasTime: Boolean = false,
    val time: LocalTime = DefaultDueTime,
    val reminder: ReminderChoice = ReminderChoice.NONE,
    val customReminder: LocalDateTime,
    val isCompleted: Boolean = false,
    val carryOver: Boolean = false,
) {
    val resolvedCarryOver: Boolean get() = carryOver && due is TaskDue.OnLesson

    val due: TaskDue
        get() = when (dueKind) {
            DueKind.NONE -> TaskDue.None
            DueKind.LESSON -> lesson?.let(TaskDue::OnLesson) ?: TaskDue.None
            DueKind.DATE -> if (hasTime) {
                TaskDue.Moment(date.atTime(time).atZone(UniversityZone).toInstant())
            } else {
                TaskDue.Day(date)
            }
        }

    val reminderChoices: List<ReminderChoice>
        get() = buildList {
            add(ReminderChoice.NONE)
            val due = due
            if (due != TaskDue.None && !due.isAllDay) add(ReminderChoice.HOUR_BEFORE)
            if (due != TaskDue.None) {
                add(ReminderChoice.MORNING)
                add(ReminderChoice.EVENING_BEFORE)
            }
            add(ReminderChoice.CUSTOM)
        }

    val taskReminder: TaskReminder
        get() = when (reminder.takeIf { it in reminderChoices } ?: ReminderChoice.NONE) {
            ReminderChoice.NONE -> TaskReminder.None
            ReminderChoice.HOUR_BEFORE -> TaskReminder.HourBefore
            ReminderChoice.MORNING -> TaskReminder.Morning
            ReminderChoice.EVENING_BEFORE -> TaskReminder.EveningBefore
            ReminderChoice.CUSTOM -> TaskReminder.At(customReminder.atZone(UniversityZone).toInstant())
        }

    val trimmedTitle: String get() = title.trim()
}

@Immutable
data class TaskEditorUiState(
    val isCreating: Boolean,
    val isReady: Boolean = false,
    val isMissing: Boolean = false,
    val draft: TaskDraft,
    val original: TaskItem? = null,
    val upcoming: List<TaskLessonLink> = emptyList(),
    val hasGroup: Boolean = true,
    val now: Instant,
    val groupOverview: GroupOverview? = null,
    val sharesWithGroup: Boolean = false,
    val groupSubgroup: Int = 0,
    val groupUploads: List<UploadItem> = emptyList(),
    val existingHomework: List<GroupPost> = emptyList(),
    val isPublishing: Boolean = false,
) {
    val canSave: Boolean
        get() = draft.trimmedTitle.isNotEmpty() && !isMissing && !isPublishing &&
            !(publishesToGroup && groupUploads.any(UploadItem::isUploading))

    val isGroupStaff: Boolean get() = groupOverview?.isStaff == true

    val canShareWithGroup: Boolean
        get() {
            val groupId = groupOverview?.group?.id ?: return false
            return draft.dueKind == DueKind.LESSON && draft.lesson?.groupId == groupId
        }

    val publishesToGroup: Boolean get() = isCreating && sharesWithGroup && canShareWithGroup

    val canOfferToGroup: Boolean
        get() = !isCreating && original != null && !original.isShared && original.lesson?.let { lesson ->
            groupOverview?.group?.id == lesson.groupId
        } == true

    val suggestions: List<TaskLessonLink> get() = quickTaskLessons(upcoming)

    val hasChanges: Boolean
        get() {
            val original = original ?: return draft.trimmedTitle.isNotEmpty()
            return original.title != draft.trimmedTitle ||
                (original.notes ?: "") != draft.notes.trim() ||
                original.due != draft.due ||
                original.reminder != draft.taskReminder ||
                original.isCompleted != draft.isCompleted ||
                original.carryOver != draft.resolvedCarryOver
        }

    val reminderIsPast: Boolean
        get() = draft.taskReminder.fireAt(draft.due)?.let { it <= now } == true && !draft.isCompleted
}

@HiltViewModel
class TaskEditorViewModel @Inject constructor(
    private val repository: TasksRepository,
    private val schedule: ScheduleRepository,
    private val lessons: TaskLessonCatalog,
    private val groupBoard: GroupBoardRepository,
    attachmentFiles: GroupAttachmentFiles,
    private val clock: AppClock,
    @param:ApplicationScope private val appScope: CoroutineScope,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val groupClientId: String = savedStateHandle.get<String>(KEY_GROUP_CLIENT_ID)
        ?: java.util.UUID.randomUUID().toString().also { savedStateHandle[KEY_GROUP_CLIENT_ID] = it }

    val groupUploads = GroupAttachmentUploads(groupBoard, attachmentFiles, viewModelScope)

    private val events = Channel<TaskEditorEvent>(Channel.BUFFERED)
    val eventFlow: Flow<TaskEditorEvent> = events.receiveAsFlow()

    private val route = savedStateHandle.toRoute<TaskEditorDestination>()

    private val state = MutableStateFlow(
        TaskEditorUiState(
            isCreating = route.reference.isEmpty(),
            draft = TaskDraft(
                date = clock.today().plusDays(1),
                customReminder = defaultCustomReminder(),
            ),
            now = clock.instant(),
        ),
    )

    val uiState: StateFlow<TaskEditorUiState> = combine(
        state,
        lessons.observeUpcoming(),
        lessons.group,
        groupBoard.observe(),
        groupUploads.items,
    ) { current, upcoming, group, board, uploads ->
        current.copy(
            upcoming = upcoming,
            hasGroup = group != null,
            now = clock.instant(),
            groupOverview = board.overview?.takeIf { it.group != null },
            groupUploads = uploads,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), state.value)

    init {
        viewModelScope.launch { seed() }
    }

    private suspend fun seed() {
        if (route.reference.isNotEmpty()) {
            val task = repository.find(route.reference)
            if (task == null) {
                state.update { it.copy(isReady = true, isMissing = true) }
                return
            }
            state.update { it.copy(isReady = true, original = task, draft = draftOf(task, it.draft)) }
            return
        }
        val link = route.lessonId.takeIf(String::isNotEmpty)?.let { id ->
            val lesson = schedule.observeLesson(id).firstOrNull()
            val group = lessons.group.first()
            if (lesson != null && group != null) taskLessonLink(lesson, group) else null
        }
        state.update { current ->
            current.copy(
                isReady = true,
                draft = if (link != null) current.draft.copy(dueKind = DueKind.LESSON, lesson = link) else current.draft,
            )
        }
    }

    private fun draftOf(task: TaskItem, blank: TaskDraft): TaskDraft {
        var draft = blank.copy(
            title = task.title,
            notes = task.notes.orEmpty(),
            isCompleted = task.isCompleted,
            carryOver = task.carryOver,
        )
        draft = when (val due = task.due) {
            TaskDue.None -> draft.copy(dueKind = DueKind.NONE)
            is TaskDue.Day -> draft.copy(dueKind = DueKind.DATE, date = due.date, hasTime = false)
            is TaskDue.Moment -> {
                val local = due.at.atZone(UniversityZone).toLocalDateTime()
                draft.copy(dueKind = DueKind.DATE, date = local.toLocalDate(), hasTime = true, time = local.toLocalTime())
            }
            is TaskDue.OnLesson -> draft.copy(dueKind = DueKind.LESSON, lesson = due.link)
        }
        return when (val reminder = task.reminder) {
            TaskReminder.None -> draft.copy(reminder = ReminderChoice.NONE)
            TaskReminder.HourBefore -> draft.copy(reminder = ReminderChoice.HOUR_BEFORE)
            TaskReminder.Morning -> draft.copy(reminder = ReminderChoice.MORNING)
            TaskReminder.EveningBefore -> draft.copy(reminder = ReminderChoice.EVENING_BEFORE)
            is TaskReminder.At -> draft.copy(
                reminder = ReminderChoice.CUSTOM,
                customReminder = reminder.at.atZone(UniversityZone).toLocalDateTime(),
            )
        }
    }

    private fun edit(change: (TaskDraft) -> TaskDraft) = state.update { it.copy(draft = change(it.draft)) }

    fun onTitle(value: String) = edit { it.copy(title = value) }
    fun onNotes(value: String) = edit { it.copy(notes = value) }

    fun onDueKind(kind: DueKind) = edit { draft ->
        draft.copy(dueKind = kind)
    }

    fun onLesson(link: TaskLessonLink) {
        edit { it.copy(dueKind = DueKind.LESSON, lesson = link) }
        state.update { it.copy(existingHomework = emptyList()) }
        loadExistingHomework()
    }

    fun onSharesWithGroup(shares: Boolean) {
        state.update { it.copy(sharesWithGroup = shares) }
        loadExistingHomework()
    }

    fun onGroupSubgroup(value: Int) = state.update { it.copy(groupSubgroup = value.coerceIn(0, 4)) }

    private fun loadExistingHomework() {
        val current = uiState.value
        val lesson = current.draft.lesson ?: return
        if (!current.sharesWithGroup || current.isGroupStaff) return
        viewModelScope.launch {
            val existing = runCatching { groupBoard.lessonHomework(lesson) }.getOrDefault(emptyList())
            state.update { if (it.draft.lesson?.key == lesson.key) it.copy(existingHomework = existing) else it }
        }
    }

    private fun publishToGroup(current: TaskEditorUiState) {
        val draft = current.draft
        val lesson = draft.lesson ?: return
        val reminder = draft.taskReminder
        state.update { it.copy(isPublishing = true) }
        viewModelScope.launch {
            val failure = attempt {
                val post = groupBoard.create(
                    GroupPostDraft(
                        kind = GroupPostKind.HOMEWORK,
                        title = draft.trimmedTitle,
                        body = draft.notes.trim().ifEmpty { null },
                        subgroup = current.groupSubgroup,
                        lesson = lesson,
                        isImportant = false,
                        expiresAt = null,
                        attachmentIds = groupUploads.attachmentIds,
                    ),
                    clientId = groupClientId,
                )
                if (post.isPublished && reminder != TaskReminder.None) {
                    appScope.launch {
                        repository.refresh()
                        repository.findByPost(post.id)?.let { copy -> repository.update(copy.clientId) { it.copy(reminder = reminder) } }
                    }
                }
            }
            state.update { it.copy(isPublishing = false) }
            events.trySend(if (failure == null) TaskEditorEvent.Closed else TaskEditorEvent.PublishFailed(failureText(failure, "")))
        }
    }
    fun onDate(date: LocalDate) = edit { it.copy(date = date) }
    fun onHasTime(hasTime: Boolean) = edit { it.copy(hasTime = hasTime) }
    fun onTime(time: LocalTime) = edit { it.copy(time = time) }
    fun onReminder(choice: ReminderChoice) = edit { it.copy(reminder = choice) }
    fun onCustomReminder(moment: LocalDateTime) = edit { it.copy(customReminder = moment) }
    fun onCompleted(completed: Boolean) = edit { it.copy(isCompleted = completed) }
    fun onCarryOver(carryOver: Boolean) = edit { it.copy(carryOver = carryOver) }

    fun onSave(): Boolean {
        val current = uiState.value
        if (!current.canSave) return false
        if (current.publishesToGroup) {
            publishToGroup(current)
            return current.draft.taskReminder != TaskReminder.None
        }
        val draft = current.draft
        val title = draft.trimmedTitle
        val notes = draft.notes.trim().ifEmpty { null }
        val due = draft.due
        val reminder = draft.taskReminder
        val carryOver = draft.resolvedCarryOver
        val original = current.original
        appScope.launch {
            if (original == null) {
                repository.create(title = title, notes = notes, due = due, reminder = reminder, carryOver = carryOver)
            } else {
                repository.update(original.clientId) { task ->
                    task.copy(
                        title = title,
                        notes = notes,
                        due = due,
                        reminder = reminder,
                        carryOver = carryOver,
                        completedAt = when {
                            task.isCompleted == draft.isCompleted -> task.completedAt
                            draft.isCompleted -> clock.instant()
                            else -> null
                        },
                    )
                }
            }
        }
        return reminder != TaskReminder.None && !draft.isCompleted
    }

    fun onDelete() {
        val original = state.value.original ?: return
        appScope.launch { repository.delete(original.clientId) }
    }

    private fun defaultCustomReminder(): LocalDateTime =
        clock.now().plusHours(1).truncatedTo(ChronoUnit.MINUTES)

}

sealed interface TaskEditorEvent {
    data object Closed : TaskEditorEvent

    data class PublishFailed(val text: String?) : TaskEditorEvent
}

private const val KEY_GROUP_CLIENT_ID = "group_client_id"

private val DefaultDueTime: LocalTime = LocalTime.of(18, 0)
