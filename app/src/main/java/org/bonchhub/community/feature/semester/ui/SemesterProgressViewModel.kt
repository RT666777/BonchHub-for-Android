package org.bonchhub.community.feature.semester.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.core.coroutines.DefaultDispatcher
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.core.ui.LoadTrigger
import org.bonchhub.community.core.ui.ScreenLoader
import org.bonchhub.community.feature.semester.data.SemesterProgressRepository
import org.bonchhub.community.feature.semester.data.SemesterRecordInputs
import org.bonchhub.community.feature.semester.data.SemesterRecordRepository
import org.bonchhub.community.feature.semester.domain.SemesterProgress
import org.bonchhub.community.feature.semester.domain.SemesterRecord
import org.bonchhub.community.feature.semester.domain.SubjectCourse
import org.bonchhub.community.navigation.SubjectCourseDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import javax.inject.Inject

@Immutable
data class SemesterSource(
    val hasGroup: Boolean? = null,
    val progress: SemesterProgress? = null,
    val record: SemesterRecord? = null,
)

internal fun semesterRecordOf(progress: SemesterProgress?, inputs: SemesterRecordInputs?): SemesterRecord? {
    val term = progress?.term ?: return null
    val attendance = inputs?.attendance ?: return null
    if (attendance.termKey != term.key || attendance.groupId == null || attendance.groupId != progress.groupId) {
        return null
    }
    return SemesterRecord.build(
        term = term,
        courses = progress.courses,
        journal = inputs.journal.orEmpty(),
        attendance = attendance.marks,
    )
}

class SemesterSection(
    private val scope: CoroutineScope,
    private val preferences: UserPreferencesRepository,
    private val repository: SemesterProgressRepository,
    private val records: SemesterRecordRepository,
    defaultDispatcher: CoroutineDispatcher,
) {
    private val loader = ScreenLoader(scope)

    val status: StateFlow<LoadStatus> get() = loader.status

    private val groupId: Flow<String?> = preferences.selectedGroup.map { it?.id }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val progress: Flow<SemesterSource> = groupId
        .flatMapLatest { id ->
            if (id == null) {
                flowOf(SemesterSource(hasGroup = false))
            } else {
                repository.observe(id).map { SemesterSource(hasGroup = true, progress = it) }
            }
        }

    val source: StateFlow<SemesterSource> = combine(progress, records.observe()) { source, inputs ->
        source.copy(record = semesterRecordOf(source.progress, inputs))
    }
        .flowOn(defaultDispatcher)
        .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SemesterSource())

    fun onOpened() {
        scope.launch { records.refresh(force = false) }
        scope.launch {
            val id = groupId.first() ?: return@launch
            val trigger = if (repository.peek(id) == null) LoadTrigger.INITIAL else LoadTrigger.BACKGROUND
            load(id, trigger)
        }
    }

    fun onRefresh() {
        scope.launch { records.refresh(force = true) }
        loadCurrent(LoadTrigger.USER)
    }

    fun onRetry() = loadCurrent(LoadTrigger.INITIAL)

    private fun loadCurrent(trigger: LoadTrigger) {
        scope.launch { groupId.first()?.let { load(it, trigger) } }
    }

    private fun load(groupId: String, trigger: LoadTrigger) {
        loader.load(trigger, hasContent = source.value.progress != null) {
            repository.refresh(groupId, force = trigger == LoadTrigger.USER)
        }
    }
}

@Immutable
data class SemesterProgressUiState(
    val source: SemesterSource = SemesterSource(),
    val courses: List<SubjectCourse> = emptyList(),
    val byDeadline: Boolean = true,
    val status: LoadStatus = LoadStatus(),
    val now: LocalDateTime = LocalDateTime.MIN,
)

@HiltViewModel
class SemesterProgressViewModel @Inject constructor(
    private val preferences: UserPreferencesRepository,
    repository: SemesterProgressRepository,
    records: SemesterRecordRepository,
    @DefaultDispatcher defaultDispatcher: CoroutineDispatcher,
    private val clock: AppClock,
) : ViewModel() {
    private val section = SemesterSection(viewModelScope, preferences, repository, records, defaultDispatcher)

    private val now = MutableStateFlow(clock.now())

    val uiState: StateFlow<SemesterProgressUiState> = combine(
        section.source,
        preferences.semesterProgressByDeadline,
        section.status,
        now,
    ) { source, byDeadline, status, moment ->
        SemesterProgressUiState(
            source = source,
            courses = source.progress?.let { progress ->
                if (byDeadline) progress.coursesByDeadline(moment) else progress.coursesByTitle()
            }.orEmpty(),
            byDeadline = byDeadline,
            status = status,
            now = moment,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SemesterProgressUiState())

    init {
        section.onOpened()
    }

    fun onResumed() {
        now.value = clock.now()
    }

    fun onRefresh() = section.onRefresh()

    fun onRetry() = section.onRetry()

    fun onOrderSelected(byDeadline: Boolean) {
        viewModelScope.launch { preferences.setSemesterProgressByDeadline(byDeadline) }
    }
}

@Immutable
data class SubjectCourseUiState(
    val source: SemesterSource = SemesterSource(),
    val course: SubjectCourse? = null,
    val status: LoadStatus = LoadStatus(),
    val now: LocalDateTime = LocalDateTime.MIN,
)

@HiltViewModel
class SubjectCourseViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    preferences: UserPreferencesRepository,
    repository: SemesterProgressRepository,
    records: SemesterRecordRepository,
    @DefaultDispatcher defaultDispatcher: CoroutineDispatcher,
    private val clock: AppClock,
) : ViewModel() {
    private val key = savedStateHandle.toRoute<SubjectCourseDestination>().subjectKey

    private val section = SemesterSection(viewModelScope, preferences, repository, records, defaultDispatcher)

    private val now = MutableStateFlow(clock.now())

    val uiState: StateFlow<SubjectCourseUiState> = combine(
        section.source,
        section.status,
        now,
    ) { source, status, moment ->
        SubjectCourseUiState(
            source = source,
            course = source.progress?.courseByKey(key),
            status = status,
            now = moment,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SubjectCourseUiState())

    init {
        section.onOpened()
    }

    fun onResumed() {
        now.value = clock.now()
    }

    fun onRefresh() = section.onRefresh()

    fun onRetry() = section.onRetry()
}

private const val STOP_TIMEOUT_MILLIS = 5_000L
