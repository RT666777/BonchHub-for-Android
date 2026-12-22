package org.bonchhub.community.feature.teachertags.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.SkeletonBlock
import org.bonchhub.community.core.designsystem.component.rememberSkeletonAlpha
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.feature.teachertags.domain.TeacherTagEntry
import org.bonchhub.community.feature.teachertags.domain.TeacherTagsBoard

@Composable
fun TeacherTagsSection(
    teacherId: Int,
    state: TeacherTagsState,
    controller: TeacherTagsController,
    modifier: Modifier = Modifier,
) {
    if (teacherId in state.unavailable && teacherId !in state.boards) return
    val board = state.boards[teacherId]
    val hasMore = board?.hasMoreThanProminent == true
    val rows = if (hasMore) 2 else 1

    BonchListSection(
        header = stringResource(R.string.teacher_tags_title),
        modifier = modifier.animateContentSize(BonchMotion.Expand),
    ) {
        BonchListRow(
            shape = BonchListDefaults.rowShape(0, rows),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        ) {
            if (board == null) {
                ChipsPlaceholder()
            } else {
                ProminentTags(
                    board = board,
                    onTap = { entry -> controller.onTagTapped(teacherId, entry.id) },
                    onLongPress = { entry -> controller.onTagLongPressed(teacherId, entry.id) },
                    onAdd = { controller.openPicker(teacherId) },
                )
            }
        }
        if (board != null && hasMore) {
            AllTagsRow(
                count = board.listedEntries.size,
                shape = BonchListDefaults.rowShape(1, rows),
                onClick = { controller.openList(teacherId) },
            )
        }
    }
}

@Composable
fun TeacherTagsInlineTile(
    teacherId: Int,
    board: TeacherTagsBoard,
    controller: TeacherTagsController,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    val entries = board.prominentEntries.take(INLINE_LIMIT)

    BonchListRow(
        shape = shape,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    ) {
        TeacherTagFlow(modifier = Modifier.weight(1f)) {
            entries.forEach { entry ->
                TeacherTagEntryChip(
                    entry = entry,
                    onTap = { controller.onTagTapped(teacherId, entry.id) },
                    onLongPress = { controller.onTagLongPressed(teacherId, entry.id) },
                )
            }
            TeacherTagAddChip(
                label = if (entries.isEmpty()) stringResource(R.string.teacher_tags_add) else null,
                contentDescription = stringResource(R.string.teacher_tags_mark_description),
                onClick = { controller.openPicker(teacherId) },
            )
        }
    }
}

@Composable
private fun ProminentTags(
    board: TeacherTagsBoard,
    onTap: (TeacherTagEntry) -> Boolean,
    onLongPress: (TeacherTagEntry) -> Unit,
    onAdd: () -> Unit,
) {
    val entries = board.prominentEntries
    val markLabel = stringResource(R.string.teacher_tags_mark)
    val markDescription = stringResource(R.string.teacher_tags_mark_description)

    Column(modifier = Modifier.fillMaxWidth()) {
        if (entries.isEmpty()) {
            Text(
                text = stringResource(R.string.teacher_tags_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            )
            TeacherTagAddChip(label = markLabel, contentDescription = markDescription, onClick = onAdd)
        } else {
            TeacherTagFlow {
                entries.forEach { entry ->
                    TeacherTagEntryChip(
                        entry = entry,
                        onTap = { onTap(entry) },
                        onLongPress = { onLongPress(entry) },
                    )
                }
                TeacherTagAddChip(label = markLabel, contentDescription = markDescription, onClick = onAdd)
            }
            if (!board.snapshot.hasMyVotes) {
                Text(
                    text = stringResource(R.string.teacher_tags_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp).padding(bottom = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun AllTagsRow(count: Int, shape: Shape, onClick: () -> Unit) {
    BonchListRow(
        shape = shape,
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        BonchRowText(title = stringResource(R.string.teacher_tags_all), titleColor = MaterialTheme.colorScheme.primary)
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun ChipsPlaceholder() {
    val alpha = rememberSkeletonAlpha()
    TeacherTagFlow(modifier = Modifier.clearAndSetSemantics {}) {
        PlaceholderWidths.forEach { width ->
            SkeletonBlock(
                width = width,
                height = ChipHeight,
                alpha = alpha,
                modifier = Modifier.padding(vertical = 6.dp).clip(CircleShape),
            )
        }
    }
}

private val PlaceholderWidths = listOf(132.dp, 108.dp, 96.dp)

private const val INLINE_LIMIT = 4
