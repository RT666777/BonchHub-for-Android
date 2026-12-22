package org.bonchhub.community.feature.comparison.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionRow
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.BonchSwitchRow
import org.bonchhub.community.feature.comparison.ui.ComparisonUiState
import org.bonchhub.community.feature.comparison.ui.comparisonColors
import org.bonchhub.community.feature.comparison.ui.joinedNames

private val DotSize = 7.dp

@Composable
fun ComparisonAction(state: ComparisonUiState, onClick: () -> Unit) {
    val description = if (state.isActive) {
        stringResource(R.string.comparison_action_active, joinedNames(state.visibleGroups.map { it.name }))
    } else {
        stringResource(R.string.comparison_action)
    }
    val barColor = MaterialTheme.colorScheme.surfaceContainer

    IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = description }) {
        Box(modifier = Modifier.clearAndSetSemantics {}) {
            Icon(
                imageVector = if (state.isActive) BonchIcons.Layers else BonchIcons.LayersOutline,
                contentDescription = null,
                tint = if (state.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.isActive) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(-(DotSize * 0.45f)),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = DotSize * 0.7f, y = DotSize * 0.5f),
                ) {
                    state.visibleGroups.forEach { group ->
                        Box(
                            modifier = Modifier
                                .size(DotSize + 3.dp)
                                .clip(CircleShape)
                                .background(barColor)
                                .border(1.5.dp, barColor, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(DotSize)
                                    .clip(CircleShape)
                                    .background(comparisonColors(group.colorIndex).accent),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ComparisonSheet(
    state: ComparisonUiState,
    onToggleHidden: (String) -> Unit,
    onEditGroups: () -> Unit,
    onRetry: () -> Unit,
    onEnd: () -> Unit,
    onDismiss: () -> Unit,
) {
    val actions = buildList {
        add(
            BonchAction(
                icon = if (state.isFull) Icons.Default.Edit else Icons.Default.Add,
                label = stringResource(if (state.isFull) R.string.comparison_edit_groups else R.string.comparison_add_group),
                onClick = onEditGroups,
            ),
        )
        if (state.failedGroups.isNotEmpty()) {
            add(BonchAction(icon = Icons.Default.Refresh, label = stringResource(R.string.comparison_retry), onClick = onRetry))
        }
        add(
            BonchAction(
                icon = Icons.Default.Close,
                label = stringResource(R.string.comparison_end),
                isDestructive = true,
                onClick = onEnd,
            ),
        )
    }

    BonchModalSheet(onDismissRequest = onDismiss) {
        BonchSheetColumn(
            title = stringResource(R.string.comparison_sheet_title),
            subtitle = stringResource(R.string.comparison_sheet_subtitle),
        ) {
            BonchListSection(
                items = state.groups,
                header = stringResource(R.string.comparison_section_layers),
            ) { group, shape ->
                BonchSwitchRow(
                    shape = shape,
                    checked = !group.isHidden,
                    onCheckedChange = { onToggleHidden(group.id) },
                ) {
                    Box(
                        Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(comparisonColors(group.colorIndex).accent),
                    )
                    Spacer(Modifier.width(16.dp))
                    BonchRowText(
                        title = group.name,
                        subtitle = if (group.hasFailed) stringResource(R.string.comparison_group_failed) else null,
                        titleMaxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            BonchListSection(items = actions) { action, shape -> BonchActionRow(action = action, shape = shape) }
            Spacer(Modifier.height(BonchListDefaults.RowSpacing))
        }
    }
}
