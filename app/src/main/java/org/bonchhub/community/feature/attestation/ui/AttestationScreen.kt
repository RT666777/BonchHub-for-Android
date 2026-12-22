package org.bonchhub.community.feature.attestation.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.SectionPage
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.attestation.domain.Attestation
import org.bonchhub.community.feature.attestation.domain.AttestationEntry
import org.bonchhub.community.feature.attestation.domain.AttestationOutcome

@Composable
fun AttestationRoute(
    onBack: () -> Unit,
    viewModel: AttestationViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AttestationScreen(
        uiState = uiState,
        onBack = onBack,
        onTermSelected = viewModel::onTermSelected,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
    )
}

@Composable
fun AttestationScreen(
    uiState: AttestationUiState,
    onBack: () -> Unit,
    onTermSelected: (String) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
) {
    SectionPage(
        title = stringResource(R.string.menu_attestation),
        onBack = onBack,
        content = uiState.attestation,
        status = uiState.status,
        onRefresh = onRefresh,
        onRetry = onRetry,
        emptyIcon = BonchIcons.FactCheck,
        emptyTitle = stringResource(R.string.attestation_empty_title),
        emptyBody = stringResource(R.string.attestation_empty_body),
        isEmpty = { it.sections.isEmpty() && it.terms.isEmpty() },
    ) { attestation: Attestation ->
        if (attestation.terms.isNotEmpty()) {
            item(key = "term") {
                TermPicker(
                    attestation = attestation,
                    selectedTerm = uiState.selectedTerm,
                    onTermSelected = onTermSelected,
                )
            }
        }

        if (attestation.sections.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = stringResource(R.string.attestation_empty_term),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
                )
            }
        }

        attestation.sections.forEach { section ->
            item(key = section.title) {
                BonchListSection(items = section.entries, header = section.title) { entry, shape ->
                    EntryRow(entry = entry, shape = shape)
                }
            }
        }
    }
}

@Composable
private fun TermPicker(
    attestation: Attestation,
    selectedTerm: String,
    onTermSelected: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val current = attestation.terms.firstOrNull { it.value == selectedTerm }
        ?: attestation.terms.first()

    Column(modifier = Modifier.padding(top = 12.dp)) {
        BonchListRow(
            shape = BonchListDefaults.RowShape,
            onClick = { expanded = true },
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.attestation_period),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = current.label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            attestation.terms.forEach { term ->
                DropdownMenuItem(
                    text = { Text(term.label) },
                    onClick = {
                        expanded = false
                        onTermSelected(term.value)
                    },
                    trailingIcon = if (term.value == current.value) {
                        {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@Composable
private fun EntryRow(entry: AttestationEntry, shape: Shape) {
    val palette = LocalAccentPalette.current
    val accent = when (entry.outcome) {
        AttestationOutcome.PASSED -> palette.green
        AttestationOutcome.FAILED -> palette.red
        AttestationOutcome.UNKNOWN -> null
    }

    BonchListRow(shape = shape) {
        Text(
            text = entry.index,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .width(24.dp)
                .align(Alignment.Top)
                .padding(top = 2.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.discipline,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (accent != null) {
                    Icon(
                        imageVector = if (entry.outcome == AttestationOutcome.PASSED) {
                            Icons.Default.CheckCircle
                        } else {
                            Icons.Default.Warning
                        },
                        contentDescription = null,
                        tint = accent.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = entry.grade,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = accent?.accent ?: MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (entry.reason.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = entry.reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (entry.teacher.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = entry.teacher,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
