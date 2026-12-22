package org.bonchhub.community.feature.cabinet.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchBadge
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.SectionPage
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.lkdirect.LkCertificates
import org.bonchhub.community.core.lkdirect.LkElective
import org.bonchhub.community.core.lkdirect.LkElectives
import org.bonchhub.community.core.lkdirect.LkServiceAccess
import org.bonchhub.community.core.lkdirect.LkSurvey
import org.bonchhub.community.core.lkdirect.LkSurveyEntry
import org.bonchhub.community.core.ui.copyPlainText
import org.bonchhub.community.core.ui.openUrl
import org.bonchhub.community.feature.cabinet.domain.CABINET_URL
import org.bonchhub.community.feature.cabinet.domain.ElectivesPhase
import org.bonchhub.community.feature.cabinet.domain.pending
import kotlinx.coroutines.launch

@Composable
private fun <T : Any> CabinetPage(
    title: String,
    icon: ImageVector,
    emptyTitle: String,
    uiState: CabinetUiState<T>,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    isEmpty: (T) -> Boolean,
    snackbarHostState: SnackbarHostState? = null,
    body: LazyListScope.(T) -> Unit,
) {
    if (uiState.needsPassword && uiState.content == null) {
        SectionPage(
            title = title,
            onBack = onBack,
            content = Unit,
            status = uiState.status.copy(isLoading = false),
            onRefresh = onRefresh,
            onRetry = onRetry,
            emptyIcon = BonchIcons.Lock,
            emptyTitle = stringResource(R.string.cabinet_needs_password_title),
            emptyBody = stringResource(R.string.cabinet_needs_password_body),
            isEmpty = { true },
        ) {}
        return
    }
    SectionPage(
        title = title,
        onBack = onBack,
        content = uiState.content,
        status = uiState.status,
        onRefresh = onRefresh,
        onRetry = onRetry,
        emptyIcon = icon,
        emptyTitle = emptyTitle,
        isEmpty = isEmpty,
        snackbarHostState = snackbarHostState,
        body = body,
    )
}

@Composable
private fun StatusCard(
    icon: ImageVector,
    accent: AccentColors,
    title: String,
    body: String,
    progress: Float? = null,
    showsCabinetButton: Boolean = false,
) {
    val context = LocalContext.current
    BonchListRow(
        shape = BonchListDefaults.RowShape,
        modifier = Modifier.padding(top = 12.dp),
        containerColor = accent.container,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = icon, contentDescription = null, tint = accent.onContainer, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = accent.onContainer)
            }
            if (body.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(text = body, style = MaterialTheme.typography.bodyMedium, color = accent.onContainer)
            }
            if (progress != null) {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = accent.accent,
                    trackColor = accent.onContainer.copy(alpha = 0.15f),
                )
            }
            if (showsCabinetButton) {
                Spacer(Modifier.height(12.dp))
                Button(onClick = { context.openUrl(CABINET_URL) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.cabinet_open))
                }
            }
        }
    }
}

@Composable
fun ElectivesRoute(onBack: () -> Unit, viewModel: ElectivesViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    CabinetPage(
        title = stringResource(R.string.menu_electives),
        icon = BonchIcons.TouchApp,
        emptyTitle = stringResource(R.string.electives_empty_title),
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
        isEmpty = { it.blocks.isEmpty() && it.terms.isEmpty() && it.notice.isEmpty() },
    ) { electives ->
        item(key = "status") { ElectivesStatus(electives, viewModel.phaseOf(electives)) }
        if (electives.terms.size > 1) {
            item(key = "terms") { TermChips(electives, viewModel::onTermSelected) }
        }
        electives.blocks.forEachIndexed { index, block ->
            item(key = "block-$index") {
                BonchListSection(
                    items = block.electives,
                    header = block.title.ifEmpty { null },
                    footer = stringResource(R.string.electives_priority_footer)
                        .takeIf { index == electives.blocks.lastIndex },
                ) { elective, shape -> ElectiveRow(elective, shape) }
            }
        }
    }
}

@Composable
private fun ElectivesStatus(electives: LkElectives, phase: ElectivesPhase) {
    val palette = LocalAccentPalette.current
    val quiet = AccentColors(
        accent = MaterialTheme.colorScheme.onSurfaceVariant,
        container = MaterialTheme.colorScheme.surfaceContainerHigh,
        onContainer = MaterialTheme.colorScheme.onSurface,
    )
    StatusCard(
        icon = when (phase) {
            ElectivesPhase.OPEN -> BonchIcons.EventAvailable
            ElectivesPhase.CLOSED -> BonchIcons.Lock
            else -> BonchIcons.Schedule
        },
        accent = when (phase) {
            ElectivesPhase.OPEN -> palette.green
            ElectivesPhase.UPCOMING -> palette.orange
            else -> quiet
        },
        title = stringResource(
            when (phase) {
                ElectivesPhase.OPEN -> R.string.electives_open
                ElectivesPhase.UPCOMING -> R.string.electives_upcoming
                ElectivesPhase.CLOSED -> R.string.electives_closed
                ElectivesPhase.UNKNOWN -> R.string.electives_unknown
            },
        ),
        body = electives.notice,
        showsCabinetButton = phase == ElectivesPhase.OPEN,
    )
}

@Composable
private fun TermChips(electives: LkElectives, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        electives.terms.forEach { term ->
            FilterChip(
                selected = term.isSelected,
                onClick = { if (!term.isSelected) onSelect(term.value) },
                label = { Text(term.label) },
            )
        }
    }
}

@Composable
private fun ElectiveRow(elective: LkElective, shape: Shape) {
    val accent = LocalAccentPalette.current.indigo
    BonchListRow(shape = shape) {
        BonchRowText(
            title = elective.name,
            subtitle = listOf(elective.department, elective.shortName, elective.note)
                .filter { it.isNotEmpty() }
                .joinToString(" · ")
                .ifEmpty { null },
            titleMaxLines = 4,
        )
        if (elective.priority.isNotEmpty()) {
            Spacer(Modifier.width(12.dp))
            BonchBadge(
                text = stringResource(R.string.electives_priority, elective.priority),
                container = accent.container,
                content = accent.onContainer,
            )
        }
    }
}

@Composable
fun TeacherSurveyRoute(onBack: () -> Unit, viewModel: TeacherSurveyViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    CabinetPage(
        title = stringResource(R.string.menu_teacher_survey),
        icon = BonchIcons.HowToReg,
        emptyTitle = stringResource(R.string.teacher_survey_empty_title),
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
        isEmpty = { it.entries.isEmpty() },
    ) { survey ->
        item(key = "status") { SurveyStatus(survey) }
        survey.entries.groupBy { it.term }.forEach { (term, entries) ->
            item(key = "term-$term") {
                BonchListSection(
                    items = entries.sortedBy { it.isDone },
                    header = term.ifEmpty { stringResource(R.string.menu_teachers) },
                ) { entry, shape -> SurveyRow(entry, shape) }
            }
        }
        item(key = "privacy") {
            Text(
                text = stringResource(R.string.teacher_survey_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            )
        }
    }
}

@Composable
private fun SurveyStatus(survey: LkSurvey) {
    val palette = LocalAccentPalette.current
    val left = survey.pending.size
    StatusCard(
        icon = if (left == 0) BonchIcons.CheckCircle else BonchIcons.HowToReg,
        accent = if (left == 0) palette.green else palette.orange,
        title = if (left == 0) {
            stringResource(R.string.teacher_survey_done)
        } else {
            pluralStringResource(R.plurals.teacher_survey_left, left, left)
        },
        body = stringResource(R.string.teacher_survey_progress, survey.entries.size - left, survey.entries.size),
        progress = (survey.entries.size - left).toFloat() / survey.entries.size,
        showsCabinetButton = left > 0,
    )
}

@Composable
private fun SurveyRow(entry: LkSurveyEntry, shape: Shape) {
    val palette = LocalAccentPalette.current
    val accent = if (entry.isDone) palette.green else palette.orange
    BonchListRow(shape = shape) {
        BonchRowIcon(
            icon = if (entry.isDone) BonchIcons.CheckCircle else BonchIcons.RadioUnchecked,
            container = accent.container,
            tint = accent.onContainer,
        )
        Spacer(Modifier.width(14.dp))
        BonchRowText(title = entry.teacher.ifEmpty { entry.subject }, subtitle = entry.subject.takeIf { entry.teacher.isNotEmpty() })
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(if (entry.isDone) R.string.teacher_survey_row_done else R.string.teacher_survey_row_waiting),
            style = MaterialTheme.typography.labelMedium,
            color = accent.accent,
        )
    }
}

@Composable
fun CertificatesRoute(onBack: () -> Unit, viewModel: CertificatesViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    CabinetPage(
        title = stringResource(R.string.menu_certificates),
        icon = BonchIcons.Description,
        emptyTitle = stringResource(R.string.certificates_empty_title),
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
        isEmpty = { it.documents.isEmpty() },
    ) { certificates -> certificatesBody(certificates) }
}

private fun LazyListScope.certificatesBody(certificates: LkCertificates) {
    item(key = "documents") {
        val context = LocalContext.current
        val accent = LocalAccentPalette.current.blue
        BonchListSection(
            items = certificates.documents,
            header = stringResource(R.string.certificates_section_documents),
            footer = stringResource(R.string.certificates_documents_footer),
        ) { document, shape ->
            BonchListRow(shape = shape, onClick = { context.openUrl(CABINET_URL) }) {
                BonchRowIcon(icon = BonchIcons.Description, container = accent.container, tint = accent.onContainer)
                Spacer(Modifier.width(14.dp))
                BonchRowText(title = document.title, titleMaxLines = 4)
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = BonchIcons.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
    certificates.offices.groupBy { it.group }.forEach { (group, offices) ->
        item(key = "offices-$group") {
            BonchListSection(items = offices, header = group.ifEmpty { null }) { office, shape ->
                BonchListRow(shape = shape) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = office.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        listOf(office.address, office.note).filter { it.isNotEmpty() }.forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
    if (certificates.destinations.isNotEmpty()) {
        item(key = "destinations") {
            BonchListSection(header = stringResource(R.string.certificates_section_destinations)) {
                BonchListRow(shape = BonchListDefaults.RowShape) {
                    Text(
                        text = certificates.destinations.joinToString("\n") { "• $it" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
    if (certificates.notes.isNotEmpty()) {
        item(key = "notes") {
            BonchListSection(
                items = certificates.notes,
                header = stringResource(R.string.certificates_section_notes),
            ) { note, shape ->
                BonchListRow(shape = shape) {
                    Text(text = note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
fun ServiceAccessRoute(onBack: () -> Unit, viewModel: ServiceAccessViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val copied = stringResource(R.string.users_copied)
    val copy: (String) -> Unit = { value ->
        scope.launch { if (clipboard.copyPlainText(value)) snackbarHostState.showSnackbar(copied) }
    }
    CabinetPage(
        title = stringResource(R.string.menu_service_access),
        icon = BonchIcons.Lock,
        emptyTitle = stringResource(R.string.service_access_empty_title),
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
        isEmpty = { it.mainNetwork.isEmpty() && it.openNetworkKey.isEmpty() && it.lmsUrl.isEmpty() },
        snackbarHostState = snackbarHostState,
    ) { access -> serviceAccessBody(access, copy, context::openUrl) }
}

private fun LazyListScope.serviceAccessBody(access: LkServiceAccess, onCopy: (String) -> Unit, onOpen: (String) -> Unit) {
    if (access.openNetwork.isNotEmpty() && access.openNetworkKey.isNotEmpty()) {
        item(key = "open") {
            BonchListSection(
                header = stringResource(R.string.service_access_open_network, access.openNetwork),
                footer = stringResource(R.string.service_access_open_footer),
            ) {
                ValueRow(R.string.service_access_key, access.openNetworkKey, BonchListDefaults.RowShape) { onCopy(access.openNetworkKey) }
            }
        }
    }
    if (access.mainNetwork.isNotEmpty()) {
        item(key = "main") {
            val unset = stringResource(R.string.service_access_login_missing)
            BonchListSection(
                header = stringResource(R.string.service_access_main_network, access.mainNetwork),
                footer = stringResource(R.string.service_access_main_footer),
            ) {
                ValueRow(
                    label = R.string.service_access_login,
                    value = access.login.ifEmpty { unset },
                    shape = BonchListDefaults.rowShape(0, 3),
                    onClick = access.login.takeIf { it.isNotEmpty() }?.let { login -> { onCopy(login) } },
                )
                if (access.mainSecurity.isNotEmpty()) {
                    ValueRow(R.string.service_access_security, access.mainSecurity, BonchListDefaults.rowShape(1, 3))
                }
                ValueRow(
                    label = R.string.service_access_password,
                    value = stringResource(R.string.service_access_password_reset),
                    shape = BonchListDefaults.rowShape(2, 3),
                    icon = BonchIcons.OpenInNew,
                ) { onOpen(CABINET_URL) }
            }
        }
    }
    if (access.lmsUrl.isNotEmpty()) {
        item(key = "lms") {
            val copied = listOf(
                R.string.service_access_lms_code to access.lmsCodeWord,
                R.string.service_access_support to access.lmsSupport,
            ).filter { it.second.isNotEmpty() }
            BonchListSection(header = stringResource(R.string.service_access_lms)) {
                ValueRow(
                    label = R.string.service_access_lms_address,
                    value = access.lmsUrl,
                    shape = BonchListDefaults.rowShape(0, copied.size + 1),
                    icon = BonchIcons.OpenInNew,
                ) { onOpen(access.lmsUrl) }
                copied.forEachIndexed { index, (label, value) ->
                    ValueRow(label, value, BonchListDefaults.rowShape(index + 1, copied.size + 1)) { onCopy(value) }
                }
            }
        }
    }
}

@Composable
private fun ValueRow(
    label: Int,
    value: String,
    shape: Shape,
    icon: ImageVector = BonchIcons.ContentCopy,
    onClick: (() -> Unit)? = null,
) {
    BonchListRow(shape = shape, onClick = onClick) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(label),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(text = value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        }
        if (onClick != null) {
            Spacer(Modifier.width(12.dp))
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
