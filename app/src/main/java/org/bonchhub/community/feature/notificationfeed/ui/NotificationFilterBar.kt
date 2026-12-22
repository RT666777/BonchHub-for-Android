package org.bonchhub.community.feature.notificationfeed.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.notificationfeed.domain.NotificationCategory

private val ChipHeight = 36.dp
private val CompactWidth = 56.dp
private val MinimumCompactWidth = 44.dp
private val ChipSpacing = 8.dp
private val IconSize = 18.dp
private val LabelGap = 6.dp
private val ChipPadding = 14.dp

private val MaxRowWidth = 520.dp

@Composable
fun NotificationFilterBar(
    categories: List<NotificationCategory>,
    selection: NotificationCategory?,
    unreadByCategory: Map<NotificationCategory, Int>,
    onSelect: (NotificationCategory?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val items: List<NotificationCategory?> = listOf(null) + categories
    val haptics = LocalHaptics.current
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelLarge
    val density = LocalDensity.current
    val labelWidths = items.map { category ->
        val title = stringResource(categoryTitle(category))
        with(density) { measurer.measure(title, labelStyle, maxLines = 1).size.width.toDp() }
    }
    val labelWidth = labelWidths[items.indexOf(selection).coerceAtLeast(0)]
    val description = stringResource(R.string.notification_feed_filters)

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val available = (maxWidth - 24.dp).coerceAtMost(MaxRowWidth)
        val others = items.size - 1
        val spacing = ChipSpacing * others
        val selectedMinimum = ChipPadding * 2 + IconSize + LabelGap + labelWidth
        val compact = if (others > 0) {
            ((available - selectedMinimum - spacing) / others).coerceIn(MinimumCompactWidth, CompactWidth)
        } else {
            CompactWidth
        }
        val selectedWidth = maxOf(selectedMinimum, available - compact * others - spacing)
        val scroll = rememberScrollState()

        LaunchedEffect(selection, scroll.maxValue) {
            val index = items.indexOf(selection).coerceAtLeast(0)
            val start = with(density) { ((compact + ChipSpacing) * index).roundToPx() }
            if (start < scroll.value || start > scroll.value + with(density) { available.roundToPx() } / 2) {
                scroll.animateScrollTo(start.coerceAtMost(scroll.maxValue))
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scroll)
                .padding(horizontal = 12.dp)
                .padding(top = 4.dp, bottom = 10.dp)
                .semantics { contentDescription = description }
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(ChipSpacing),
        ) {
            items.forEachIndexed { index, category ->
                val unread = if (category == null) {
                    unreadByCategory.values.sum()
                } else {
                    unreadByCategory[category] ?: 0
                }
                FilterChip(
                    category = category,
                    selected = category == selection,
                    unread = unread,
                    compactWidth = compact,
                    expandedWidth = selectedWidth,
                    labelWidth = labelWidths[index],
                    onClick = {
                        if (category != selection) {
                            haptics.tick()
                            onSelect(category)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun FilterChip(
    category: NotificationCategory?,
    selected: Boolean,
    unread: Int,
    compactWidth: Dp,
    expandedWidth: Dp,
    labelWidth: Dp,
    onClick: () -> Unit,
) {
    val expansion by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = BonchMotion.Rebound,
        label = "filter-chip",
    )
    val accent = categoryAccent(category)
    val container = lerp(MaterialTheme.colorScheme.surfaceContainerHigh, accent.container, expansion)
    val content = lerp(MaterialTheme.colorScheme.onSurfaceVariant, accent.onContainer, expansion)
    val title = stringResource(categoryTitle(category))
    val spoken = if (unread > 0 && category != null) {
        "$title, " + pluralStringResource(R.plurals.notification_feed_filter_unread_spoken, unread, unread)
    } else {
        title
    }

    Box(
        modifier = Modifier
            .width(compactWidth + (expandedWidth - compactWidth) * expansion)
            .height(ChipHeight)
            .clip(CircleShape)
            .background(container)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                Icon(
                    imageVector = categoryIcon(category),
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(IconSize),
                )
                if (unread > 0 && category != null) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 4.dp, y = (-3).dp)
                            .alpha(1f - expansion)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(accent.accent),
                    )
                }
            }
            if (expansion > 0.01f) {
                Spacer(Modifier.width(LabelGap * expansion))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = content,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier
                        .width(labelWidth * expansion)
                        .alpha(expansion),
                )
            }
        }
    }
}
