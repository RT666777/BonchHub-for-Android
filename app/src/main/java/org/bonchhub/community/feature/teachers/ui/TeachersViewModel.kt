package org.bonchhub.community.feature.teachers.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.coroutines.DefaultDispatcher
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.core.ui.LoadTrigger
import org.bonchhub.community.core.ui.ScreenLoader
import org.bonchhub.community.feature.teachers.data.TeachersRepository
import org.bonchhub.community.feature.teachers.domain.GroupTeacherLink
import org.bonchhub.community.feature.teachers.domain.TeacherDepartment
import org.bonchhub.community.feature.teachers.domain.TeacherDepartmentCatalog
import org.bonchhub.community.feature.teachers.domain.TeacherProfile
import org.bonchhub.community.feature.teachers.domain.TeacherSort
import org.bonchhub.community.feature.teachers.domain.TeachersScope
import org.bonchhub.community.feature.teachers.domain.inDepartment
import org.bonchhub.community.feature.teachers.domain.matching
import org.bonchhub.community.feature.teachers.domain.scopedTeachers
import org.bonchhub.community.feature.schedule.domain.model.StudyGroup
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class TeachersUiState(
    val teachers: List<TeacherProfile>? = null,
    val hasDirectory: Boolean = false,
    val status: LoadStatus = LoadStatus(),
    val query: String = "",
    val sort: TeacherSort = TeacherSort.NAME_ASC,
    val scope: TeachersScope = TeachersScope.ALL,
    val group: StudyGroup? = null,
    val groupSubjects: Map<Int, List<String>> = emptyMap(),
    val departments: TeacherDepartmentCatalog = TeacherDepartmentCatalog.Empty,
    val department: TeacherDepartment? = null,
) {
    val showsDepartmentFilter: Boolean get() = department != null || !departments.isEmpty

    val canScopeToGroup: Boolean get() = group != null
}

@HiltViewModel
class TeachersViewModel @Inject constructor(
    private val repository: TeachersRepository,
    userPreferences: UserPreferencesRepository,
    @param:DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val loader = ScreenLoader(viewModelScope)
    private val query = MutableStateFlow("")
    private val sort = MutableStateFlow(TeacherSort.NAME_ASC)
    private val scope = MutableStateFlow(TeachersScope.ALL)

    private val departmentId = MutableStateFlow<String?>(null)
    private val group = userPreferences.selectedGroup
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val directory: StateFlow<List<TeacherProfile>?> =
        repository.directory.observe(repository.sharedKey)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val groupCheckFoundNothing = MutableStateFlow(false)

    private var groupCheck: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    private val groupLinks: StateFlow<List<GroupTeacherLink>?> =
        group.map { it?.id }
            .distinctUntilChanged()
            .flatMapLatest { groupId ->
                if (groupId == null) {
                    flowOf(emptyList())
                } else {
                    repository.groupTeachers(groupId).observe(repository.sharedKey)
                        .onStart { emit(null) }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val tabTeachers: Flow<List<TeacherProfile>?> = combine(
        directory,
        scope,
        groupLinks,
        groupCheckFoundNothing,
    ) { teachers, scope, links, foundNothing ->
        scopedTeachers(
            directory = teachers,
            scope = scope,
            links = links,
            checkFoundNothing = foundNothing,
        )
    }

    private val departments: Flow<TeacherDepartmentCatalog> = tabTeachers
        .map { it?.let(TeacherDepartmentCatalog::of) ?: TeacherDepartmentCatalog.Empty }
        .distinctUntilChanged()

    private val orderedTeachers: Flow<List<TeacherProfile>?> = combine(
        tabTeachers,
        departmentId,
        sort,
    ) { teachers, departmentId, sort ->
        teachers?.inDepartment(departmentId)?.let(sort::sort)
    }

    private val chrome: Flow<Chrome> = combine(
        directory.map { it != null }.distinctUntilChanged(),
        sort,
        scope,
        group,
        groupLinks,
    ) { hasDirectory, sort, scope, group, links ->
        Chrome(
            hasDirectory = hasDirectory,
            sort = sort,
            scope = scope,
            group = group,
            groupSubjects = links.orEmpty().associate { it.teacherId to it.subjects },
        )
    }.combine(departments) { chrome, departments ->
        chrome.copy(departments = departments)
    }.combine(departmentId) { chrome, id ->
        chrome.copy(department = TeacherDepartment.of(id))
    }

    val uiState: StateFlow<TeachersUiState> = combine(
        orderedTeachers,
        query,
        loader.status,
        chrome,
    ) { ordered, query, status, chrome ->
        TeachersUiState(
            teachers = ordered?.matching(query),
            hasDirectory = chrome.hasDirectory,
            status = status,
            query = query,
            sort = chrome.sort,
            scope = chrome.scope,
            group = chrome.group,
            groupSubjects = chrome.groupSubjects,
            departments = chrome.departments,
            department = chrome.department,
        )
    }.flowOn(defaultDispatcher).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TeachersUiState(),
    )

    init {
        viewModelScope.launch {
            when {
                repository.directory.peek(repository.sharedKey) == null ->
                    load(LoadTrigger.INITIAL)

                !repository.directory.isFresh(repository.sharedKey) ->
                    load(LoadTrigger.BACKGROUND)
            }
        }
        viewModelScope.launch {
            group.map { it?.id }.distinctUntilChanged().collect { groupId ->
                if (scope.value == TeachersScope.MY_GROUP && groupId != null) {
                    loadGroupTeachers(groupId)
                }
            }
        }
    }

    fun onQueryChanged(value: String) {
        query.value = value
    }

    fun onDepartmentSelected(id: String?) {
        departmentId.value = id
    }

    fun onSortSelected(value: TeacherSort) {
        sort.value = value
    }

    fun onScopeSelected(value: TeachersScope) {
        scope.value = value
        if (value == TeachersScope.MY_GROUP) group.value?.id?.let { loadGroupTeachers(it) }
    }

    fun onRefresh() {
        load(LoadTrigger.USER)
        group.value?.id?.let { loadGroupTeachers(it, force = true) }
    }

    fun onRetry() = load(LoadTrigger.INITIAL)

    private fun load(trigger: LoadTrigger) {
        loader.load(trigger, hasContent = directory.value != null) {
            repository.directory.refresh(repository.sharedKey)
        }
    }

    private fun loadGroupTeachers(groupId: String, force: Boolean = false) {
        if (!force && groupCheck?.isActive == true) return
        groupCheckFoundNothing.value = false
        groupCheck = viewModelScope.launch {
            try {
                val section = repository.groupTeachers(groupId)
                val cached = section.peek(repository.sharedKey)
                if (force || cached == null || !section.isFresh(repository.sharedKey)) {
                    section.refresh(repository.sharedKey)
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                groupCheckFoundNothing.value = true
            }
        }
    }

    private data class Chrome(
        val hasDirectory: Boolean,
        val sort: TeacherSort,
        val scope: TeachersScope,
        val group: StudyGroup?,
        val groupSubjects: Map<Int, List<String>>,
        val departments: TeacherDepartmentCatalog = TeacherDepartmentCatalog.Empty,
        val department: TeacherDepartment? = null,
    )
}
