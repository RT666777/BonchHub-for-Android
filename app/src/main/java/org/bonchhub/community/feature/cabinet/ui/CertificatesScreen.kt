package org.bonchhub.community.feature.cabinet.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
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
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.openUrl
import org.bonchhub.community.feature.cabinet.domain.CABINET_URL
import org.bonchhub.community.feature.cabinet.domain.CertificateDocument
import org.bonchhub.community.feature.cabinet.domain.CertificateOffice
import org.bonchhub.community.feature.cabinet.domain.Certificates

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
        isEmpty = { it.isEmpty },
    ) { certificates -> certificatesBody(certificates) }
}

private fun LazyListScope.certificatesBody(certificates: Certificates) {
    if (certificates.documents.isNotEmpty()) {
        item(key = "documents") {
            BonchListSection(
                items = certificates.documents,
                header = stringResource(R.string.certificates_section_documents),
                footer = stringResource(R.string.certificates_documents_footer),
            ) { document, shape -> DocumentRow(document, shape) }
        }
    }
    certificates.offices.groupBy { it.group }.forEach { (group, offices) ->
        item(key = "offices-$group") {
            BonchListSection(items = offices, header = group.ifEmpty { null }) { office, shape -> OfficeRow(office, shape) }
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
private fun DocumentRow(document: CertificateDocument, shape: Shape) {
    val context = LocalContext.current
    val accent = LocalAccentPalette.current.blue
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

@Composable
private fun OfficeRow(office: CertificateOffice, shape: Shape) {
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
