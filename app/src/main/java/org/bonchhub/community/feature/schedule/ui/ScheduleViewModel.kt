package org.bonchhub.community.feature.schedule.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.datastore.ScheduleLayout
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.STUDY_DAYS_PER_WEEK
import org.bonchhub.community.core.time.normalizeToStudyDay
import org.bonchhub.community.core.time.startOfStudyWeek
import org.bonchhub.community.core.time.studyWeekDates
import org.bonchhub.community.feature.lesson.domain.AttendanceRegister
import org.bonchhub.community.feature.lesson.domain.AttendanceRegistry
import org.bonchhub.community.feature.schedule.domain.ObserveStudyWeekUseCase
import org.bonchhub.community.feature.schedule.domain.ScheduleRepository
import org.bonchhub.community.feature.schedule.domain.SelectGroupUseCase
import org.bonchhub.community.feature.schedule.domain.findNextLessonId
import org.bonchhub.community.feature.schedule.domain.lessonPhases
import org.bonchhub.community.feature.schedule.domain.model.ScheduleDay
import org.bonchhub.community.feature.schedule.domain.model.StudyGroup
import org.bonchhub.community.feature.semester.data.SemesterProgressRepository
import org.bonchhub.community.feature.semester.domain.SemesterProgress
import org.bonchhub.community.feature.tasks.domain.LessonTaskBadge
import org.bonchhub.community.feature.tasks.domain.TaskBadgeSet
import org.bonchhub.community.feature.tasks.domain.TaskBadgeSource
import org.bonchhub.community.feature.tasks.domain.TaskLessonKey
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.time.Duration.Companion.minutes

private val WEEK_FRESHNESS = 15.minutes

@HiltViewModel
class ScheduleViewModel @Inject constructor(
    private val repository: ScheduleRepository,
    private val observeStudyWeek: ObserveStudyWeekUseCase,
    private val userPreferences: UserPreferencesRepository,
    private val selectGroup: SelectGroupUseCase,
    private val attendance: AttendanceRegistry,
    private val semesterProgress: SemesterProgressRepository,
    private val taskBadges: TaskBadgeSource,
    private val clock: AppClock,
) : ViewModel() {
    private val selectedDate = MutableStateFlow(clock.today().normalizeToStudyDay())
    private val searchQuery = MutableStateFlow("")

    private val inFlightWeeks = MutableStateFlow(emptySet<LocalDate>())

    private val userRefreshingWeeks = MutableStateFlow(emptySet<LocalDate>())
    private val failedWeeks = MutableStateFlow(emptySet<LocalDate>())

    private var attendanceJob: Job? = null

    private val eventChannel = Channel<ScheduleEvent>(1, BufferOverflow.DROP_OLDEST)
    val events: Flow<ScheduleEvent> = eventChannel.receiveAsFlow()

    private val weekStart: Flow<LocalDate> =
        selectedDate.map { it.startOfStudyWeek() }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val weekFreshness: StateFlow<WeekFreshness> = userPreferences.selectedGroup
        .distinctUntilChanged()
        .flatMapLatest { group ->
            if (group == null) {
                flowOf(WeekFreshness.Unknown)
            } else {
                repository.observeWeekFreshness(group.id)
                    .map { WeekFreshness(group.id, it) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, WeekFreshness.Unknown)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val windowDays: Flow<List<ScheduleDay>> =
        combine(userPreferences.selectedGroup, weekStart, ::Pair)
            .distinctUntilChanged()
            .flatMapLatest { (group, week) ->
                if (group == null) {
                    flowOf(emptyList())
                } else {
                    combine(
                        observeStudyWeek(group.id, week.minusWeeks(1)),
                        observeStudyWeek(group.id, week),
                        observeStudyWeek(group.id, week.plusWeeks(1)),
                    ) { previous, current, next -> previous + current + next }
                }
            }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val notedLessons: Flow<Set<String>> =
        combine(userPreferences.selectedGroup, weekStart, ::Pair)
            .distinctUntilChanged()
            .flatMapLatest { (group, week) ->
                if (group == null) {
                    flowOf(emptySet())
                } else {
                    repository.observeNotedLessons(
                        groupId = group.id,
                        from = week.minusWeeks(1),
                        to = week.plusWeeks(1).plusDays((STUDY_DAYS_PER_WEEK - 1).toLong()),
                    )
                }
            }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val attendanceRegister: Flow<AttendanceRegister> = weekStart
        .flatMapLatest { week ->
            attendance.observe(listOf(week.minusWeeks(1), week, week.plusWeeks(1)))
        }

    private val now: Flow<LocalDateTime> = flow {
        while (true) {
            val current = clock.now()
            emit(current)
            val nextMinute = current.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1)
            delay(Duration.between(current, nextMinute).toMillis().coerceAtLeast(1))
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val termProgress: Flow<SemesterProgress?> = userPreferences.selectedGroup
        .map { it?.id }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(null) else semesterProgress.observe(id) }

    private val weekStatuses: Flow<WeekStatuses> =
        combine(weekFreshness, userRefreshingWeeks, failedWeeks) { freshness, refreshing, failed ->
            WeekStatuses(freshness.fetchedAt.keys, refreshing, failed)
        }

    val uiState: StateFlow<ScheduleUiState> = combine(
        combine(userPreferences.selectedGroup, userPreferences.scheduleLayout, ::ScheduleSettings),
        selectedDate,
        combine(windowDays, notedLessons, attendanceRegister, termProgress, taskBadges.observe(), ::WindowContent),
        weekStatuses,
        now,
    ) { settings, date, window, statuses, currentTime ->
        buildUiState(settings, date, window, statuses, currentTime)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = initialState(),
    )

    val groupPickerState: StateFlow<GroupPickerUiState> = combine(
        repository.observeFaculties(),
        userPreferences.favoriteGroups,
        userPreferences.recentGroups,
        userPreferences.selectedGroup,
        searchQuery,
    ) { faculties, favorites, recents, selected, query ->
        groupPickerState(
            faculties = faculties,
            favoriteGroups = favorites,
            recentGroups = recents,
            selectedGroupId = selected?.id,
            query = query,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GroupPickerUiState(),
    )

    init {
        viewModelScope.launch {
            combine(userPreferences.selectedGroup, weekStart, ::Pair)
                .distinctUntilChanged()
                .collect { (group, week) ->
                    if (group != null) prefetchAround(group.id, week)
                }
        }
        viewModelScope.launch { refreshFaculties() }
        viewModelScope.launch {
            userPreferences.selectedGroup
                .map { it?.id }
                .distinctUntilChanged()
                .collect { id -> if (id != null) refreshSemesterProgress(id) }
        }
        viewModelScope.launch { weekStart.collect { refreshAttendance() } }
    }

    fun onDateSelected(date: LocalDate) {
        selectedDate.value = date.normalizeToStudyDay()
    }

    fun onGroupSelected(group: StudyGroup) {
        viewModelScope.launch { selectGroup(group) }
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun onFavoriteToggled(group: StudyGroup) {
        viewModelScope.launch { userPreferences.toggleFavorite(group) }
    }

    fun onLayoutSelected(layout: ScheduleLayout) {
        viewModelScope.launch { userPreferences.setScheduleLayout(layout) }
    }

    fun onRefresh() {
        refreshAttendance(force = true)
        val state = uiState.value
        val group = state.selectedGroup ?: return
        refreshWeek(group.id, state.weekStart, Trigger.USER)
        viewModelScope.launch { refreshSemesterProgress(group.id, force = true) }
    }

    fun onAttendanceTick() {
        refreshAttendance()
    }

    fun onRetryWeek(weekStart: LocalDate) {
        val group = uiState.value.selectedGroup ?: return
        failedWeeks.update { it - weekStart }
        refreshWeek(group.id, weekStart, Trigger.RETRY)
    }

    fun onScreenResumed() {
        val state = uiState.value
        val group = state.selectedGroup ?: return
        prefetchAround(group.id, state.weekStart)
        viewModelScope.launch { refreshSemesterProgress(group.id) }
    }

    private suspend fun refreshSemesterProgress(groupId: String, force: Boolean = false) {
        try {
            semesterProgress.refresh(groupId, force)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
        }
    }

    private fun prefetchAround(groupId: String, weekStart: LocalDate) {
        viewModelScope.launch {
            weekFreshness.first { it.groupId == groupId }
            listOf(weekStart, weekStart.minusWeeks(1), weekStart.plusWeeks(1))
                .forEach { refreshWeek(groupId, it, Trigger.BACKGROUND) }
        }
    }

    private fun refreshWeek(groupId: String, weekStart: LocalDate, trigger: Trigger) {
        if (trigger == Trigger.BACKGROUND && isFresh(groupId, weekStart)) return
        if (weekStart in inFlightWeeks.value) {
            if (trigger == Trigger.USER) userRefreshingWeeks.update { it + weekStart }
            return
        }

        viewModelScope.launch {
            inFlightWeeks.update { it + weekStart }
            if (trigger == Trigger.USER) userRefreshingWeeks.update { it + weekStart }
            try {
                repository.refreshWeek(groupId, weekStart)
                failedWeeks.update { it - weekStart }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                failedWeeks.update { it + weekStart }
                if (trigger == Trigger.USER && hasCachedData(weekStart)) {
                    eventChannel.trySend(ScheduleEvent.RefreshFailed(error.toScheduleError()))
                }
            } finally {
                inFlightWeeks.update { it - weekStart }
                userRefreshingWeeks.update { it - weekStart }
            }
        }
    }

    private fun refreshAttendance(force: Boolean = false) {
        if (force) attendanceJob?.cancel() else if (attendanceJob?.isActive == true) return

        val date = selectedDate.value
        attendanceJob = viewModelScope.launch {
            try {
                attendance.refresh(
                    weekStart = date.startOfStudyWeek(),
                    includeOpenButton = date == clock.today(),
                    force = force,
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
            }
        }
    }

    private fun isFresh(groupId: String, weekStart: LocalDate): Boolean {
        val freshness = weekFreshness.value
        if (freshness.groupId != groupId) return false
        val fetchedAt = freshness.fetchedAt[weekStart] ?: return false
        return fetchedAt.isAfter(clock.instant().minusSeconds(WEEK_FRESHNESS.inWholeSeconds))
    }

    private fun hasCachedData(weekStart: LocalDate): Boolean =
        weekStart.studyWeekDates().any { uiState.value.window[it]?.lessons?.isNotEmpty() == true }

    private enum class Trigger { USER, RETRY, BACKGROUND }

    private suspend fun refreshFaculties() {
        try {
            repository.refreshFaculties()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            eventChannel.trySend(ScheduleEvent.RefreshFailed(error.toScheduleError()))
        }
    }

    private fun buildUiState(
        settings: ScheduleSettings,
        date: LocalDate,
        content: WindowContent,
        statuses: WeekStatuses,
        currentTime: LocalDateTime,
    ): ScheduleUiState {
        val group = settings.group
        val days = content.days
        val weekStart = date.startOfStudyWeek()
        val today = currentTime.toLocalDate()
        val byDate = days.associateBy { it.date }

        val window = days.associate { day ->
            day.date to DayContent(
                date = day.date,
                lessons = day.lessons,
                status = statuses.statusFor(day.date.startOfStudyWeek()),
            )
        }

        val currentWeek = weekStart.studyWeekDates()
            .map { byDate[it] ?: ScheduleDay(it, emptyList()) }

        return ScheduleUiState(
            selectedGroup = group,
            selectedDate = date,
            weekStart = weekStart,
            today = today,
            weekChips = currentWeek.map { day ->
                DayChip(
                    date = day.date,
                    hasLessons = day.lessons.isNotEmpty(),
                    hasExams = day.lessons.any { it.type.isAssessment },
                    isToday = day.date == today,
                    isSelected = day.date == date,
                )
            },
            window = window,
            nextLessonId = currentWeek.findNextLessonId(currentTime),
            lessonPhases = lessonPhases(byDate[today]?.lessons.orEmpty(), currentTime),
            notedLessonIds = content.notedLessonIds,
            attendanceBadges = lessonAttendanceBadges(
                lessons = days.flatMap { it.lessons },
                available = content.attendance.available,
                marks = content.attendance.marks,
                today = today,
            ),
            courseStandings = content.progress
                ?.takeIf { it.groupId == group?.id }
                ?.let { progress ->
                    days.asSequence()
                        .flatMap { it.lessons }
                        .mapNotNull { lesson -> progress.standing(lesson)?.let { lesson.id to it } }
                        .toMap()
                }
                .orEmpty(),
            taskBadges = lessonTaskBadges(days, group, content.tasks),
            now = currentTime,
            layout = settings.layout,
            isRefreshing = weekStart in statuses.refreshing,
            isInitialised = true,
        )
    }

    private fun lessonTaskBadges(days: List<ScheduleDay>, group: StudyGroup?, tasks: TaskBadgeSet?): Map<String, LessonTaskBadge> {
        if (group == null || tasks == null || tasks.lessons.isEmpty()) return emptyMap()
        return days.asSequence()
            .flatMap { it.lessons }
            .mapNotNull { lesson ->
                TaskLessonKey.of(lesson, group.id)
                    ?.let(tasks.lessons::get)
                    ?.takeIf { it.open > 0 }
                    ?.let { lesson.id to it }
            }
            .toMap()
    }

    private fun initialState(): ScheduleUiState {
        val today = clock.today()
        val selected = today.normalizeToStudyDay()
        val weekStart = selected.startOfStudyWeek()
        return ScheduleUiState(
            selectedGroup = null,
            selectedDate = selected,
            weekStart = weekStart,
            today = today,
            weekChips = weekStart.studyWeekDates().map { date ->
                DayChip(
                    date = date,
                    hasLessons = false,
                    hasExams = false,
                    isToday = date == today,
                    isSelected = date == selected,
                )
            },
            window = emptyMap(),
            nextLessonId = null,
            lessonPhases = emptyMap(),
            notedLessonIds = emptySet(),
            attendanceBadges = emptyMap(),
            courseStandings = emptyMap(),
            layout = ScheduleLayout.DAY,
            isRefreshing = false,
            isInitialised = false,
        )
    }
}

sealed interface ScheduleEvent {
    data class RefreshFailed(val error: ScheduleError) : ScheduleEvent
}

private data class WeekFreshness(
    val groupId: String?,
    val fetchedAt: Map<LocalDate, Instant>,
) {
    companion object {
        val Unknown = WeekFreshness(groupId = null, fetchedAt = emptyMap())
    }
}

private data class WindowContent(
    val days: List<ScheduleDay>,
    val notedLessonIds: Set<String>,
    val attendance: AttendanceRegister,
    val progress: SemesterProgress?,
    val tasks: TaskBadgeSet?,
)

private data class ScheduleSettings(
    val group: StudyGroup?,
    val layout: ScheduleLayout,
)

private data class WeekStatuses(
    val loaded: Set<LocalDate>,
    val refreshing: Set<LocalDate>,
    val failed: Set<LocalDate>,
) {
    fun statusFor(weekStart: LocalDate): DayLoadStatus = when {
        weekStart in loaded -> DayLoadStatus.READY
        weekStart in failed -> DayLoadStatus.FAILED
        else -> DayLoadStatus.LOADING
    }
}

private fun Exception.toScheduleError(): ScheduleError = when (this) {
    is IOException -> ScheduleError.NETWORK
    else -> ScheduleError.UNKNOWN
}
