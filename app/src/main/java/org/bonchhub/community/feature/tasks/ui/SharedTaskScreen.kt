package org.bonchhub.community.feature.tasks.ui

import org.bonchhub.community.core.designsystem.component.bonchSheetPaneTransform
import org.bonchhub.community.core.designsystem.component.rememberBonchSheetHandle
import kotlinx.coroutines.flow.MutableStateFlow
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.R
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.StrikethroughText
import org.bonchhub.community.core.designsystem.component.BonchActionRow
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchDateSheet
import org.bonchhub.community.core.designsystem.component.BonchTimeSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.BonchTextField
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.feed.ui.feedRelativeText
import org.bonchhub.community.feature.groupboard.data.GroupBoardReports
import org.bonchhub.community.feature.groupboard.data.GroupBoardRepository
import org.bonchhub.community.feature.groupboard.domain.GroupBoardState
import org.bonchhub.community.feature.groupboard.domain.GroupPost
import org.bonchhub.community.feature.groupboard.ui.GroupAttachmentsView
import org.bonchhub.community.feature.groupboard.ui.GroupAuthorHeader
import org.bonchhub.community.feature.groupboard.ui.GroupBoardText
import org.bonchhub.community.feature.groupboard.ui.attempt
import org.bonchhub.community.feature.groupboard.ui.failureText
import org.bonchhub.community.feature.tasks.data.TasksRepository
import org.bonchhub.community.feature.tasks.data.TasksSnapshot
import org.bonchhub.community.feature.tasks.domain.TaskItem
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import org.bonchhub.community.feature.tasks.domain.TaskReminder
import org.bonchhub.community.feature.tasks.ui.components.TaskLessonSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject

@Immutable
data class SharedTaskUiState(
    val reference: String = "",
    val task: TaskItem? = null,
    val post: GroupPost? = null,
    val isLoaded: Boolean = false,
    val now: Instant = Instant.EPOCH,
)

@HiltViewModel
class SharedTaskViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val tasks: TasksRepository,
    private val board: GroupBoardRepository,
    private val reports: GroupBoardReports,
    private val clock: AppClock,
    @param:ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val reference = MutableStateFlow(savedStateHandle.get<String>("reference").orEmpty())

    val uiState: StateFlow<SharedTaskUiState> = combine(reference, tasks.observe(), board.observe(), ::stateOf)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), peek(reference.value))

    fun open(reference: String) {
        this.reference.value = reference
    }

    fun peek(reference: String): SharedTaskUiState =
        tasks.peek()?.let { stateOf(reference, it, board.peek()) } ?: SharedTaskUiState(reference = reference)

    private fun stateOf(reference: String, snapshot: TasksSnapshot?, state: GroupBoardState?): SharedTaskUiState {
        val task = snapshot?.tasks?.firstOrNull { it.clientId == reference || it.serverId?.toString() == reference }
        return SharedTaskUiState(
            reference = reference,
            task = task,
            post = task?.shared?.postId?.let { state?.posts?.get(it) },
            isLoaded = snapshot?.isLoaded == true,
            now = clock.instant(),
        )
    }

    private fun current(): SharedTaskUiState =
        uiState.value.takeIf { it.reference == reference.value } ?: peek(reference.value)

    fun onToggle() {
        val task = current().task ?: return
        appScope.launch { tasks.setCompleted(task.clientId, !task.isCompleted) }
    }

    fun onReminder(reminder: TaskReminder) {
        val task = current().task ?: return
        appScope.launch { tasks.update(task.clientId) { it.copy(reminder = reminder) } }
    }

    fun onHide() {
        val task = current().task ?: return
        appScope.launch { tasks.delete(task.clientId) }
    }

    suspend fun deleteForAll(): Throwable? {
        val postId = current().task?.shared?.postId ?: return null
        return appScope.async { attempt { board.delete(postId) } }.await()
    }

    suspend fun report(subject: String, description: String): Throwable? {
        val state = current()
        val task = state.task ?: return null
        val shared = task.shared ?: return null
        return appScope.async {
            attempt {
                reports.report(subject, description, shared.postId, shared.groupId, task.title, task.notes, state.post?.author?.userId)
            }
        }.await()
    }
}

private enum class SharedOverlay { REMINDER, REMINDER_DATE, REMINDER_TIME, HIDE, DELETE, REPORT }

private fun SharedTaskUiState.phase(): SharedPhase = when {
    task?.shared != null -> SharedPhase.TASK
    isLoaded -> SharedPhase.MISSING
    else -> SharedPhase.LOADING
}

@Composable
fun SharedTaskSheet(
    reference: String,
    onDismiss: () -> Unit,
    onEditPost: (Long) -> Unit,
    onMessage: (String) -> Unit,
    onOpenDay: ((LocalDate) -> Unit)? = null,
    viewModel: SharedTaskViewModel = hiltViewModel(key = "shared-task-sheet"),
) {
    LaunchedEffect(reference) { viewModel.open(reference) }
    val flowing by viewModel.uiState.collectAsStateWithLifecycle()
    val seed = remember(reference) { viewModel.peek(reference) }
    val uiState = flowing.takeIf { it.reference == reference } ?: seed
    var overlay by rememberSaveable { mutableStateOf<SharedOverlay?>(null) }
    val handle = rememberBonchSheetHandle(halfOpen = true)
    val scope = rememberCoroutineScope()
    val leave: (() -> Unit) -> Unit = { next ->
        scope.launch {
            handle.close()
            onDismiss()
            next()
        }
    }

    BonchModalSheet(onDismissRequest = onDismiss, handle = handle) {
        AnimatedContent(
            targetState = uiState.phase(),
            transitionSpec = { bonchSheetPaneTransform() },
            label = "shared-task-sheet",
        ) { shown ->
            when (shown) {
                SharedPhase.LOADING -> Spacer(Modifier.fillMaxWidth().height(240.dp))
                SharedPhase.MISSING -> MessageState(
                    icon = Icons.Default.Info,
                    title = stringResource(R.string.group_board_missing_title),
                    body = stringResource(R.string.group_board_missing_body),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                )
                SharedPhase.TASK -> SharedTaskBody(
                    uiState = uiState,
                    viewModel = viewModel,
                    onOverlay = { overlay = it },
                    onEditPost = { postId -> leave { onEditPost(postId) } },
                    onOpenDay = onOpenDay?.let { open -> { day: LocalDate -> leave { open(day) } } },
                    onMessage = onMessage,
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                )
            }
        }
    }

    SharedTaskOverlays(
        overlay = overlay,
        onOverlay = { overlay = it },
        uiState = uiState,
        viewModel = viewModel,
        onClose = { leave {} },
        onMessage = onMessage,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SharedTaskScreen(
    onClose: () -> Unit,
    onEditPost: (Long) -> Unit,
    onOpenDay: ((LocalDate) -> Unit)? = null,
    viewModel: SharedTaskViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var overlay by rememberSaveable { mutableStateOf<SharedOverlay?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val onMessage: (String) -> Unit = { text -> scope.launch { snackbarHostState.showSnackbar(text) } }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.group_board_shared_title)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        AnimatedContent(
            targetState = uiState.phase(),
            transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
            modifier = Modifier.padding(padding),
            label = "shared-task-phase",
        ) { shown ->
            CenteredContent {
                when (shown) {
                    SharedPhase.LOADING -> Unit
                    SharedPhase.MISSING -> MessageState(
                        icon = Icons.Default.Info,
                        title = stringResource(R.string.group_board_missing_title),
                        body = stringResource(R.string.group_board_missing_body),
                        modifier = Modifier.fillMaxWidth().padding(top = 96.dp),
                    )
                    SharedPhase.TASK -> SharedTaskBody(
                        uiState = uiState,
                        viewModel = viewModel,
                        onOverlay = { overlay = it },
                        onEditPost = onEditPost,
                        onOpenDay = onOpenDay,
                        onMessage = onMessage,
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    )
                }
            }
        }
    }

    SharedTaskOverlays(
        overlay = overlay,
        onOverlay = { overlay = it },
        uiState = uiState,
        viewModel = viewModel,
        onClose = onClose,
        onMessage = onMessage,
    )
}

@Composable
private fun SharedTaskBody(
    uiState: SharedTaskUiState,
    viewModel: SharedTaskViewModel,
    onOverlay: (SharedOverlay) -> Unit,
    onEditPost: (Long) -> Unit,
    onOpenDay: ((LocalDate) -> Unit)?,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val task = uiState.task ?: return
    val shared = task.shared ?: return
    val post = uiState.post
    val haptics = LocalHaptics.current
    val resources = LocalContext.current.resources
    Column(modifier = modifier.padding(horizontal = 12.dp).padding(bottom = 32.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val isMine = post?.isMine == true
            val name = when {
                isMine -> stringResource(R.string.group_board_me)
                else -> post?.author?.name ?: shared.authorName ?: GroupBoardText.role(resources, shared.authorRole)
            }
            val role = GroupBoardText.role(resources, post?.author?.role ?: shared.authorRole)
            GroupAuthorHeader(
                name = name,
                avatarName = post?.author?.name ?: shared.authorName ?: name,
                caption = post?.let { role + stringResource(R.string.group_board_meta_separator) + feedRelativeText(it.createdAt, uiState.now) } ?: role,
            )
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StrikethroughText(
                        text = task.title,
                        struck = task.isCompleted,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        struckColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    task.notes?.takeIf(String::isNotBlank)?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                }
            }
            shared.subgroup?.let { subgroup ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(BonchIcons.Group, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.group_board_subgroup_line, subgroup),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            CompletionButton(isCompleted = task.isCompleted) {
                if (!task.isCompleted) haptics.confirm() else haptics.tick()
                viewModel.onToggle()
            }
        }

        val attachments = post?.attachments ?: shared.attachments
        if (attachments.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            BonchSectionHeader(stringResource(R.string.group_board_attachments))
            GroupAttachmentsView(attachments = attachments, onMessage = onMessage)
        }

        task.lesson?.let { lesson -> LessonCard(lesson, onOpen = onOpenDay?.let { open -> { open(lesson.day) } }) }

        Spacer(Modifier.height(8.dp))
        BonchListSection(header = stringResource(R.string.group_board_shared_reminder)) {
            val isCustom = task.reminder is TaskReminder.At
            val rows = if (isCustom) 3 else 1
            ValueRow(
                icon = BonchIcons.NotificationsActive,
                title = stringResource(R.string.tasks_reminder),
                value = TaskText.reminder(resources, task.reminder, isLesson = task.lesson != null),
                shape = BonchListDefaults.rowShape(0, rows),
                onClick = { onOverlay(SharedOverlay.REMINDER) },
            )
            (task.reminder as? TaskReminder.At)?.let { reminder ->
                val local = reminder.at.atZone(UniversityZone).toLocalDateTime()
                ValueRow(
                    icon = Icons.Default.DateRange,
                    title = stringResource(R.string.tasks_editor_date),
                    value = TaskText.date(local.toLocalDate()),
                    shape = BonchListDefaults.rowShape(1, rows),
                    onClick = { onOverlay(SharedOverlay.REMINDER_DATE) },
                )
                ValueRow(
                    icon = BonchIcons.Schedule,
                    title = stringResource(R.string.tasks_editor_time),
                    value = local.toLocalTime().format(TimeFormat),
                    shape = BonchListDefaults.rowShape(2, rows),
                    onClick = { onOverlay(SharedOverlay.REMINDER_TIME) },
                )
            }
        }

        val actions = buildList {
            if (shared.canEdit && post != null) {
                add(BonchAction(Icons.Default.Edit, resources.getString(R.string.group_board_edit_for_all)) { onEditPost(post.id) })
            }
            if (post?.isMine != true) {
                add(BonchAction(BonchIcons.VisibilityOff, resources.getString(R.string.group_board_hide)) { onOverlay(SharedOverlay.HIDE) })
            }
            if (!shared.canEdit) {
                add(BonchAction(BonchIcons.Flag, resources.getString(R.string.group_board_report)) { onOverlay(SharedOverlay.REPORT) })
            }
            if (post?.canDelete == true) {
                add(
                    BonchAction(Icons.Default.Delete, resources.getString(R.string.group_board_delete_for_all), isDestructive = true) {
                        onOverlay(SharedOverlay.DELETE)
                    },
                )
            }
        }
        if (actions.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            BonchListSection(items = actions) { action, shape -> BonchActionRow(action = action, shape = shape) }
        }
    }
}

@Composable
private fun SharedTaskOverlays(
    overlay: SharedOverlay?,
    onOverlay: (SharedOverlay?) -> Unit,
    uiState: SharedTaskUiState,
    viewModel: SharedTaskViewModel,
    onClose: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val task = uiState.task ?: return
    if (task.shared == null) return
    val scope = rememberCoroutineScope()
    val haptics = LocalHaptics.current
    val context = LocalContext.current
    val resources = context.resources
    val failed = stringResource(R.string.group_board_failed_action)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val askPermission = {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    val reminderMoment = (task.reminder as? TaskReminder.At)?.at?.atZone(UniversityZone)?.toLocalDateTime()
        ?: uiState.now.atZone(UniversityZone).toLocalDateTime().plusHours(1).truncatedTo(ChronoUnit.MINUTES)
    when (overlay) {
        SharedOverlay.REMINDER -> ReminderSheet(
            draft = TaskDraft(
                dueKind = if (task.lesson != null) DueKind.LESSON else DueKind.NONE,
                lesson = task.lesson,
                date = uiState.now.atZone(UniversityZone).toLocalDate(),
                customReminder = reminderMoment,
                reminder = when (task.reminder) {
                    TaskReminder.None -> ReminderChoice.NONE
                    TaskReminder.HourBefore -> ReminderChoice.HOUR_BEFORE
                    TaskReminder.Morning -> ReminderChoice.MORNING
                    TaskReminder.EveningBefore -> ReminderChoice.EVENING_BEFORE
                    is TaskReminder.At -> ReminderChoice.CUSTOM
                },
            ),
            onPick = { choice ->
                onOverlay(null)
                val reminder = when (choice) {
                    ReminderChoice.NONE -> TaskReminder.None
                    ReminderChoice.HOUR_BEFORE -> TaskReminder.HourBefore
                    ReminderChoice.MORNING -> TaskReminder.Morning
                    ReminderChoice.EVENING_BEFORE -> TaskReminder.EveningBefore
                    ReminderChoice.CUSTOM -> TaskReminder.At(reminderMoment.atZone(UniversityZone).toInstant())
                }
                haptics.tick()
                viewModel.onReminder(reminder)
                if (reminder != TaskReminder.None) askPermission()
            },
            onDismiss = { onOverlay(null) },
        )

        SharedOverlay.REMINDER_DATE -> BonchDateSheet(
            title = stringResource(R.string.tasks_reminder),
            initial = reminderMoment.toLocalDate(),
            earliest = uiState.now.atZone(UniversityZone).toLocalDate(),
            onPick = { viewModel.onReminder(TaskReminder.At(reminderMoment.with(it).atZone(UniversityZone).toInstant())) },
            onDismiss = { onOverlay(null) },
        )

        SharedOverlay.REMINDER_TIME -> BonchTimeSheet(
            title = stringResource(R.string.tasks_reminder),
            initial = reminderMoment.toLocalTime(),
            onPick = { viewModel.onReminder(TaskReminder.At(reminderMoment.with(it).atZone(UniversityZone).toInstant())) },
            onDismiss = { onOverlay(null) },
        )

        SharedOverlay.HIDE -> BonchConfirmSheet(
            icon = BonchIcons.VisibilityOff,
            title = stringResource(R.string.group_board_hide_confirm),
            body = stringResource(R.string.group_board_hide_body),
            confirmLabel = stringResource(R.string.group_board_hide),
            isDestructive = true,
            onConfirm = {
                onOverlay(null)
                haptics.confirm()
                viewModel.onHide()
                onClose()
            },
            onDismiss = { onOverlay(null) },
        )

        SharedOverlay.DELETE -> BonchConfirmSheet(
            icon = Icons.Default.Delete,
            title = stringResource(R.string.group_board_delete_confirm),
            body = stringResource(R.string.group_board_delete_body),
            confirmLabel = stringResource(R.string.group_board_delete_for_all),
            isDestructive = true,
            onConfirm = {
                onOverlay(null)
                scope.launch {
                    val failure = viewModel.deleteForAll()
                    if (failure == null) {
                        haptics.confirm()
                        onClose()
                    } else {
                        failureText(failure, failed)?.let(onMessage)
                    }
                }
            },
            onDismiss = { onOverlay(null) },
        )

        SharedOverlay.REPORT -> ReportSheet(
            onSend = { text ->
                onOverlay(null)
                scope.launch {
                    val failure = viewModel.report(resources.getString(R.string.group_board_report_subject_homework), text)
                    val message = if (failure == null) resources.getString(R.string.group_board_report_sent) else failureText(failure, failed)
                    message?.let(onMessage)
                }
            },
            onDismiss = { onOverlay(null) },
        )

        null -> Unit
    }
}

@Composable
private fun LessonCard(lesson: TaskLessonLink, onOpen: (() -> Unit)?) {
    Spacer(Modifier.height(8.dp))
    BonchSectionHeader(stringResource(R.string.group_board_shared_lesson))
    BonchListRow(shape = BonchListDefaults.RowShape, onClick = onOpen) {
        TaskLessonSummary(lesson = lesson, showsDay = true, modifier = Modifier.weight(1f))
        if (onOpen != null) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.group_board_open_day),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    when (lesson.state) {
        TaskLessonLink.State.MOVED -> BonchSectionFooter(stringResource(R.string.group_board_shared_moved))
        TaskLessonLink.State.CANCELLED -> Text(
            stringResource(R.string.group_board_shared_cancelled),
            style = MaterialTheme.typography.bodySmall,
            color = LocalAccentPalette.current.orange.accent,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        )
        TaskLessonLink.State.OK -> Unit
    }
}

@Composable
private fun CompletionButton(isCompleted: Boolean, onClick: () -> Unit) {
    val green = LocalAccentPalette.current.green
    val container by animateColorAsState(
        if (isCompleted) green.container else MaterialTheme.colorScheme.primary,
        BonchMotion.EffectsColor,
        label = "completion-container",
    )
    val content by animateColorAsState(
        if (isCompleted) green.onContainer else MaterialTheme.colorScheme.onPrimary,
        BonchMotion.EffectsColor,
        label = "completion-content",
    )
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
    ) {
        AnimatedContent(
            targetState = isCompleted,
            transitionSpec = { (fadeIn(BonchMotion.Effects) + scaleIn(initialScale = 0.85f)) togetherWith fadeOut(BonchMotion.Effects) },
            label = "completion",
        ) { done ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (done) Icons.Default.CheckCircle else BonchIcons.RadioUnchecked,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(if (done) R.string.group_board_shared_completed else R.string.group_board_shared_complete),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun ReportSheet(onSend: (String) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTextFieldState()
    val canSend by remember { derivedStateOf { state.text.isNotBlank() } }
    BonchModalSheet(onDismissRequest = onDismiss) {
        BonchSheetColumn(title = stringResource(R.string.group_board_report_title)) {
            BonchTextField(state = state, placeholder = stringResource(R.string.group_board_report_hint), minHeight = 120.dp)
            BonchSectionFooter(stringResource(R.string.group_board_report_footer))
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { onSend(state.text.toString().trim()) },
                enabled = canSend,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            ) { Text(stringResource(R.string.group_board_report_send)) }
        }
    }
}

private enum class SharedPhase { LOADING, MISSING, TASK }
