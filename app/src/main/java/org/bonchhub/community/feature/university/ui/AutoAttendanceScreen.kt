package org.bonchhub.community.feature.university.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSwitchRow
import org.bonchhub.community.core.designsystem.component.SectionPage
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.university.domain.AutomarkSubject
import org.bonchhub.community.feature.university.domain.SubjectSelection
import org.bonchhub.community.feature.university.ui.components.SubjectTypesSheet

@Composable
fun AutoAttendanceRoute(
    onBack: () -> Unit,
    viewModel: AutoAttendanceViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val networkMessage = stringResource(R.string.state_save_failed_network)
    val unknownMessage = stringResource(R.string.state_save_failed_unknown)

    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                is AutoAttendanceEvent.SaveFailed -> snackbarHostState.showSnackbar(
                    when (event.error) {
                        LoadError.NETWORK -> networkMessage
                        else -> unknownMessage
                    },
                )
            }
        }
    }

    AutoAttendanceScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
        onAutomarkChanged = viewModel::onAutomarkChanged,
        onSelectionChanged = viewModel::onSelectionChanged,
        onClearSelection = viewModel::onClearSelection,
    )
}

@Composable
fun AutoAttendanceScreen(
    uiState: AutoAttendanceUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onAutomarkChanged: (Boolean) -> Unit,
    onSelectionChanged: (String, SubjectSelection) -> Unit,
    onClearSelection: () -> Unit,
) {
    val haptics = LocalHaptics.current

    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val editedSubject = uiState.content?.subjects?.firstOrNull { it.name == editing }

    SectionPage(
        title = stringResource(R.string.auto_attendance_title),
        onBack = onBack,
        content = uiState.content,
        status = uiState.status,
        onRefresh = onRefresh,
        onRetry = onRetry,
        snackbarHostState = snackbarHostState,
        emptyIcon = BonchIcons.EventAvailable,
        emptyTitle = stringResource(R.string.university_empty_title),
        emptyBody = stringResource(R.string.auto_attendance_empty_body),
    ) { content ->
        item(key = "attendance") {
            BonchListSection(footer = stringResource(R.string.university_automark_footer)) {
                AutomarkRow(
                    isEnabled = content.automark.isEnabled,
                    onCheckedChange = { enabled ->
                        haptics.toggle(enabled)
                        onAutomarkChanged(enabled)
                    },
                    shape = BonchListDefaults.rowShape(index = 0, count = 1),
                )
            }
        }

        item(key = "subjects") {
            AnimatedVisibility(
                visible = content.automark.isEnabled,
                enter = fadeIn(BonchMotion.Effects) + expandVertically(BonchMotion.Expand),
                exit = fadeOut(BonchMotion.Effects) + shrinkVertically(BonchMotion.Expand),
            ) {
                SubjectsSection(
                    subjects = content.subjects,
                    hasFailed = uiState.subjectsFailed,
                    hasSelection = content.automark.rules.isNotEmpty(),
                    onOpenSubject = { subject -> editing = subject.name },
                    onClearSelection = {
                        haptics.tick()
                        onClearSelection()
                    },
                )
            }
        }
    }

    if (editedSubject != null) {
        SubjectTypesSheet(
            subject = editedSubject,
            onSelectionChange = { onSelectionChanged(editedSubject.name, it) },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun SubjectsSection(
    subjects: List<AutomarkSubject>,
    hasFailed: Boolean,
    hasSelection: Boolean,
    onOpenSubject: (AutomarkSubject) -> Unit,
    onClearSelection: () -> Unit,
) {
    if (subjects.isEmpty()) {
        BonchListSection(header = stringResource(R.string.university_section_subjects)) {
            BonchListRow(shape = BonchListDefaults.RowShape) {
                BonchRowText(
                    title = stringResource(
                        if (hasFailed) R.string.university_subjects_failed_title
                        else R.string.university_subjects_empty_title,
                    ),
                    subtitle = stringResource(
                        if (hasFailed) R.string.university_subjects_failed_body
                        else R.string.university_subjects_empty_body,
                    ),
                )
            }
        }
        return
    }

    BonchListSection(
        header = stringResource(R.string.university_section_subjects),
        footer = stringResource(R.string.university_subjects_footer),
    ) {
        val rows = subjects.size + if (hasSelection) 1 else 0

        subjects.forEachIndexed { index, subject ->
            SubjectRow(
                subject = subject,
                shape = BonchListDefaults.rowShape(index = index, count = rows),
                onClick = { onOpenSubject(subject) },
            )
        }

        if (hasSelection) {
            ClearSelectionRow(
                shape = BonchListDefaults.rowShape(index = rows - 1, count = rows),
                onClick = onClearSelection,
            )
        }
    }
}

@Composable
private fun SubjectRow(
    subject: AutomarkSubject,
    shape: Shape,
    onClick: () -> Unit,
) {
    val selection = subject.selection
    val summary = when {
        selection.everyLesson -> stringResource(R.string.university_all_lessons)
        selection.types.isNotEmpty() ->
            subject.types.filter { it in selection.types }.joinToString(", ")

        else -> null
    }

    BonchListRow(shape = shape, onClick = onClick) {
        BonchRowText(title = subject.name, subtitle = summary)
        if (!selection.isEmpty) {
            Spacer(Modifier.width(12.dp))
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun ClearSelectionRow(shape: Shape, onClick: () -> Unit) {
    val accent = LocalAccentPalette.current.blue

    BonchListRow(shape = shape, onClick = onClick) {
        BonchRowIcon(
            icon = Icons.Default.Refresh,
            container = accent.container,
            tint = accent.onContainer,
        )
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = stringResource(R.string.university_reset),
            subtitle = stringResource(R.string.university_reset_subtitle),
            titleColor = MaterialTheme.colorScheme.primary,
            titleMaxLines = 1,
        )
    }
}

@Composable
private fun AutomarkRow(
    isEnabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    shape: Shape,
) {
    val accent = LocalAccentPalette.current.green

    BonchSwitchRow(shape = shape, checked = isEnabled, onCheckedChange = onCheckedChange) {
        BonchRowIcon(
            icon = Icons.Default.CheckCircle,
            container = accent.container,
            tint = accent.onContainer,
        )
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = stringResource(R.string.auto_attendance_switch),
            subtitle = stringResource(R.string.university_automark_subtitle),
            titleMaxLines = 1,
        )
    }
}
