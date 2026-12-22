package org.bonchhub.community.feature.groupboard.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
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
import org.bonchhub.community.core.designsystem.component.rememberSheetCloser
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.component.BonchTextField
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.groupboard.domain.GroupBoardLimits
import org.bonchhub.community.feature.groupboard.domain.GroupPostKind
import org.bonchhub.community.feature.feed.ui.feedRelativeText
import org.bonchhub.community.feature.schedule.ui.components.colors
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import org.bonchhub.community.feature.tasks.domain.lessonTypeOfWire
import org.bonchhub.community.feature.tasks.ui.TaskText
import org.bonchhub.community.feature.tasks.ui.TimeFormat
import org.bonchhub.community.feature.tasks.ui.ValueRow
import org.bonchhub.community.feature.tasks.ui.components.TaskLessonPickerSheet
import org.bonchhub.community.feature.tasks.ui.components.TaskLessonSummary

private enum class ComposerOverlay { LESSON, AUDIENCE, EXPIRY_DATE, EXPIRY_TIME, REJECT, DISCARD }

@Composable
fun GroupComposerRoute(
    onClose: () -> Unit,
    onDone: (notice: Int) -> Unit = { onClose() },
    viewModel: GroupComposerViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    GroupComposerScreen(uiState, viewModel, onClose, onDone)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupComposerScreen(
    uiState: GroupComposerUiState,
    viewModel: GroupComposerViewModel,
    onClose: () -> Unit,
    onDone: (Int) -> Unit,
) {
    var overlay by rememberSaveable { mutableStateOf<ComposerOverlay?>(null) }
    val title = rememberTextFieldState()
    val body = rememberTextFieldState()
    var seeded by rememberSaveable { mutableStateOf(false) }
    val titleFocus = remember { FocusRequester() }
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = LocalHaptics.current
    val resources = LocalContext.current.resources
    val failed = stringResource(R.string.group_board_failed_action)

    LaunchedEffect(uiState.isReady) {
        if (uiState.isReady && !seeded) {
            title.setTextAndPlaceCursorAtEnd(uiState.title)
            body.setTextAndPlaceCursorAtEnd(uiState.body)
            seeded = true
            if (uiState.mode == ComposerMode.CREATE && uiState.title.isEmpty()) runCatching { titleFocus.requestFocus() }
        }
    }
    LaunchedEffect(title, seeded) { if (seeded) snapshotFlow { title.text.toString() }.collect(viewModel::onTitle) }
    LaunchedEffect(body, seeded) { if (seeded) snapshotFlow { body.text.toString() }.collect(viewModel::onBody) }
    LaunchedEffect(viewModel) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                is ComposerEvent.Done -> {
                    haptics.confirm()
                    onDone(event.notice)
                }
                is ComposerEvent.Failed -> event.text?.let { snackbarHostState.showSnackbar(it.ifEmpty { failed }) }
            }
        }
    }

    val close = { if (uiState.hasChanges && !uiState.isMissing && !uiState.isSending) overlay = ComposerOverlay.DISCARD else onClose() }
    BackHandler(enabled = uiState.hasChanges && !uiState.isMissing) { overlay = ComposerOverlay.DISCARD }

    val barTitle = when (uiState.mode) {
        ComposerMode.CREATE -> when {
            uiState.isProposal -> R.string.group_board_composer_proposal
            uiState.kind == GroupPostKind.ANNOUNCEMENT -> R.string.group_board_composer_announcement
            else -> R.string.group_board_composer_homework
        }
        ComposerMode.EDIT -> if (uiState.kind == GroupPostKind.ANNOUNCEMENT) R.string.group_board_composer_announcement else R.string.group_board_composer_homework
        ComposerMode.RESOLVE -> R.string.group_board_composer_resolve
    }
    val verb = when (uiState.mode) {
        ComposerMode.CREATE -> if (uiState.isProposal) R.string.group_board_propose else R.string.group_board_publish
        ComposerMode.EDIT -> R.string.group_board_composer_save
        ComposerMode.RESOLVE -> R.string.group_board_publish
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(barTitle)) },
                navigationIcon = {
                    IconButton(onClick = close) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.group_board_composer_close))
                    }
                },
                actions = {
                    AnimatedContent(
                        targetState = uiState.isSending,
                        transitionSpec = {
                            (fadeIn(BonchMotion.Effects) + scaleIn(initialScale = 0.85f)) togetherWith
                                (fadeOut(BonchMotion.Effects) + scaleOut(targetScale = 0.85f)) using
                                SizeTransform(clip = false) { _, _ -> BonchMotion.Expand }
                        },
                        contentAlignment = Alignment.CenterEnd,
                        label = "composer-send",
                    ) { sending ->
                        if (sending) {
                            CircularProgressIndicator(modifier = Modifier.padding(end = 20.dp).size(24.dp), strokeWidth = 2.5.dp)
                        } else {
                            TextButton(onClick = viewModel::onSend, enabled = uiState.canSend, modifier = Modifier.padding(end = 4.dp)) {
                                Text(stringResource(verb))
                            }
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
                    title = stringResource(R.string.group_board_post_gone_title),
                    body = stringResource(R.string.group_board_post_gone_body),
                    modifier = Modifier.fillMaxWidth().padding(top = 96.dp),
                )
                return@CenteredContent
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = uiState.mode == ComposerMode.CREATE || seeded,
                enter = fadeIn(BonchMotion.Effects),
                exit = fadeOut(BonchMotion.Effects),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 32.dp),
                ) {
                    uiState.proposer?.takeIf { uiState.mode == ComposerMode.RESOLVE }?.let { proposer ->
                        GroupAuthorHeader(
                            name = proposer.name,
                            caption = listOfNotNull(
                                stringResource(R.string.group_board_composer_proposes),
                                uiState.original?.let { feedRelativeText(it.createdAt, uiState.now) },
                            ).joinToString(stringResource(R.string.group_board_meta_separator)),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        )
                    }

                    BonchListSection(modifier = Modifier.padding(top = 8.dp)) {
                        BonchTextField(
                            state = title,
                            placeholder = stringResource(
                                if (uiState.kind == GroupPostKind.ANNOUNCEMENT) R.string.group_board_composer_title_announcement else R.string.group_board_composer_title_homework,
                            ),
                            shape = BonchListDefaults.rowShape(0, 2),
                            inputTransformation = InputTransformation.maxLength(GroupBoardLimits.TITLE_MAX_LENGTH),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            floatingLabel = true,
                            modifier = Modifier.focusRequester(titleFocus),
                        )
                        BonchTextField(
                            state = body,
                            placeholder = stringResource(R.string.group_board_composer_body),
                            shape = BonchListDefaults.rowShape(1, 2),
                            inputTransformation = InputTransformation.maxLength(GroupBoardLimits.BODY_MAX_LENGTH),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            minHeight = 96.dp,
                        )
                    }

                    if (uiState.kind == GroupPostKind.HOMEWORK) {
                        SectionGap()
                        BonchListSection(
                            header = stringResource(R.string.group_board_composer_lesson),
                            footer = if (uiState.lessons.isEmpty() && uiState.lesson == null) stringResource(R.string.group_board_composer_no_lessons) else null,
                        ) {
                            LessonPickRow(uiState.lesson, BonchListDefaults.RowShape, onClick = { overlay = ComposerOverlay.LESSON })
                        }
                        ExistingHomework(uiState)
                    } else {
                        SectionGap()
                        BonchListSection {
                            BonchSwitchRow(
                                shape = BonchListDefaults.RowShape,
                                checked = uiState.isImportant,
                                onCheckedChange = {
                                    haptics.toggle(it)
                                    viewModel.onImportant(it)
                                },
                            ) {
                                SwitchText(
                                    title = stringResource(R.string.group_board_composer_important),
                                    subtitle = stringResource(
                                        if (uiState.isImportant) R.string.group_board_composer_important_on else R.string.group_board_composer_important_off,
                                    ),
                                )
                            }
                        }
                    }

                    SectionGap()
                    BonchListSection(
                        footer = when {
                            uiState.isProposal -> stringResource(R.string.group_board_composer_proposal_footer)
                            else -> uiState.overview?.let { GroupBoardText.audience(resources, it.memberCount, uiState.subgroup) }
                        },
                    ) {
                        ValueRow(
                            icon = BonchIcons.Group,
                            title = stringResource(R.string.group_board_composer_audience),
                            value = GroupBoardText.audienceChoice(resources, uiState.subgroup),
                            shape = BonchListDefaults.RowShape,
                            onClick = { overlay = ComposerOverlay.AUDIENCE },
                        )
                    }

                    SectionGap()
                    GroupAttachmentsEditor(
                        items = uiState.uploads,
                        onAddPhotos = viewModel.uploads::addPhotos,
                        onAddFiles = viewModel.uploads::addFiles,
                        onRemove = viewModel.uploads::remove,
                    )
                    AnimatedVisibility(visible = uiState.isUploading) {
                        BonchSectionFooter(stringResource(R.string.group_board_composer_uploading))
                    }

                    if (uiState.kind == GroupPostKind.ANNOUNCEMENT) {
                        AnnouncementExtras(uiState, viewModel, onOpen = { overlay = it })
                    }

                    if (uiState.mode == ComposerMode.RESOLVE) {
                        SectionGap()
                        BonchActionRow(
                            action = BonchAction(
                                icon = Icons.Default.Close,
                                label = stringResource(R.string.group_board_composer_reject),
                                isDestructive = true,
                                enabled = !uiState.isSending,
                                onClick = { overlay = ComposerOverlay.REJECT },
                            ),
                            shape = BonchListDefaults.RowShape,
                        )
                    }
                }
            }
        }
    }

    when (overlay) {
        ComposerOverlay.LESSON -> TaskLessonPickerSheet(
            lessons = uiState.lessons,
            selected = uiState.lesson,
            onPick = {
                viewModel.onLesson(it)
                overlay = null
            },
            onDismiss = { overlay = null },
        )

        ComposerOverlay.AUDIENCE -> BonchModalSheet(onDismissRequest = { overlay = null }) {
            val closer = rememberSheetCloser()
            BonchSheetColumn(title = stringResource(R.string.group_board_composer_audience)) {
                BonchChoiceSection(
                    options = listOf(0) + (1..GroupBoardLimits.MAX_SUBGROUP).toList(),
                    selected = uiState.subgroup,
                    label = { GroupBoardText.audienceChoice(resources, it) },
                    onSelect = {
                        haptics.tick()
                        viewModel.onSubgroup(it)
                        closer.closeThen { overlay = null }
                    },
                )
            }
        }

        ComposerOverlay.EXPIRY_DATE -> BonchDateSheet(
            title = stringResource(R.string.group_board_composer_expiry_header),
            initial = uiState.expiresAt.toLocalDate(),
            earliest = uiState.now.atZone(UniversityZone).toLocalDate(),
            onPick = { viewModel.onExpiry(uiState.expiresAt.with(it)) },
            onDismiss = { overlay = null },
        )

        ComposerOverlay.EXPIRY_TIME -> BonchTimeSheet(
            title = stringResource(R.string.group_board_composer_expiry_header),
            initial = uiState.expiresAt.toLocalTime(),
            onPick = { viewModel.onExpiry(uiState.expiresAt.with(it)) },
            onDismiss = { overlay = null },
        )

        ComposerOverlay.REJECT -> BonchConfirmSheet(
            icon = Icons.Default.Close,
            title = stringResource(R.string.group_board_reject_confirm),
            body = uiState.proposer?.name?.let { stringResource(R.string.group_board_reject_body, it) }
                ?: stringResource(R.string.group_board_reject_body_anonymous),
            confirmLabel = stringResource(R.string.group_board_reject),
            isDestructive = true,
            onConfirm = {
                overlay = null
                viewModel.onReject()
            },
            onDismiss = { overlay = null },
        )

        ComposerOverlay.DISCARD -> BonchConfirmSheet(
            icon = Icons.Default.Close,
            title = stringResource(R.string.group_board_composer_discard),
            body = stringResource(R.string.group_board_composer_discard_body),
            confirmLabel = stringResource(R.string.group_board_composer_discard_confirm),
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
private fun SectionGap() = Spacer(Modifier.height(24.dp))

@Composable
private fun LessonPickRow(lesson: TaskLessonLink?, shape: Shape, onClick: () -> Unit, modifier: Modifier = Modifier) {
    BonchListRow(shape = shape, onClick = onClick, modifier = modifier) {
        AnimatedContent(
            targetState = lesson,
            transitionSpec = {
                (fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects))
                    .using(SizeTransform(clip = false) { _, _ -> BonchMotion.Expand })
            },
            modifier = Modifier.weight(1f),
            label = "composer-lesson",
        ) { shown ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                LessonPickContent(shown)
            }
        }
    }
}

@Composable
private fun RowScope.LessonPickContent(lesson: TaskLessonLink?) {
    Icon(
        Icons.Default.DateRange,
        contentDescription = null,
        tint = lesson?.let { lessonTypeOfWire(it.type).colors().accent } ?: MaterialTheme.colorScheme.primary,
        modifier = Modifier.align(if (lesson != null) Alignment.Top else Alignment.CenterVertically).size(24.dp),
    )
    Spacer(Modifier.width(16.dp))
    if (lesson != null) {
        TaskLessonSummary(lesson = lesson, showsDay = true, modifier = Modifier.weight(1f))
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = stringResource(R.string.group_board_composer_change_lesson),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        BonchRowText(
            title = stringResource(R.string.group_board_composer_choose_lesson),
            titleColor = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun RowScope.SwitchText(title: String, subtitle: String) {
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        AnimatedContent(
            targetState = subtitle,
            transitionSpec = {
                (fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects))
                    .using(SizeTransform(clip = false) { _, _ -> BonchMotion.Expand })
            },
            label = "switch-subtitle",
        ) { line ->
            Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ExistingHomework(uiState: GroupComposerUiState) {
    AnimatedVisibility(visible = uiState.showsExisting && uiState.existing.isNotEmpty()) {
        Column {
            SectionGap()
            BonchListSection(
                items = uiState.existing,
                header = stringResource(R.string.group_board_composer_existing),
                footer = stringResource(
                    if (uiState.mode == ComposerMode.RESOLVE) R.string.group_board_composer_existing_resolve else R.string.group_board_composer_existing_propose,
                ),
            ) { post, shape ->
                BonchListRow(shape = shape) {
                    Icon(BonchIcons.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(16.dp))
                    BonchRowText(title = post.title, subtitle = post.body)
                }
            }
        }
    }
}

@Composable
private fun AnnouncementExtras(
    uiState: GroupComposerUiState,
    viewModel: GroupComposerViewModel,
    onOpen: (ComposerOverlay) -> Unit,
) {
    val haptics = LocalHaptics.current
    SectionGap()
    val lessonRows = if (uiState.bindsLesson) 2 else 1
    BonchListSection(
        header = stringResource(R.string.group_board_composer_lesson),
        footer = stringResource(R.string.group_board_composer_bind_lesson_footer),
    ) {
        Column {
            BonchSwitchRow(
                shape = BonchListDefaults.animatedRowShape(0, lessonRows),
                checked = uiState.bindsLesson,
                onCheckedChange = {
                    haptics.toggle(it)
                    viewModel.onBindsLesson(it)
                },
            ) { BonchRowText(title = stringResource(R.string.group_board_composer_bind_lesson)) }
            AnimatedVisibility(
                visible = uiState.bindsLesson,
                enter = expandVertically(BonchMotion.Expand) + fadeIn(BonchMotion.Effects),
                exit = shrinkVertically(BonchMotion.Expand) + fadeOut(BonchMotion.Effects),
            ) {
                LessonPickRow(
                    uiState.lesson,
                    BonchListDefaults.rowShape(1, 2),
                    onClick = { onOpen(ComposerOverlay.LESSON) },
                    modifier = Modifier.padding(top = BonchListDefaults.RowSpacing),
                )
            }
        }
    }

    SectionGap()
    val moment = uiState.expiresAt
    BonchListSection(
        header = stringResource(R.string.group_board_composer_expiry_header),
        footer = stringResource(
            if (uiState.expiryRevives) R.string.group_board_composer_expiry_revives else R.string.group_board_composer_expiry_footer,
        ),
    ) {
        ValueRow(
            icon = Icons.Default.DateRange,
            title = stringResource(R.string.group_board_composer_expiry_date),
            value = TaskText.date(moment.toLocalDate()),
            shape = BonchListDefaults.rowShape(0, 2),
            onClick = { onOpen(ComposerOverlay.EXPIRY_DATE) },
        )
        ValueRow(
            icon = BonchIcons.Schedule,
            title = stringResource(R.string.group_board_composer_expiry_time),
            value = moment.toLocalTime().format(TimeFormat),
            shape = BonchListDefaults.rowShape(1, 2),
            onClick = { onOpen(ComposerOverlay.EXPIRY_TIME) },
        )
    }
}
