package org.bonchhub.community.feature.tasks.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.groupboard.data.GroupBoardRepository
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.tasks.data.TaskLessonCatalog
import org.bonchhub.community.feature.tasks.data.TaskListPreferences
import org.bonchhub.community.feature.tasks.data.TasksException
import org.bonchhub.community.feature.tasks.data.TasksRepository
import org.bonchhub.community.feature.tasks.data.TasksSnapshot
import org.bonchhub.community.feature.tasks.domain.TaskBuckets
import org.bonchhub.community.feature.tasks.domain.TaskDue
import org.bonchhub.community.feature.tasks.domain.TaskDueLabel
import org.bonchhub.community.feature.tasks.domain.TaskHold
import org.bonchhub.community.feature.tasks.domain.TaskItem
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import org.bonchhub.community.feature.tasks.domain.TaskListOptions
import org.bonchhub.community.feature.tasks.domain.TaskListSection
import org.bonchhub.community.feature.tasks.domain.TaskReminder
import org.bonchhub.community.feature.tasks.domain.TaskSection
import org.bonchhub.community.feature.tasks.domain.TaskShared
import org.bonchhub.community.feature.tasks.domain.applyHolds
import org.bonchhub.community.feature.tasks.domain.lessonTypeOfWire
import org.bonchhub.community.feature.tasks.domain.nextOccurrence
import org.bonchhub.community.feature.tasks.domain.positionOf
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject

@Immutable
data class TaskRowModel(
    val clientId: String,
    val title: String,
    val notes: String?,
    val isCompleted: Boolean,
    val due: TaskDueLabel?,
    val lesson: TaskLessonLink?,
    val lessonType: LessonType?,
    val hasReminder: Boolean,
    val carriesOver: Boolean = false,
    val shared: TaskShared? = null,
    val isOwnPost: Boolean = false,
)

@Immutable
data class TasksUiState(
    val isSignedIn: Boolean? = null,
    val isLoaded: Boolean = false,
    val sections: List<TaskListSection> = emptyList(),
    val rows: Map<String, TaskRowModel> = emptyMap(),
    val completedCount: Int = 0,
    val isCompletedExpanded: Boolean = false,
    val options: TaskListOptions = TaskListOptions(),
    val query: String = "",
    val isRefreshing: Boolean = false,
    val sessionExpired: Boolean = false,
    val upcoming: List<TaskLessonLink> = emptyList(),
    val now: Instant = Instant.EPOCH,
) {
    val hasRows: Boolean get() = sections.any { it.taskIds.isNotEmpty() } || completedCount > 0
}

sealed interface TasksEvent {
    data class Deleted(val tasks: List<TaskItem>) : TasksEvent

    data class Completed(val clientId: String) : TasksEvent
    data object RefreshFailed : TasksEvent

    data class Message(val text: String) : TasksEvent
}

@HiltViewModel
class TasksViewModel @Inject constructor(
    private val repository: TasksRepository,
    groupBoard: GroupBoardRepository,
    private val preferences: TaskListPreferences,
    lessons: TaskLessonCatalog,
    private val clock: AppClock,
    @param:ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val holds = MutableStateFlow<Map<String, TaskHold>>(emptyMap())
    private val isRefreshing = MutableStateFlow(false)
    private var settleJob: Job? = null

    private var lastSections: List<TaskListSection> = emptyList()
    private var lastTasks: Map<String, TaskItem> = emptyMap()

    private val events = Channel<TasksEvent>(Channel.BUFFERED)
    val eventFlow: Flow<TasksEvent> = events.receiveAsFlow()

    fun showMessage(text: String) {
        events.trySend(TasksEvent.Message(text))
    }

    private val now: Flow<Instant> = flow {
        while (true) {
            val current = clock.instant()
            emit(current.truncatedTo(ChronoUnit.MINUTES))
            val next = current.truncatedTo(ChronoUnit.MINUTES).plus(Duration.ofMinutes(1))
            delay(Duration.between(current, next).toMillis().coerceAtLeast(1))
        }
    }

    private val settings = combine(preferences.options, preferences.completedExpanded, query, ::ListSettings)

    private val tasks = combine(repository.observe(), groupBoard.observeOwnPostIds(), ::OwnedSnapshot)

    val uiState: StateFlow<TasksUiState> = combine(
        tasks,
        settings,
        combine(holds, isRefreshing, repository.problem, ::Transient),
        lessons.observeUpcoming(),
        now,
    ) { owned, settings, transient, upcoming, now ->
        build(owned.snapshot, owned.ownPostIds, settings, transient, upcoming, now)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TasksUiState())

    private data class OwnedSnapshot(val snapshot: TasksSnapshot?, val ownPostIds: Set<Long>)
    private data class ListSettings(val options: TaskListOptions, val completedExpanded: Boolean, val query: String)
    private data class Transient(val holds: Map<String, TaskHold>, val refreshing: Boolean, val problem: TasksException?)

    private fun build(
        snapshot: TasksSnapshot?,
        ownPostIds: Set<Long>,
        settings: ListSettings,
        transient: Transient,
        upcoming: List<TaskLessonLink>,
        now: Instant,
    ): TasksUiState {
        if (snapshot == null) return TasksUiState(isSignedIn = false, now = now)
        val byId = snapshot.tasks.associateBy(TaskItem::clientId)
        lastTasks = byId
        val laidOut = TaskBuckets.sections(snapshot.tasks, settings.options, now, settings.query)
        var sections = applyHolds(laidOut, transient.holds, byId.keys)
        lastSections = sections
        val completedCount = sections.firstOrNull { it.section == TaskSection.Completed }?.taskIds?.size ?: 0
        if (!settings.completedExpanded && settings.query.isBlank()) {
            sections = sections.map { if (it.section == TaskSection.Completed) it.copy(taskIds = emptyList()) else it }
        }
        val rows = HashMap<String, TaskRowModel>()
        sections.forEach { section ->
            section.taskIds.forEach { id -> byId[id]?.let { rows[id] = rowModel(it, section.section, now, ownPostIds) } }
        }
        return TasksUiState(
            isSignedIn = true,
            isLoaded = snapshot.isLoaded,
            sections = sections,
            rows = rows,
            completedCount = completedCount,
            isCompletedExpanded = settings.completedExpanded || settings.query.isNotBlank(),
            options = settings.options,
            query = settings.query,
            isRefreshing = transient.refreshing,
            sessionExpired = transient.problem is TasksException.SignInRequired,
            upcoming = upcoming,
            now = now,
        )
    }

    private fun rowModel(task: TaskItem, section: TaskSection, now: Instant, ownPostIds: Set<Long>) = TaskRowModel(
        clientId = task.clientId,
        title = task.title,
        notes = task.notes?.takeIf(String::isNotBlank),
        isCompleted = task.isCompleted,
        due = TaskDueLabel.of(task, section, now),
        lesson = task.lesson,
        lessonType = task.lesson?.let { lessonTypeOfWire(it.type) },
        hasReminder = task.reminder != TaskReminder.None,
        carriesOver = task.carriesOver,
        shared = task.shared,
        isOwnPost = task.shared?.postId in ownPostIds,
    )

    fun onQueryChanged(value: String) {
        query.value = value.trim()
    }

    fun onToggle(clientId: String, fromSwipe: Boolean = false) {
        val task = lastTasks[clientId] ?: return
        if (clientId !in holds.value) {
            positionOf(lastSections, clientId)?.let { hold -> holds.value = holds.value + (clientId to hold) }
        }
        val completing = !task.isCompleted
        appScope.launch { repository.setCompleted(clientId, completing) }
        if (fromSwipe && completing) events.trySend(TasksEvent.Completed(clientId))
        scheduleSettle()
    }

    fun onUndoComplete(clientId: String) {
        holds.value = holds.value - clientId
        appScope.launch { repository.setCompleted(clientId, false) }
    }

    private fun scheduleSettle() {
        settleJob?.cancel()
        settleJob = viewModelScope.launch {
            delay(SettleDelay.toMillis())
            holds.value = emptyMap()
        }
    }

    fun onDelete(clientId: String) {
        holds.value = holds.value - clientId
        appScope.launch {
            repository.delete(clientId)?.let { events.trySend(TasksEvent.Deleted(listOf(it))) }
        }
    }

    fun onDeleteCompleted() {
        holds.value = emptyMap()
        appScope.launch {
            val removed = repository.deleteCompleted()
            if (removed.isNotEmpty()) events.trySend(TasksEvent.Deleted(removed))
        }
    }

    fun onUndoDelete(tasks: List<TaskItem>) {
        appScope.launch { repository.restore(tasks) }
    }

    fun onSetDue(clientId: String, due: TaskDue) {
        appScope.launch {
            repository.update(clientId) { task ->
                val reminder = if (task.reminder == TaskReminder.HourBefore && (due.isAllDay || due == TaskDue.None)) {
                    TaskReminder.None
                } else {
                    task.reminder
                }
                task.copy(due = due, reminder = reminder)
            }
        }
    }

    fun tonight(): Instant? {
        val now = clock.instant()
        val evening = now.atZone(UniversityZone).toLocalDate().atTime(TaskReminder.EVENING_HOUR, 0)
            .atZone(UniversityZone).toInstant()
        return evening.takeIf { it > now }
    }

    fun tomorrow() = clock.today().plusDays(1)

    fun nextLessonFor(clientId: String): TaskLessonLink? {
        val lesson = lastTasks[clientId]?.lesson ?: return null
        return nextOccurrence(lesson, uiState.value.upcoming, clock.instant())
    }

    fun task(clientId: String): TaskItem? = lastTasks[clientId]

    fun onGrouping(grouping: TaskListOptions.Grouping) {
        holds.value = emptyMap()
        viewModelScope.launch {
            val options = preferences.options.first()
            if (options.grouping != grouping) preferences.setOptions(options.copy(grouping = grouping))
        }
    }

    fun onShowsCompleted(shows: Boolean) = viewModelScope.launch {
        preferences.setOptions(preferences.options.first().copy(showsCompleted = shows))
    }

    fun onOnlyLessons(only: Boolean) = viewModelScope.launch {
        preferences.setOptions(preferences.options.first().copy(onlyLessonTasks = only))
    }

    fun onCompletedExpanded(expanded: Boolean) = viewModelScope.launch {
        preferences.setCompletedExpanded(expanded)
    }

    fun onRefresh() {
        if (isRefreshing.value) return
        isRefreshing.value = true
        viewModelScope.launch {
            val failure = repository.refresh()
            isRefreshing.value = false
            if (failure != null) events.trySend(TasksEvent.RefreshFailed)
        }
    }

    fun onShown() = repository.sync()

    private companion object {
        val SettleDelay: Duration = Duration.ofMillis(1400)
    }
}
