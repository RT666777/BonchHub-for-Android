package org.bonchhub.community.feature.tasks.ui

import java.time.LocalDate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionRow
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchChoiceSection
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchHeaderAction
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSearchField
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.BonchSwitchRow
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.SearchQueryEffect
import org.bonchhub.community.core.designsystem.component.SectionSkeleton
import org.bonchhub.community.core.designsystem.component.rememberSettled
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.feature.tasks.domain.TaskDue
import org.bonchhub.community.feature.tasks.domain.TaskListOptions
import org.bonchhub.community.feature.tasks.domain.TaskListSection
import org.bonchhub.community.feature.tasks.domain.TaskSection
import org.bonchhub.community.feature.tasks.ui.components.TaskRowContent
import kotlinx.coroutines.launch

@Composable
fun TasksRoute(
    onBack: () -> Unit,
    onOpenTask: (String) -> Unit,
    onNewTask: () -> Unit,
    onSignIn: () -> Unit,
    onEditPost: (Long) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    viewModel: TasksViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var openShared by rememberSaveable { mutableStateOf<String?>(null) }
    val open: (String) -> Unit = { id -> if (uiState.rows[id]?.shared != null) openShared = id else onOpenTask(id) }
    LifecycleResumeEffect(Unit) {
        viewModel.onShown()
        onPauseOrDispose { }
    }
    TasksScreen(
        uiState = uiState,
        viewModel = viewModel,
        onBack = onBack,
        onOpenTask = open,
        onNewTask = onNewTask,
        onSignIn = onSignIn,
    )

    openShared?.let { reference ->
        SharedTaskSheet(
            reference = reference,
            onDismiss = { openShared = null },
            onEditPost = onEditPost,
            onMessage = viewModel::showMessage,
            onOpenDay = onOpenDay,
        )
    }
}

private sealed interface TasksSheet {
    data class Actions(val clientId: String) : TasksSheet
    data object View : TasksSheet
    data object ConfirmDeleteCompleted : TasksSheet
}

@Composable
private fun TasksScreen(
    uiState: TasksUiState,
    viewModel: TasksViewModel,
    onBack: () -> Unit,
    onOpenTask: (String) -> Unit,
    onNewTask: () -> Unit,
    onSignIn: () -> Unit,
) {
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    var sheet by remember { mutableStateOf<TasksSheet?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    val searchState = rememberTextFieldState()
    SearchQueryEffect(searchState, viewModel::onQueryChanged)

    TasksEvents(viewModel, snackbarHostState)

    val signedIn = uiState.isSignedIn == true
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 24 } }

    DetailScaffold(
        title = stringResource(R.string.tasks_title),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        actions = {
            if (signedIn) {
                IconButton(
                    onClick = {
                        if (searching) searchState.clearText()
                        searching = !searching
                    },
                ) {
                    Icon(
                        imageVector = if (searching) Icons.Default.Clear else Icons.Default.Search,
                        contentDescription = stringResource(if (searching) R.string.tasks_search_close else R.string.tasks_search),
                    )
                }
                IconButton(onClick = { sheet = TasksSheet.View }) {
                    Icon(BonchIcons.FilterList, contentDescription = stringResource(R.string.tasks_view_options))
                }
            }
        },
        floatingActionButton = {
            if (signedIn) {
                ExtendedFloatingActionButton(
                    onClick = onNewTask,
                    expanded = fabExpanded,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.tasks_new)) },
                )
            }
        },
    ) { padding ->
        ScrollToTopHandler(listState)
        CenteredContent(modifier = Modifier.padding(padding)) {
            Column(Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = searching && signedIn,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    BonchSearchField(state = searchState, placeholder = stringResource(R.string.tasks_search))
                }

                PullToRefreshBox(
                    isRefreshing = uiState.isRefreshing,
                    onRefresh = viewModel::onRefresh,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    TasksBody(
                        uiState = uiState,
                        listState = listState,
                        viewModel = viewModel,
                        onOpenTask = onOpenTask,
                        onNewTask = onNewTask,
                        onSignIn = onSignIn,
                        onLongPress = { sheet = TasksSheet.Actions(it) },
                    )
                }
            }
        }
    }

    when (val current = sheet) {
        is TasksSheet.Actions -> TaskActionsSheet(
            clientId = current.clientId,
            viewModel = viewModel,
            onOpenTask = onOpenTask,
            onDismiss = { sheet = null },
        )

        TasksSheet.View -> TaskViewSheet(
            uiState = uiState,
            viewModel = viewModel,
            onDeleteCompleted = { sheet = TasksSheet.ConfirmDeleteCompleted },
            onDismiss = { sheet = null },
        )

        TasksSheet.ConfirmDeleteCompleted -> BonchConfirmSheet(
            icon = Icons.Default.Delete,
            title = stringResource(R.string.tasks_delete_completed_confirm),
            body = pluralStringResource(R.plurals.tasks_delete_completed_body, uiState.completedCount, uiState.completedCount),
            confirmLabel = stringResource(R.string.tasks_delete_completed),
            isDestructive = true,
            onConfirm = {
                viewModel.onDeleteCompleted()
                sheet = null
            },
            onDismiss = { sheet = null },
        )

        null -> Unit
    }
}

@Composable
private fun TasksBody(
    uiState: TasksUiState,
    listState: LazyListState,
    viewModel: TasksViewModel,
    onOpenTask: (String) -> Unit,
    onNewTask: () -> Unit,
    onSignIn: () -> Unit,
    onLongPress: (String) -> Unit,
) {
    val settled = rememberSettled()
    when {
        uiState.isSignedIn == null -> Box(Modifier.fillMaxSize())

        uiState.isSignedIn == false -> FullPage {
            MessageState(
                icon = BonchIcons.Checklist,
                title = stringResource(R.string.tasks_signed_out_title),
                body = stringResource(R.string.tasks_signed_out_body),
                action = { Button(onClick = onSignIn) { Text(stringResource(R.string.tasks_sign_in)) } },
            )
        }

        !uiState.isLoaded && !uiState.hasRows -> if (settled) SectionSkeleton(rows = 5) else Box(Modifier.fillMaxSize())

        !uiState.hasRows && uiState.query.isNotBlank() -> FullPage {
            MessageState(
                icon = Icons.Default.Search,
                title = stringResource(R.string.tasks_search_empty_title),
                body = stringResource(R.string.tasks_search_empty_body, uiState.query),
            )
        }

        !uiState.hasRows -> FullPage {
            MessageState(
                icon = BonchIcons.Checklist,
                title = stringResource(
                    if (uiState.options.onlyLessonTasks) R.string.tasks_empty_lessons_title else R.string.tasks_empty_title,
                ),
                body = stringResource(R.string.tasks_empty_body),
                action = {
                    FilledTonalButton(onClick = onNewTask) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.tasks_new))
                    }
                },
            )
        }

        else -> LazyColumn(
            state = listState,
            modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 96.dp),
        ) {
            if (uiState.sessionExpired) {
                item(key = "session") {
                    Text(
                        text = stringResource(R.string.tasks_session_expired),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            uiState.sections.forEach { section ->
                taskSection(
                    section = section,
                    uiState = uiState,
                    viewModel = viewModel,
                    onOpenTask = onOpenTask,
                    onLongPress = onLongPress,
                )
            }
        }
    }
}

@Composable
private fun FullPage(content: @Composable () -> Unit) {
    LazyColumn(Modifier.collapsingAppBarScroll().fillMaxSize()) {
        item {
            Box(Modifier.fillParentMaxSize().padding(bottom = 48.dp), contentAlignment = Alignment.Center) { content() }
        }
    }
}

private fun LazyListScope.taskSection(
    section: TaskListSection,
    uiState: TasksUiState,
    viewModel: TasksViewModel,
    onOpenTask: (String) -> Unit,
    onLongPress: (String) -> Unit,
) {
    val isCompleted = section.section == TaskSection.Completed
    item(key = "header-${section.section.key}", contentType = "task-header") {
        val resources = LocalContext.current.resources
        val bySubject = uiState.options.grouping == TaskListOptions.Grouping.BY_SUBJECT
        val title = TaskText.section(resources, section.section, bySubject)
        BonchSectionHeader(
            text = title,
            trailing = if (isCompleted) uiState.completedCount.toString() else null,
            color = if (section.section == TaskSection.Overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            action = if (isCompleted && uiState.query.isBlank()) {
                BonchHeaderAction(
                    label = stringResource(if (uiState.isCompletedExpanded) R.string.tasks_completed_hide else R.string.tasks_completed_show),
                    onClick = { viewModel.onCompletedExpanded(!uiState.isCompletedExpanded) },
                )
            } else {
                null
            },
            modifier = Modifier.animateItem(),
        )
    }
    val count = section.taskIds.size
    section.taskIds.forEachIndexed { index, id ->
        val model = uiState.rows[id] ?: return@forEachIndexed
        item(key = id, contentType = "task") {
            SwipeableTaskRow(
                model = model,
                shape = BonchListDefaults.rowShape(index, count),
                onToggle = { fromSwipe -> viewModel.onToggle(id, fromSwipe) },
                onDelete = { viewModel.onDelete(id) },
                onOpen = { onOpenTask(id) },
                onLongPress = { onLongPress(id) },
                modifier = Modifier
                    .animateItem()
                    .padding(bottom = if (index == count - 1) 0.dp else BonchListDefaults.RowSpacing),
            )
        }
    }
}

@Composable
private fun SwipeableTaskRow(
    model: TaskRowModel,
    shape: Shape,
    onToggle: (fromSwipe: Boolean) -> Unit,
    onDelete: () -> Unit,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val state = rememberSwipeToDismissBoxState(positionalThreshold = { width -> width * SwipeThreshold })

    SwipeToDismissBox(
        state = state,
        modifier = modifier.clip(shape),
        backgroundContent = {
            SwipeBackground(direction = state.dismissDirection, isCompleted = model.isCompleted, isShared = model.shared != null)
        },
        onDismiss = { direction ->
            when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    onToggle(true)
                    scope.launch { state.reset() }
                }
                SwipeToDismissBoxValue.EndToStart -> onDelete()
                SwipeToDismissBoxValue.Settled -> Unit
            }
        },
    ) {
        BonchListRow(
            shape = shape,
            onClick = onOpen,
            onLongClick = onLongPress,
            onLongClickLabel = stringResource(R.string.tasks_row_actions),
            contentPadding = PaddingValues(0.dp),
        ) {
            TaskRowContent(model = model, onToggle = { onToggle(false) })
        }
    }
}

@Composable
private fun SwipeBackground(direction: SwipeToDismissBoxValue, isCompleted: Boolean, isShared: Boolean) {
    val accents = LocalAccentPalette.current
    val (container, content, icon, alignment) = when (direction) {
        SwipeToDismissBoxValue.StartToEnd -> SwipeLook(
            accents.green.container,
            accents.green.onContainer,
            if (isCompleted) Icons.Default.Refresh else Icons.Default.Check,
            Alignment.CenterStart,
        )
        SwipeToDismissBoxValue.EndToStart -> SwipeLook(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            if (isShared) BonchIcons.VisibilityOff else Icons.Default.Delete,
            Alignment.CenterEnd,
        )
        SwipeToDismissBoxValue.Settled -> return
    }
    Box(
        modifier = Modifier.fillMaxSize().background(container).padding(horizontal = 24.dp),
        contentAlignment = alignment,
    ) {
        Icon(icon, contentDescription = null, tint = content)
    }
}

private data class SwipeLook(
    val container: Color,
    val content: Color,
    val icon: ImageVector,
    val alignment: Alignment,
)

@Composable
private fun TaskActionsSheet(
    clientId: String,
    viewModel: TasksViewModel,
    onOpenTask: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val task = viewModel.task(clientId) ?: run {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val resources = LocalContext.current.resources
    val tonight = remember { viewModel.tonight() }
    val tomorrow = remember { viewModel.tomorrow() }
    val next = remember(clientId) { viewModel.nextLessonFor(clientId) }

    if (task.isShared) {
        SharedTaskActionsSheet(task.clientId, task.title, task.isCompleted, viewModel, onOpenTask, onDismiss)
        return
    }

    val actions = buildList {
        add(
            BonchAction(
                icon = if (task.isCompleted) Icons.Default.Refresh else Icons.Default.Check,
                label = stringResource(if (task.isCompleted) R.string.tasks_action_uncomplete else R.string.tasks_action_complete),
                onClick = {
                    viewModel.onToggle(clientId)
                    onDismiss()
                },
            ),
        )
        add(
            BonchAction(Icons.Default.Edit, stringResource(R.string.tasks_action_edit)) {
                onDismiss()
                onOpenTask(clientId)
            },
        )
        if (tonight != null) {
            add(
                BonchAction(BonchIcons.Bedtime, stringResource(R.string.tasks_action_due_tonight)) {
                    viewModel.onSetDue(clientId, TaskDue.Moment(tonight))
                    onDismiss()
                },
            )
        }
        add(
            BonchAction(Icons.Default.DateRange, stringResource(R.string.tasks_action_due_tomorrow)) {
                viewModel.onSetDue(clientId, TaskDue.Day(tomorrow))
                onDismiss()
            },
        )
        if (next != null) {
            add(
                BonchAction(
                    icon = BonchIcons.Schedule,
                    label = stringResource(R.string.tasks_action_due_next_lesson),
                    detail = resources.getString(R.string.tasks_lesson_day_time, TaskText.date(next.day), next.timeStart),
                ) {
                    viewModel.onSetDue(clientId, TaskDue.OnLesson(next))
                    onDismiss()
                },
            )
        }
        if (task.due != TaskDue.None) {
            add(
                BonchAction(Icons.Default.Clear, stringResource(R.string.tasks_action_due_none)) {
                    viewModel.onSetDue(clientId, TaskDue.None)
                    onDismiss()
                },
            )
        }
        add(
            BonchAction(Icons.Default.Delete, stringResource(R.string.tasks_action_delete), isDestructive = true) {
                viewModel.onDelete(clientId)
                onDismiss()
            },
        )
    }

    BonchActionSheet(actions = actions, onDismiss = onDismiss, title = task.title)
}

@Composable
private fun SharedTaskActionsSheet(
    clientId: String,
    title: String,
    isCompleted: Boolean,
    viewModel: TasksViewModel,
    onOpenTask: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val actions = listOf(
        BonchAction(
            icon = if (isCompleted) Icons.Default.Refresh else Icons.Default.Check,
            label = stringResource(if (isCompleted) R.string.tasks_action_uncomplete else R.string.tasks_action_complete),
            onClick = {
                viewModel.onToggle(clientId)
                onDismiss()
            },
        ),
        BonchAction(BonchIcons.Description, stringResource(R.string.tasks_action_open)) {
            onDismiss()
            onOpenTask(clientId)
        },
        BonchAction(BonchIcons.VisibilityOff, stringResource(R.string.tasks_action_hide), isDestructive = true) {
            viewModel.onDelete(clientId)
            onDismiss()
        },
    )
    BonchActionSheet(actions = actions, onDismiss = onDismiss, title = title)
}

@Composable
private fun TaskViewSheet(
    uiState: TasksUiState,
    viewModel: TasksViewModel,
    onDeleteCompleted: () -> Unit,
    onDismiss: () -> Unit,
) {
    BonchModalSheet(onDismissRequest = onDismiss) {
        BonchSheetColumn(title = stringResource(R.string.tasks_view_options)) {
            BonchChoiceSection(
                options = TaskListOptions.Grouping.entries,
                selected = uiState.options.grouping,
                header = stringResource(R.string.tasks_view_grouping),
                label = { grouping ->
                    stringResource(
                        when (grouping) {
                            TaskListOptions.Grouping.BY_DUE -> R.string.tasks_grouping_by_due
                            TaskListOptions.Grouping.BY_SUBJECT -> R.string.tasks_grouping_by_subject
                        },
                    )
                },
                onSelect = viewModel::onGrouping,
            )
            Spacer(Modifier.height(16.dp))
            BonchListSection {
                BonchSwitchRow(
                    shape = BonchListDefaults.rowShape(0, 2),
                    checked = uiState.options.showsCompleted,
                    onCheckedChange = { viewModel.onShowsCompleted(it) },
                ) { BonchRowText(title = stringResource(R.string.tasks_show_completed)) }
                BonchSwitchRow(
                    shape = BonchListDefaults.rowShape(1, 2),
                    checked = uiState.options.onlyLessonTasks,
                    onCheckedChange = { viewModel.onOnlyLessons(it) },
                ) { BonchRowText(title = stringResource(R.string.tasks_only_lessons)) }
            }
            if (uiState.completedCount > 0) {
                Spacer(Modifier.height(16.dp))
                BonchActionRow(
                    action = BonchAction(
                        icon = Icons.Default.Delete,
                        label = stringResource(R.string.tasks_delete_completed),
                        isDestructive = true,
                        onClick = onDeleteCompleted,
                    ),
                    shape = BonchListDefaults.RowShape,
                )
            }
        }
    }
}

@Composable
private fun TasksEvents(viewModel: TasksViewModel, snackbarHostState: SnackbarHostState) {
    val resources = LocalContext.current.resources
    LaunchedEffect(viewModel) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                is TasksEvent.Deleted -> {
                    val message = if (event.tasks.size == 1) {
                        resources.getString(if (event.tasks[0].isShared) R.string.tasks_hidden else R.string.tasks_deleted)
                    } else {
                        resources.getQuantityString(R.plurals.tasks_deleted_many, event.tasks.size, event.tasks.size)
                    }
                    val result = snackbarHostState.showSnackbar(
                        message = message,
                        actionLabel = resources.getString(R.string.tasks_undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.onUndoDelete(event.tasks)
                }

                is TasksEvent.Completed -> {
                    val result = snackbarHostState.showSnackbar(
                        message = resources.getString(R.string.tasks_completed_snackbar),
                        actionLabel = resources.getString(R.string.tasks_undo),
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.onUndoComplete(event.clientId)
                }

                TasksEvent.RefreshFailed -> snackbarHostState.showSnackbar(resources.getString(R.string.tasks_refresh_failed))
                is TasksEvent.Message -> snackbarHostState.showSnackbar(event.text)
            }
        }
    }
}

private const val SwipeThreshold = 0.35f
