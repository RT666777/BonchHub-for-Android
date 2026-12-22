package org.bonchhub.community.feature.studyplan.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.ui.AccountSection
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.feature.semester.data.SemesterProgressRepository
import org.bonchhub.community.feature.semester.domain.SemesterTerm
import org.bonchhub.community.feature.studyplan.data.StudyPlanRepository
import org.bonchhub.community.feature.studyplan.domain.StudyPlan
import org.bonchhub.community.feature.studyplan.domain.StudyPlanControlFilter
import org.bonchhub.community.feature.studyplan.domain.StudyPlanCourseFilter
import org.bonchhub.community.feature.studyplan.domain.StudyPlanPosition
import org.bonchhub.community.feature.studyplan.domain.StudyPlanProgress
import org.bonchhub.community.feature.studyplan.domain.StudyPlanSemester
import org.bonchhub.community.feature.studyplan.domain.StudyPlanSemesterStage
import org.bonchhub.community.feature.studyplan.domain.StudyPlanSummary
import org.bonchhub.community.feature.studyplan.domain.filtered
import org.bonchhub.community.feature.studyplan.domain.initialCourseFilter
import org.bonchhub.community.feature.studyplan.domain.searchedSubjects
import org.bonchhub.community.feature.studyplan.domain.reconciledWith
import org.bonchhub.community.feature.university.data.UniversityRepository
import org.bonchhub.community.feature.university.domain.StudyProgress
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

@Immutable
data class StudyPlanSemesterRow(
    val semester: StudyPlanSemester,
    val stage: StudyPlanSemesterStage?,
    val load: StudyPlanSummary,
)

@Immutable
data class StudyPlanUiState(
    val plan: StudyPlan? = null,
    val status: LoadStatus = LoadStatus(),
    val updatedAt: Instant? = null,
    val courses: List<Int> = emptyList(),
    val courseFilter: StudyPlanCourseFilter? = null,
    val controlFilter: StudyPlanControlFilter = StudyPlanControlFilter.ANY,
    val query: String = "",
    val semesters: List<StudyPlanSemesterRow> = emptyList(),
    val summary: StudyPlanSummary? = null,
    val progress: StudyPlanProgress? = null,
) {
    val isSearching: Boolean get() = query.isNotBlank()

    val canWidenCourse: Boolean get() = courseFilter is StudyPlanCourseFilter.Course
    val canResetControl: Boolean get() = controlFilter != StudyPlanControlFilter.ANY
}

@HiltViewModel
class StudyPlanViewModel @Inject constructor(
    repository: StudyPlanRepository,
    private val universityRepository: UniversityRepository,
    semesterProgress: SemesterProgressRepository,
    preferences: UserPreferencesRepository,
    private val accounts: AccountRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val section = AccountSection(viewModelScope, accounts, repository.section)
    private val position = AccountSection(viewModelScope, accounts, universityRepository.progressSection)

    private val courseFilter = MutableStateFlow<StudyPlanCourseFilter?>(null)
    private val controlFilter = MutableStateFlow(StudyPlanControlFilter.ANY)
    private val query = MutableStateFlow("")

    @OptIn(ExperimentalCoroutinesApi::class)
    private val term: Flow<SemesterTerm?> = preferences.selectedGroup
        .map { it?.id }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(null) else semesterProgress.observe(id) }
        .map { it?.term }
        .distinctUntilChanged()

    private val currentPosition: Flow<StudyPlanPosition?> = position.content.map { it.toPosition() }

    private val selection: Flow<Selection> =
        combine(courseFilter, controlFilter, query, ::Selection)

    private val context: Flow<PlanContext> =
        combine(currentPosition, term, ::PlanContext)

    val uiState: StateFlow<StudyPlanUiState> = combine(
        section.content,
        section.status,
        section.fetchedAt,
        selection,
        context,
    ) { plan, status, fetchedAt, selection, context ->
        buildState(plan, status, fetchedAt, selection, context)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StudyPlanUiState(),
    )

    init {
        section.onOpened()
        position.onOpened()

        viewModelScope.launch {
            val plan = section.content.filterNotNull().first()
            val known = accounts.account.first()?.userId
                ?.let { universityRepository.progressSection.peek(it) }
                .toPosition()
            courseFilter.update { it ?: initialCourseFilter(plan.courses(), known) }
        }
    }

    fun onRefresh() {
        section.onRefresh()
        position.onRefresh()
    }

    fun onRetry() = section.onRetry()

    fun onCourseSelected(filter: StudyPlanCourseFilter) {
        courseFilter.value = filter
    }

    fun onControlFilterSelected(filter: StudyPlanControlFilter) {
        controlFilter.value = filter
    }

    fun onQueryChanged(value: String) {
        query.value = value
    }

    private fun buildState(
        plan: StudyPlan?,
        status: LoadStatus,
        fetchedAt: Instant?,
        selection: Selection,
        context: PlanContext,
    ): StudyPlanUiState {
        val updatedAt = plan?.updatedAt ?: fetchedAt
        if (plan == null) return StudyPlanUiState(status = status, updatedAt = updatedAt)

        val courses = plan.courses()
        val course = selection.course?.reconciledWith(courses)
        val scope = plan.semesters.filter { course?.includes(it) ?: true }
        val trimmedQuery = selection.query.trim()
        val searched = if (trimmedQuery.isEmpty()) null else searchedSubjects(scope, trimmedQuery)

        val position = context.position?.takeIf { known ->
            plan.semesters.any { it.course == known.course && it.semester == known.semester }
        }

        return StudyPlanUiState(
            plan = plan,
            status = status,
            updatedAt = updatedAt,
            courses = courses,
            courseFilter = course,
            controlFilter = selection.control,
            query = selection.query,
            semesters = scope
                .map { semester ->
                    StudyPlanSemesterRow(
                        semester = semester.filtered { subject ->
                            selection.control.matches(subject) && (searched == null || subject in searched)
                        },
                        stage = position?.stage(semester),
                        load = StudyPlanSummary.of(listOf(semester)),
                    )
                }
                .filter { it.semester.subjects.isNotEmpty() },
            summary = if (trimmedQuery.isEmpty() && scope.isNotEmpty()) {
                StudyPlanSummary.of(scope.map { it.filtered(selection.control::matches) })
            } else {
                null
            },
            progress = position?.takeIf { scope.isNotEmpty() }?.let { known ->
                StudyPlanProgress.of(
                    semesters = scope,
                    position = known,
                    currentFraction = context.term?.elapsedFraction(clock.today()),
                )
            },
        )
    }

    private data class Selection(
        val course: StudyPlanCourseFilter?,
        val control: StudyPlanControlFilter,
        val query: String,
    )

    private data class PlanContext(
        val position: StudyPlanPosition?,
        val term: SemesterTerm?,
    )
}

private fun StudyPlan.courses(): List<Int> = semesters.map { it.course }.distinct().sorted()

private fun StudyProgress?.toPosition(): StudyPlanPosition? {
    val course = this?.course ?: return null
    val semester = this.semester ?: return null
    return StudyPlanPosition(course, semester)
}
