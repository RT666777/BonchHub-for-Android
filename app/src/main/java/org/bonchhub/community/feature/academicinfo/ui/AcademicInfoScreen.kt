package org.bonchhub.community.feature.academicinfo.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSwitchRow
import org.bonchhub.community.core.designsystem.component.SectionPage
import org.bonchhub.community.core.designsystem.component.SectionSkeleton
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.formatUpdatedAt
import org.bonchhub.community.feature.academicinfo.domain.AcademicField
import org.bonchhub.community.feature.academicinfo.domain.AcademicInfo
import org.bonchhub.community.feature.users.ui.components.accent
import org.bonchhub.community.feature.users.ui.components.icon
import org.bonchhub.community.feature.users.ui.components.titleRes

@Composable
fun AcademicInfoRoute(
    onBack: () -> Unit,
    viewModel: AcademicInfoViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val networkMessage = stringResource(R.string.state_save_failed_network)
    val unknownMessage = stringResource(R.string.state_save_failed_unknown)

    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                is AcademicInfoEvent.SaveFailed -> snackbarHostState.showSnackbar(
                    if (event.error == LoadError.NETWORK) networkMessage else unknownMessage,
                )
            }
        }
    }

    AcademicInfoScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
        onVisibilityChanged = viewModel::onVisibilityChanged,
    )
}

@Composable
fun AcademicInfoScreen(
    uiState: AcademicInfoUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onVisibilityChanged: (AcademicField, Boolean) -> Unit,
) {
    val haptics = LocalHaptics.current

    SectionPage(
        title = stringResource(R.string.academic_title),
        onBack = onBack,
        content = uiState.info,
        status = uiState.status,
        onRefresh = onRefresh,
        onRetry = onRetry,
        snackbarHostState = snackbarHostState,
        emptyIcon = BonchIcons.School,
        emptyTitle = stringResource(R.string.academic_empty_title),
        emptyBody = stringResource(R.string.academic_empty_body),
        skeleton = { SectionSkeleton(rows = AcademicField.entries.size) },
    ) { info ->
        item(key = "fields") {
            BonchListSection(
                items = AcademicField.entries,
                header = stringResource(R.string.academic_section_header),
                footer = footerOf(info),
            ) { field, shape ->
                val value = info.values[field]
                val accent = field.accent()
                BonchSwitchRow(
                    shape = shape,
                    checked = info.isVisible(field),
                    enabled = value != null,
                    onCheckedChange = { visible ->
                        haptics.toggle(visible)
                        onVisibilityChanged(field, visible)
                    },
                ) {
                    BonchRowIcon(
                        icon = field.icon(),
                        container = accent.container,
                        tint = accent.onContainer,
                        enabled = value != null,
                    )
                    Spacer(Modifier.width(14.dp))
                    BonchRowText(
                        title = stringResource(field.titleRes),
                        subtitle = value ?: stringResource(
                            if (info.syncedAt == null) R.string.academic_pending else R.string.academic_missing,
                        ),
                        subtitleColor = if (value != null) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                        titleMaxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun footerOf(info: AcademicInfo): String {
    val explanation = stringResource(R.string.academic_footer)
    val synced = info.syncedAt ?: return explanation
    return explanation + "\n\n" + stringResource(R.string.academic_synced, formatUpdatedAt(synced))
}
