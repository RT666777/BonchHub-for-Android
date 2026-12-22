package org.bonchhub.community.feature.cabinet.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchBadge
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.cabinet.domain.Elective
import org.bonchhub.community.feature.cabinet.domain.Electives
import org.bonchhub.community.feature.cabinet.domain.ElectivesStatus

@Composable
fun ElectivesRoute(onBack: () -> Unit, viewModel: ElectivesViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isDefaultTerm by viewModel.isDefaultTerm.collectAsStateWithLifecycle()
    CabinetPage(
        title = stringResource(R.string.menu_electives),
        icon = BonchIcons.TouchApp,
        emptyTitle = stringResource(R.string.electives_empty_title),
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
        isEmpty = { it.isEmpty },
        errorAction = {
            if (!isDefaultTerm && uiState.content == null) {
                TextButton(onClick = viewModel::onDefaultTermSelected) {
                    Text(stringResource(R.string.electives_default_term))
                }
            }
        },
    ) { electives ->
        item(key = "status") { ElectivesStatusCard(electives, viewModel.statusOf(electives)) }
        if (electives.terms.size > 1) {
            item(key = "terms") { TermChips(electives, viewModel::onTermSelected) }
        }
        if (electives.hasPage && electives.blocks.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = stringResource(R.string.electives_empty_term),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
                )
            }
        }
        electives.blocks.forEachIndexed { index, block ->
            item(key = "block-$index") {
                BonchListSection(
                    items = block.electives,
                    header = block.title.ifEmpty { null },
                    footer = if (index == electives.blocks.lastIndex) {
                        stringResource(R.string.electives_priority_footer)
                    } else {
                        null
                    },
                ) { elective, shape -> ElectiveRow(elective, shape) }
            }
        }
    }
}

@Composable
private fun ElectivesStatusCard(electives: Electives, status: ElectivesStatus) {
    val palette = LocalAccentPalette.current
    val isUnavailable = status == ElectivesStatus.UNKNOWN && !electives.hasPage
    val quiet = AccentColors(
        accent = MaterialTheme.colorScheme.onSurfaceVariant,
        container = MaterialTheme.colorScheme.surfaceContainerHigh,
        onContainer = MaterialTheme.colorScheme.onSurface,
    )
    StatusCard(
        icon = when (status) {
            ElectivesStatus.OPEN -> BonchIcons.EventAvailable
            ElectivesStatus.CLOSED -> BonchIcons.Lock
            ElectivesStatus.UPCOMING -> BonchIcons.Schedule
            ElectivesStatus.UNKNOWN -> if (isUnavailable) BonchIcons.Lock else BonchIcons.Schedule
        },
        accent = when (status) {
            ElectivesStatus.OPEN -> palette.green
            ElectivesStatus.UPCOMING -> palette.orange
            ElectivesStatus.CLOSED, ElectivesStatus.UNKNOWN -> quiet
        },
        title = stringResource(
            when (status) {
                ElectivesStatus.OPEN -> R.string.electives_open
                ElectivesStatus.UPCOMING -> R.string.electives_upcoming
                ElectivesStatus.CLOSED -> R.string.electives_closed
                ElectivesStatus.UNKNOWN -> if (isUnavailable) R.string.electives_unavailable else R.string.electives_unknown
            },
        ),
        body = electives.notice,
        showsCabinetButton = status == ElectivesStatus.OPEN || (status == ElectivesStatus.UNKNOWN && !isUnavailable),
    )
}

@Composable
private fun TermChips(electives: Electives, onSelect: (String) -> Unit) {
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
private fun ElectiveRow(elective: Elective, shape: Shape) {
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
