package org.bonchhub.community.feature.tasks.ui

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.input.then
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionRow
import org.bonchhub.community.core.designsystem.component.BonchChoiceSection
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchDateSheet
import org.bonchhub.community.core.designsystem.component.BonchTimeSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.BonchSwitchRow
import org.bonchhub.community.core.designsystem.component.BonchTextField
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.groupboard.ui.GroupAttachmentsEditor
import org.bonchhub.community.feature.groupboard.ui.GroupBoardText
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import org.bonchhub.community.feature.tasks.domain.TaskLimits
import org.bonchhub.community.feature.tasks.domain.TaskReminder
import org.bonchhub.community.feature.tasks.ui.components.TaskLessonPickerSheet
import org.bonchhub.community.feature.tasks.ui.components.TaskLessonSummary
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun TaskEditorRoute(
    onClose: () -> Unit,
    onEditPost: (Long) -> Unit = {},
    onShareWithGroup: (String) -> Unit = {},
    onOpenDay: ((LocalDate) -> Unit)? = null,
    viewModel: TaskEditorViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    if (!uiState.isCreating && !uiState.isReady) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
        return
    }
    if (uiState.original?.isShared == true) {
        SharedTaskScreen(onClose = onClose, onEditPost = onEditPost, onOpenDay = onOpenDay)
        return
    }
    TaskEditorScreen(uiState = uiState, viewModel = viewModel, onClose = onClose, onShareWithGroup = onShareWithGroup)
}

private enum class EditorOverlay { DUE_DATE, DUE_TIME, LESSON, REMINDER, REMINDER_DATE, REMINDER_TIME, DELETE, DISCARD, GROUP_SUBGROUP }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskEditorScreen(
    uiState: TaskEditorUiState,
    viewModel: TaskEditorViewModel,
    onClose: () -> Unit,
    onShareWithGroup: (String) -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val failedText = stringResource(R.string.group_board_failed_action)
    LaunchedEffect(viewModel) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                TaskEditorEvent.Closed -> onClose()
                is TaskEditorEvent.PublishFailed -> event.text?.let { snackbarHostState.showSnackbar(it.ifEmpty { failedText }) }
            }
        }
    }
    var overlay by rememberSaveable { mutableStateOf<EditorOverlay?>(null) }
    val context = LocalContext.current
    val title = rememberTextFieldState()
    val notes = rememberTextFieldState()
    var seeded by rememberSaveable { mutableStateOf(false) }
    val titleFocus = remember { FocusRequester() }

    LaunchedEffect(uiState.isReady) {
        if (uiState.isReady && !seeded) {
            title.setTextAndPlaceCursorAtEnd(uiState.draft.title)
            notes.setTextAndPlaceCursorAtEnd(uiState.draft.notes)
            seeded = true
            if (uiState.isCreating) runCatching { titleFocus.requestFocus() }
        }
    }
    LaunchedEffect(title, seeded) { if (seeded) snapshotFlow { title.text.toString() }.collect(viewModel::onTitle) }
    LaunchedEffect(notes, seeded) { if (seeded) snapshotFlow { notes.text.toString() }.collect(viewModel::onNotes) }

    var permitted by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permitted = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    val askPermission = {
        if (!permitted) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val close = {
        if (uiState.hasChanges && !uiState.isMissing) overlay = EditorOverlay.DISCARD else onClose()
    }
    BackHandler(enabled = uiState.hasChanges && !uiState.isMissing) { overlay = EditorOverlay.DISCARD }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (uiState.isCreating) R.string.tasks_editor_new else R.string.tasks_editor_edit))
                },
                navigationIcon = {
                    IconButton(onClick = close) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.tasks_editor_close))
                    }
                },
                actions = {
                    if (uiState.isPublishing) {
                        CircularProgressIndicator(modifier = Modifier.padding(end = 20.dp).size(24.dp), strokeWidth = 2.5.dp)
                    } else {
                        TextButton(
                            onClick = {
                                val publishing = uiState.publishesToGroup
                                viewModel.onSave()
                                if (!publishing) onClose()
                            },
                            enabled = uiState.canSave,
                            modifier = Modifier.padding(end = 4.dp),
                        ) {
                            Text(
                                stringResource(
                                    when {
                                        uiState.publishesToGroup && uiState.isGroupStaff -> R.string.group_board_editor_publish
                                        uiState.publishesToGroup -> R.string.group_board_editor_propose
                                        uiState.isCreating -> R.string.tasks_editor_add
                                        else -> R.string.tasks_editor_done
                                    },
                                ),
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            if (uiState.isMissing) {
                MessageState(
                    icon = Icons.Default.Info,
                    title = stringResource(R.string.tasks_editor_missing_title),
                    body = stringResource(R.string.tasks_editor_missing_body),
                    modifier = Modifier.fillMaxWidth().padding(top = 96.dp),
                )
                return@CenteredContent
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 32.dp),
            ) {
                BonchListSection(modifier = Modifier.padding(top = 8.dp)) {
                    BonchTextField(
                        state = title,
                        placeholder = stringResource(R.string.tasks_editor_title_hint),
                        shape = BonchListDefaults.rowShape(0, 2),
                        inputTransformation = InputTransformation.maxLength(TaskLimits.TITLE_MAX_LENGTH)
                            .then(SingleLine),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Next,
                        ),
                        modifier = Modifier.focusRequester(titleFocus),
                    )
                    BonchTextField(
                        state = notes,
                        placeholder = stringResource(R.string.tasks_editor_notes_hint),
                        shape = BonchListDefaults.rowShape(1, 2),
                        inputTransformation = InputTransformation.maxLength(TaskLimits.NOTES_MAX_LENGTH),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        minHeight = 96.dp,
                    )
                }

                DueSection(uiState = uiState, viewModel = viewModel, onOpen = { overlay = it })

                if (uiState.isCreating && uiState.canShareWithGroup) {
                    GroupShareSection(uiState = uiState, viewModel = viewModel, onOpenSubgroup = { overlay = EditorOverlay.GROUP_SUBGROUP })
                }

                ReminderSection(
                    uiState = uiState,
                    permitted = permitted,
                    onOpen = { overlay = it },
                    onFixPermission = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()),
                        )
                    },
                )

                if (uiState.canOfferToGroup) {
                    Spacer(Modifier.height(24.dp))
                    BonchActionRow(
                        action = BonchAction(
                            icon = BonchIcons.GroupAdd,
                            label = stringResource(
                                if (uiState.isGroupStaff) R.string.group_board_share_action_staff else R.string.group_board_share_action_member,
                            ),
                            onClick = { uiState.original?.let { onShareWithGroup(it.clientId) } },
                        ),
                        shape = BonchListDefaults.RowShape,
                    )
                }

                if (!uiState.isCreating) {
                    Spacer(Modifier.height(24.dp))
                    BonchListSection {
                        BonchSwitchRow(
                            shape = BonchListDefaults.RowShape,
                            checked = uiState.draft.isCompleted,
                            onCheckedChange = viewModel::onCompleted,
                        ) { BonchRowText(title = stringResource(R.string.tasks_editor_completed)) }
                    }
                    Spacer(Modifier.height(24.dp))
                    BonchActionRow(
                        action = BonchAction(
                            icon = Icons.Default.Delete,
                            label = stringResource(R.string.tasks_editor_delete),
                            isDestructive = true,
                            onClick = { overlay = EditorOverlay.DELETE },
                        ),
                        shape = BonchListDefaults.RowShape,
                    )
                }
            }
        }
    }

    val draft = uiState.draft
    when (overlay) {
        EditorOverlay.DUE_DATE -> BonchDateSheet(
            title = stringResource(R.string.tasks_editor_due),
            initial = draft.date,
            onPick = viewModel::onDate,
            onDismiss = { overlay = null },
        )

        EditorOverlay.DUE_TIME -> BonchTimeSheet(
            title = stringResource(R.string.tasks_editor_time),
            initial = draft.time,
            onPick = viewModel::onTime,
            onDismiss = { overlay = null },
        )

        EditorOverlay.LESSON -> TaskLessonPickerSheet(
            lessons = uiState.upcoming,
            selected = draft.lesson,
            onPick = {
                viewModel.onLesson(it)
                overlay = null
            },
            onDismiss = { overlay = null },
        )

        EditorOverlay.REMINDER -> ReminderSheet(
            draft = draft,
            onPick = { choice ->
                viewModel.onReminder(choice)
                overlay = null
                if (choice != ReminderChoice.NONE) askPermission()
            },
            onDismiss = { overlay = null },
        )

        EditorOverlay.REMINDER_DATE -> BonchDateSheet(
            title = stringResource(R.string.tasks_reminder),
            initial = draft.customReminder.toLocalDate(),
            earliest = uiState.now.atZone(UniversityZone).toLocalDate(),
            onPick = { viewModel.onCustomReminder(draft.customReminder.with(it)) },
            onDismiss = { overlay = null },
        )

        EditorOverlay.REMINDER_TIME -> BonchTimeSheet(
            title = stringResource(R.string.tasks_reminder),
            initial = draft.customReminder.toLocalTime(),
            onPick = { viewModel.onCustomReminder(draft.customReminder.with(it)) },
            onDismiss = { overlay = null },
        )

        EditorOverlay.GROUP_SUBGROUP -> BonchModalSheet(onDismissRequest = { overlay = null }) {
            val resources = LocalContext.current.resources
            BonchSheetColumn(title = stringResource(R.string.group_board_composer_audience)) {
                BonchChoiceSection(
                    options = listOf(0, 1, 2, 3, 4),
                    selected = uiState.groupSubgroup,
                    label = { GroupBoardText.audienceChoice(resources, it) },
                    onSelect = {
                        viewModel.onGroupSubgroup(it)
                        overlay = null
                    },
                )
            }
        }

        EditorOverlay.DELETE -> BonchConfirmSheet(
            icon = Icons.Default.Delete,
            title = stringResource(R.string.tasks_editor_delete_confirm),
            body = stringResource(R.string.tasks_editor_delete_body),
            confirmLabel = stringResource(R.string.tasks_action_delete),
            isDestructive = true,
            onConfirm = {
                overlay = null
                viewModel.onDelete()
                onClose()
            },
            onDismiss = { overlay = null },
        )

        EditorOverlay.DISCARD -> BonchConfirmSheet(
            icon = Icons.Default.Close,
            title = stringResource(R.string.tasks_editor_discard_title),
            confirmLabel = stringResource(R.string.tasks_editor_discard),
            isDestructive = true,
            onConfirm = {
                overlay = null
                onClose()
            },
            onDismiss = { overlay = null },
        )

        null -> Unit
    }
}

@Composable
private fun DueSection(
    uiState: TaskEditorUiState,
    viewModel: TaskEditorViewModel,
    onOpen: (EditorOverlay) -> Unit,
) {
    val draft = uiState.draft
    val footer = when {
        draft.dueKind != DueKind.LESSON -> null
        draft.lesson?.state == TaskLessonLink.State.MOVED -> stringResource(R.string.tasks_editor_lesson_moved_footer)
        draft.lesson?.state == TaskLessonLink.State.CANCELLED -> stringResource(R.string.tasks_editor_lesson_cancelled_footer)
        draft.lesson != null -> stringResource(R.string.tasks_editor_lesson_footer)
        !uiState.hasGroup -> stringResource(R.string.tasks_editor_no_group)
        uiState.upcoming.isEmpty() -> stringResource(R.string.tasks_editor_no_lessons)
        else -> null
    }

    BonchListSection(header = stringResource(R.string.tasks_editor_due), footer = footer) {
        val rows = buildList<@Composable (Shape) -> Unit> {
            add { shape -> DueKindRow(draft.dueKind, viewModel::onDueKind, shape) }
            when (draft.dueKind) {
                DueKind.NONE -> Unit
                DueKind.LESSON -> {
                    val lesson = draft.lesson
                    if (lesson != null) {
                        add { shape ->
                            BonchListRow(shape = shape, onClick = { onOpen(EditorOverlay.LESSON) }) {
                                TaskLessonSummary(lesson = lesson, showsDay = true, modifier = Modifier.weight(1f))
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.tasks_editor_change_lesson),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (!uiState.publishesToGroup) add { shape ->
                            BonchSwitchRow(shape = shape, checked = draft.carryOver, onCheckedChange = viewModel::onCarryOver) {
                                RowGlyph(BonchIcons.CarryOver)
                                BonchRowText(
                                    title = stringResource(R.string.tasks_editor_carry_over),
                                    subtitle = stringResource(R.string.tasks_editor_carry_over_hint),
                                )
                            }
                        }
                    } else if (uiState.hasGroup && uiState.upcoming.isNotEmpty()) {
                        add { shape ->
                            BonchListRow(shape = shape, onClick = { onOpen(EditorOverlay.LESSON) }) {
                                BonchRowText(
                                    title = stringResource(R.string.tasks_editor_pick_lesson),
                                    titleColor = MaterialTheme.colorScheme.primary,
                                )
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        uiState.suggestions.forEach { candidate ->
                            add { shape ->
                                BonchListRow(shape = shape, onClick = { viewModel.onLesson(candidate) }) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(16.dp))
                                    TaskLessonSummary(lesson = candidate, showsDay = true, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                DueKind.DATE -> {
                    add { shape ->
                        ValueRow(
                            icon = Icons.Default.DateRange,
                            title = stringResource(R.string.tasks_editor_date),
                            value = TaskText.date(draft.date, showsYear = draft.date.year != uiState.now.atZone(UniversityZone).year),
                            shape = shape,
                            onClick = { onOpen(EditorOverlay.DUE_DATE) },
                        )
                    }
                    add { shape ->
                        BonchSwitchRow(shape = shape, checked = draft.hasTime, onCheckedChange = viewModel::onHasTime) {
                            RowGlyph(BonchIcons.Schedule)
                            BonchRowText(title = stringResource(R.string.tasks_editor_has_time))
                        }
                    }
                    if (draft.hasTime) {
                        add { shape ->
                            ValueRow(
                                icon = null,
                                title = stringResource(R.string.tasks_editor_time),
                                value = draft.time.format(TimeFormat),
                                shape = shape,
                                onClick = { onOpen(EditorOverlay.DUE_TIME) },
                            )
                        }
                    }
                }
            }
        }
        rows.forEachIndexed { index, row -> row(BonchListDefaults.rowShape(index, rows.size)) }
    }
}

@Composable
private fun DueKindRow(selected: DueKind, onSelect: (DueKind) -> Unit, shape: Shape) {
    BonchListRow(shape = shape, contentPadding = PaddingValues(12.dp)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            DueKind.entries.forEachIndexed { index, kind ->
                SegmentedButton(
                    selected = kind == selected,
                    onClick = { if (kind != selected) onSelect(kind) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = DueKind.entries.size),
                    icon = {},
                    label = {
                        Text(
                            text = stringResource(
                                when (kind) {
                                    DueKind.NONE -> R.string.tasks_editor_due_none
                                    DueKind.LESSON -> R.string.tasks_editor_due_lesson
                                    DueKind.DATE -> R.string.tasks_editor_due_date
                                },
                            ),
                            maxLines = 1,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun GroupShareSection(uiState: TaskEditorUiState, viewModel: TaskEditorViewModel, onOpenSubgroup: () -> Unit) {
    val resources = LocalContext.current.resources
    val haptics = LocalHaptics.current
    val staff = uiState.isGroupStaff
    val rows = if (uiState.sharesWithGroup) 2 else 1
    Spacer(Modifier.height(24.dp))
    BonchListSection(
        footer = when {
            !uiState.sharesWithGroup -> null
            staff -> uiState.groupOverview?.let {
                GroupBoardText.audience(resources, it.memberCount, uiState.groupSubgroup)
            }
            else -> stringResource(R.string.group_board_share_footer_member)
        },
    ) {
        BonchSwitchRow(
            shape = BonchListDefaults.rowShape(0, rows),
            checked = uiState.sharesWithGroup,
            onCheckedChange = {
                haptics.toggle(it)
                viewModel.onSharesWithGroup(it)
            },
        ) {
            BonchRowText(
                title = stringResource(if (staff) R.string.group_board_share_toggle_staff else R.string.group_board_share_toggle_member),
            )
        }
        if (uiState.sharesWithGroup) {
            ValueRow(
                icon = BonchIcons.Group,
                title = stringResource(R.string.group_board_composer_audience),
                value = GroupBoardText.audienceChoice(resources, uiState.groupSubgroup),
                shape = BonchListDefaults.rowShape(1, rows),
                onClick = onOpenSubgroup,
            )
        }
    }
    AnimatedVisibility(
        visible = uiState.sharesWithGroup,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        Column {
            Spacer(Modifier.height(16.dp))
            GroupAttachmentsEditor(
                items = uiState.groupUploads,
                onAddPhotos = viewModel.groupUploads::addPhotos,
                onAddFiles = viewModel.groupUploads::addFiles,
                onRemove = viewModel.groupUploads::remove,
            )
            if (!staff && uiState.existingHomework.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                BonchListSection(items = uiState.existingHomework, header = stringResource(R.string.group_board_composer_existing)) { post, shape ->
                    BonchListRow(shape = shape) { BonchRowText(title = post.title, subtitle = post.body) }
                }
            }
        }
    }
}

@Composable
private fun ReminderSection(
    uiState: TaskEditorUiState,
    permitted: Boolean,
    onOpen: (EditorOverlay) -> Unit,
    onFixPermission: () -> Unit,
) {
    val resources = LocalContext.current.resources
    val draft = uiState.draft
    val reminder = draft.taskReminder
    val isLesson = draft.dueKind == DueKind.LESSON
    val hasReminder = reminder != TaskReminder.None

    BonchListSection(header = stringResource(R.string.tasks_reminder_section)) {
        val custom = draft.reminder == ReminderChoice.CUSTOM
        val count = if (custom) 3 else 1
        ValueRow(
            icon = BonchIcons.NotificationsActive,
            title = stringResource(R.string.tasks_reminder),
            value = TaskText.reminder(resources, reminder, isLesson),
            shape = BonchListDefaults.rowShape(0, count),
            onClick = { onOpen(EditorOverlay.REMINDER) },
        )
        if (custom) {
            val moment = draft.customReminder
            ValueRow(
                icon = Icons.Default.DateRange,
                title = stringResource(R.string.tasks_editor_date),
                value = TaskText.date(moment.toLocalDate(), showsYear = moment.year != uiState.now.atZone(UniversityZone).year),
                shape = BonchListDefaults.rowShape(1, count),
                onClick = { onOpen(EditorOverlay.REMINDER_DATE) },
            )
            ValueRow(
                icon = BonchIcons.Schedule,
                title = stringResource(R.string.tasks_editor_time),
                value = moment.toLocalTime().format(TimeFormat),
                shape = BonchListDefaults.rowShape(2, count),
                onClick = { onOpen(EditorOverlay.REMINDER_TIME) },
            )
        }
    }

    AnimatedVisibility(
        visible = hasReminder && (!permitted || uiState.reminderIsPast),
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        Column {
            if (!permitted) {
                BonchSectionFooter(stringResource(R.string.tasks_reminder_permission))
                TextButton(onClick = onFixPermission, modifier = Modifier.padding(start = 4.dp)) {
                    Text(stringResource(R.string.tasks_reminder_permission_settings))
                }
            } else {
                BonchSectionFooter(stringResource(R.string.tasks_reminder_past))
            }
        }
    }
}

@Composable
internal fun ValueRow(
    icon: ImageVector?,
    title: String,
    value: String,
    shape: Shape,
    onClick: () -> Unit,
) {
    BonchListRow(shape = shape, onClick = onClick) {
        RowGlyph(icon)
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun RowGlyph(icon: ImageVector?) {
    if (icon != null) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
    } else {
        Spacer(Modifier.size(24.dp))
    }
    Spacer(Modifier.width(16.dp))
}

@Composable
internal fun ReminderSheet(draft: TaskDraft, onPick: (ReminderChoice) -> Unit, onDismiss: () -> Unit) {
    val resources = LocalContext.current.resources
    val isLesson = draft.dueKind == DueKind.LESSON
    val effective = draft.reminder.takeIf { it in draft.reminderChoices } ?: ReminderChoice.NONE
    BonchModalSheet(onDismissRequest = onDismiss) {
        BonchSheetColumn(title = stringResource(R.string.tasks_reminder)) {
            BonchChoiceSection(
                options = draft.reminderChoices,
                selected = effective,
                label = { choice ->
                    TaskText.reminder(
                        resources,
                        when (choice) {
                            ReminderChoice.NONE -> TaskReminder.None
                            ReminderChoice.HOUR_BEFORE -> TaskReminder.HourBefore
                            ReminderChoice.MORNING -> TaskReminder.Morning
                            ReminderChoice.EVENING_BEFORE -> TaskReminder.EveningBefore
                            ReminderChoice.CUSTOM -> TaskReminder.At(Instant.EPOCH)
                        },
                        isLesson,
                    )
                },
                onSelect = onPick,
            )
        }
    }
}

private val SingleLine = InputTransformation {
    val text = asCharSequence()
    val index = text.indexOfFirst { it == '\n' }
    if (index >= 0) replace(0, length, text.toString().replace('\n', ' '))
}

internal val TimeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
