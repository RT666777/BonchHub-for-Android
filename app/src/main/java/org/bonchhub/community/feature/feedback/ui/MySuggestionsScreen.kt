package org.bonchhub.community.feature.feedback.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.SectionPage
import org.bonchhub.community.core.ui.formatUpdatedAt
import org.bonchhub.community.feature.feedback.domain.Suggestion

@Composable
fun MySuggestionsRoute(
    onBack: () -> Unit,
    onOpenSuggestion: (Int) -> Unit,
    viewModel: MySuggestionsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    MySuggestionsScreen(
        uiState = uiState,
        onBack = onBack,
        onOpenSuggestion = onOpenSuggestion,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
    )
}

@Composable
fun MySuggestionsScreen(
    uiState: MySuggestionsUiState,
    onBack: () -> Unit,
    onOpenSuggestion: (Int) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
) {
    val header = stringResource(R.string.my_suggestions_header)
    val footer = stringResource(R.string.my_suggestions_footer)

    SectionPage(
        title = stringResource(R.string.my_suggestions_title),
        onBack = onBack,
        content = uiState.suggestions,
        status = uiState.status,
        onRefresh = onRefresh,
        onRetry = onRetry,
        emptyIcon = BonchIcons.Lightbulb,
        emptyTitle = stringResource(R.string.my_suggestions_empty_title),
        emptyBody = stringResource(R.string.my_suggestions_empty_body),
        isEmpty = { it.isEmpty() },
    ) { suggestions: List<Suggestion> ->
        item(key = "suggestions") {
            BonchListSection(items = suggestions, header = header, footer = footer) { item, shape ->
                SuggestionCard(
                    suggestion = item,
                    shape = shape,
                    onClick = { onOpenSuggestion(item.id) },
                )
            }
        }
    }
}

@Composable
private fun SuggestionCard(suggestion: Suggestion, shape: Shape, onClick: () -> Unit) {
    BonchListRow(
        shape = shape,
        onClick = onClick,
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = suggestion.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(16.dp))
            SuggestionProgressBar(suggestion)

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SuggestionStatusBadge(
                    status = suggestion.status,
                    rawStatus = suggestion.rawStatus,
                )
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                suggestion.createdAt?.let { sentAt ->
                    Text(
                        text = formatUpdatedAt(sentAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
