package org.bonchhub.community.feature.teachers.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSearchField
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.ErrorState
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.RatingValue
import org.bonchhub.community.core.designsystem.component.SearchQueryEffect
import org.bonchhub.community.core.designsystem.component.SectionSkeleton
import org.bonchhub.community.core.designsystem.component.bonchListSection
import org.bonchhub.community.core.designsystem.component.rememberSettled
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.feature.teachers.domain.TeacherProfile
import org.bonchhub.community.feature.teachers.domain.TeacherSort
import org.bonchhub.community.feature.teachers.domain.TeachersScope
import org.bonchhub.community.feature.teachers.ui.components.TeacherDepartmentChip
import org.bonchhub.community.feature.teachers.ui.components.TeacherDepartmentSheet
import kotlinx.coroutines.launch

@Composable
fun TeachersRoute(
    onBack: () -> Unit,
    onOpenTeacher: (Int) -> Unit,
    viewModel: TeachersViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    TeachersScreen(
        uiState = uiState,
        onBack = onBack,
        onOpenTeacher = onOpenTeacher,
        onQueryChanged = viewModel::onQueryChanged,
        onSortSelected = viewModel::onSortSelected,
        onScopeSelected = viewModel::onScopeSelected,
        onDepartmentSelected = viewModel::onDepartmentSelected,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeachersScreen(
    uiState: TeachersUiState,
    onBack: () -> Unit,
    onOpenTeacher: (Int) -> Unit,
    onQueryChanged: (String) -> Unit,
    onSortSelected: (TeacherSort) -> Unit,
    onScopeSelected: (TeachersScope) -> Unit,
    onDepartmentSelected: (String?) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
) {
    val listState = rememberLazyListState()
    var showsDepartmentSheet by rememberSaveable { mutableStateOf(false) }
    val haptics = LocalHaptics.current
    val scope = rememberCoroutineScope()
    val selectDepartment: (String?) -> Unit = { id ->
        onDepartmentSelected(id)
        scope.launch { listState.scrollToItem(0) }
    }
    val searchState = rememberTextFieldState()
    SearchQueryEffect(searchState, onQueryChanged)

    DetailScaffold(
        title = stringResource(R.string.menu_teachers),
        onBack = onBack,
        actions = { SortMenu(current = uiState.sort, onSortSelected = onSortSelected) },
    ) { padding ->
        ScrollToTopHandler(listState)

        CenteredContent(modifier = Modifier.padding(padding)) {
            Column(modifier = Modifier.fillMaxSize()) {
                val teachers = uiState.teachers

                if (uiState.hasDirectory) {
                    BonchSearchField(
                        state = searchState,
                        placeholder = stringResource(R.string.teachers_search),
                    )
                    if (uiState.canScopeToGroup) {
                        ScopeSwitch(
                            scope = uiState.scope,
                            groupName = uiState.group?.name.orEmpty(),
                            onScopeSelected = onScopeSelected,
                        )
                    }
                    if (uiState.showsDepartmentFilter) {
                        TeacherDepartmentChip(
                            selection = uiState.department,
                            onChoose = { showsDepartmentSheet = true },
                            onClear = {
                                haptics.tick()
                                selectDepartment(null)
                            },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                }

                val settled = rememberSettled()

                PullToRefreshBox(
                    isRefreshing = uiState.status.isRefreshing,
                    onRefresh = onRefresh,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    when {
                        teachers == null && uiState.status.hasFailed ->
                            ErrorFullPage(uiState, onRetry)

                        teachers == null && !settled -> Box(Modifier.fillMaxSize())

                        teachers == null -> SectionSkeleton()

                        else -> TeachersList(
                            uiState = uiState,
                            teachers = teachers,
                            listState = listState,
                            onOpenTeacher = onOpenTeacher,
                            onClearDepartment = { selectDepartment(null) },
                        )
                    }
                }
            }
        }
    }

    if (showsDepartmentSheet) {
        TeacherDepartmentSheet(
            catalog = uiState.departments,
            selectedId = uiState.department?.id,
            onSelect = selectDepartment,
            onDismiss = { showsDepartmentSheet = false },
        )
    }
}

@Composable
private fun ErrorFullPage(uiState: TeachersUiState, onRetry: () -> Unit) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.fillParentMaxSize(),
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) {
                ErrorState(error = uiState.status.error!!, onRetry = onRetry)
            }
        }
    }
}

@Composable
private fun TeachersList(
    uiState: TeachersUiState,
    teachers: List<TeacherProfile>,
    listState: LazyListState,
    onOpenTeacher: (Int) -> Unit,
    onClearDepartment: () -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp),
    ) {
        val department = uiState.department
        if (teachers.isEmpty() && department != null && uiState.query.isBlank()) {
            item(key = "empty-department") {
                MessageState(
                    icon = BonchIcons.AccountBalance,
                    title = stringResource(
                        if (uiState.scope == TeachersScope.MY_GROUP) {
                            R.string.teachers_department_empty_group
                        } else {
                            R.string.teachers_department_empty_all
                        },
                    ),
                    body = department.title,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    action = {
                        FilledTonalButton(onClick = onClearDepartment) {
                            Text(stringResource(R.string.teachers_department_clear))
                        }
                    },
                )
            }
        } else if (teachers.isEmpty()) {
            item(key = "empty") {
                MessageState(
                    icon = BonchIcons.People,
                    title = stringResource(
                        if (uiState.query.isNotBlank()) {
                            R.string.teachers_nothing_found
                        } else {
                            R.string.teachers_group_empty_title
                        },
                    ),
                    body = stringResource(
                        if (uiState.query.isNotBlank()) {
                            R.string.teachers_nothing_found_body
                        } else {
                            R.string.teachers_group_empty_body
                        },
                    ),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                )
            }
        } else {
            bonchListSection(
                items = teachers,
                sectionKey = "teachers",
                key = { it.id },
            ) { teacher, shape ->
                TeacherRow(
                    teacher = teacher,
                    shape = shape,
                    subtitle = uiState.groupSubjects[teacher.id]
                        ?.takeIf { uiState.scope == TeachersScope.MY_GROUP && it.isNotEmpty() }
                        ?.joinToString(" · "),
                    onClick = { onOpenTeacher(teacher.id) },
                )
            }
        }
    }
}

@Composable
private fun ScopeSwitch(
    scope: TeachersScope,
    groupName: String,
    onScopeSelected: (TeachersScope) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
    ) {
        TeachersScope.entries.forEachIndexed { index, option ->
            SegmentedButton(
                selected = scope == option,
                onClick = { onScopeSelected(option) },
                shape = SegmentedButtonDefaults.itemShape(index, TeachersScope.entries.size),
            ) {
                Text(
                    text = when (option) {
                        TeachersScope.ALL -> stringResource(R.string.teachers_scope_all)
                        TeachersScope.MY_GROUP -> groupName
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun TeacherRow(
    teacher: TeacherProfile,
    shape: Shape,
    subtitle: String?,
    onClick: () -> Unit,
) {
    BonchListRow(shape = shape, onClick = onClick) {
        BonchAvatar(name = teacher.fullName, size = 44.dp, photoUrl = teacher.avatarUrl)
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = teacher.fullName,
            subtitle = subtitle ?: if (teacher.isUnrated) {
                stringResource(R.string.teachers_no_reviews)
            } else {
                pluralStringResource(R.plurals.reviews, teacher.reviewCount, teacher.reviewCount)
            },
        )
        Spacer(Modifier.width(12.dp))
        RatingValue(rating = teacher.rating.takeUnless { teacher.isUnrated })
    }
}

@Composable
private fun SortMenu(current: TeacherSort, onSortSelected: (TeacherSort) -> Unit) {
    var expanded by remember { mutableStateOf(false) }

    IconButton(onClick = { expanded = true }) {
        Icon(
            imageVector = BonchIcons.Sort,
            contentDescription = stringResource(R.string.teachers_sort),
        )
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        TeacherSort.entries.forEach { option ->
            DropdownMenuItem(
                text = { Text(stringResource(option.labelRes)) },
                onClick = {
                    expanded = false
                    onSortSelected(option)
                },
                leadingIcon = {
                    RadioButton(selected = option == current, onClick = null)
                },
            )
        }
    }
}

private val TeacherSort.labelRes: Int
    get() = when (this) {
        TeacherSort.NAME_ASC -> R.string.teachers_sort_name_asc
        TeacherSort.NAME_DESC -> R.string.teachers_sort_name_desc
        TeacherSort.RATING_DESC -> R.string.teachers_sort_rating_desc
        TeacherSort.RATING_ASC -> R.string.teachers_sort_rating_asc
        TeacherSort.REVIEWS_DESC -> R.string.teachers_sort_reviews_desc
    }
