package org.bonchhub.community.feature.teachertags.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.teachertags.domain.TeacherTagCategory
import org.bonchhub.community.feature.teachertags.domain.TeacherTagEntry

@Composable
internal fun TeacherTagChip(
    title: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    category: TeacherTagCategory? = null,
    count: Int? = null,
    isDisputed: Boolean = false,
    isPendingReview: Boolean = false,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        targetValue = if (isSelected) colors.secondaryContainer else colors.surfaceContainerHighest,
        animationSpec = BonchMotion.EffectsColor,
        label = "tag-container",
    )
    val content = when {
        isSelected -> colors.onSecondaryContainer
        isDisputed -> colors.onSurfaceVariant
        else -> colors.onSurface
    }

    val glyph: TagGlyph? = when {
        isPendingReview -> TagGlyph.Pending
        isDisputed && category != null -> TagGlyph.Disputed
        isSelected -> TagGlyph.Selected
        category != null -> TagGlyph.Category(category)
        else -> null
    }

    Row(
        modifier = modifier
            .heightIn(min = ChipHeight)
            .alpha(if (enabled) 1f else DisabledAlpha)
            .clip(CircleShape)
            .background(container)
            .padding(start = if (glyph != null) 8.dp else 12.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) {
            AnimatedContent(
                targetState = glyph,
                transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
                label = "tag-glyph",
            ) { shown ->
                Icon(
                    imageVector = shown.icon(),
                    contentDescription = null,
                    tint = shown.tint(content),
                    modifier = Modifier.size(GlyphSize),
                )
            }
            Spacer(Modifier.width(4.dp))
        }

        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )

        if (count != null && !isPendingReview) {
            Spacer(Modifier.width(5.dp))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = if (isSelected) content else colors.onSurfaceVariant,
            )
        }
    }
}

private sealed interface TagGlyph {
    data object Pending : TagGlyph
    data object Disputed : TagGlyph
    data object Selected : TagGlyph
    data class Category(val category: TeacherTagCategory) : TagGlyph

    @Composable
    fun icon(): ImageVector = when (this) {
        Pending -> BonchIcons.Schedule
        Disputed -> BonchIcons.ThumbDown
        Selected -> Icons.Default.Check
        is Category -> category.icon
    }

    @Composable
    fun tint(content: Color): Color = when (this) {
        Pending, Disputed -> MaterialTheme.colorScheme.onSurfaceVariant
        Selected -> content
        is Category -> category.tint
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TeacherTagEntryChip(
    entry: TeacherTagEntry,
    onTap: () -> Boolean,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHaptics.current
    val tap = { if (onTap()) haptics.toggle(!entry.isVotedByMe) }
    val resources = LocalResources.current
    val title = entry.tag.title
    val state = resources.stateDescription(entry)
    val more = stringResource(R.string.teacher_tags_action_more)

    TeacherTagChip(
        title = title,
        category = entry.tag.category,
        count = entry.agreeCount,
        isSelected = entry.isVotedByMe,
        isDisputed = entry.isDisagreedByMe,
        isPendingReview = entry.tag.isPendingReview,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .combinedClickable(
                onClick = tap,
                onLongClick = {
                    haptics.tick()
                    onLongPress()
                },
            )
            .clearAndSetSemantics {
                contentDescription = title
                stateDescription = state
                role = Role.Checkbox
                selected = entry.isVotedByMe
                customActions = listOf(CustomAccessibilityAction(more) { onLongPress(); true })
            },
    )
}

@Composable
internal fun TeacherTagAddChip(
    label: String?,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = ChipHeight)
            .clip(CircleShape)
            .background(colors.surfaceContainerHighest)
            .combinedClickable(onClick = onClick)
            .clearAndSetSemantics {
                this.contentDescription = contentDescription
                role = Role.Button
            }
            .padding(horizontal = if (label == null) 8.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.Add,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(GlyphSize + 2.dp),
        )
        if (label != null) {
            Spacer(Modifier.width(4.dp))
            Text(text = label, style = MaterialTheme.typography.labelLarge, color = colors.primary)
        }
    }
}

@Composable
internal fun TeacherTagFlow(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(ChipSpacing),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

internal const val DisabledAlpha = 0.38f

internal val ChipHeight = 36.dp
internal val ChipSpacing = 6.dp
private val GlyphSize = 18.dp
