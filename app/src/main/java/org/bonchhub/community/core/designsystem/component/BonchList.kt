package org.bonchhub.community.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics

object BonchListDefaults {
    val OuterCorner = 20.dp

    val JointCorner = 4.dp

    val RowSpacing = 2.dp

    val RowShape = RoundedCornerShape(OuterCorner)

    fun rowShape(index: Int, count: Int): RoundedCornerShape {
        val outer = CornerSize(OuterCorner)
        val joint = CornerSize(JointCorner)
        val isFirst = index <= 0
        val isLast = index >= count - 1
        return RoundedCornerShape(
            topStart = if (isFirst) outer else joint,
            topEnd = if (isFirst) outer else joint,
            bottomStart = if (isLast) outer else joint,
            bottomEnd = if (isLast) outer else joint,
        )
    }

    @Composable
    fun animatedRowShape(index: Int, count: Int): Shape {
        val top by animateDpAsState(if (index <= 0) OuterCorner else JointCorner, BonchMotion.Resize, label = "row-top")
        val bottom by animateDpAsState(if (index >= count - 1) OuterCorner else JointCorner, BonchMotion.Resize, label = "row-bottom")
        return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
    }
}

@Composable
fun BonchListSection(
    modifier: Modifier = Modifier,
    header: String? = null,
    headerTrailing: String? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (header != null) {
            BonchSectionHeader(header, trailing = headerTrailing)
        }
        Column(verticalArrangement = Arrangement.spacedBy(BonchListDefaults.RowSpacing)) {
            content()
        }
        if (footer != null) {
            BonchSectionFooter(footer)
        }
    }
}

@Composable
fun <T> BonchListSection(
    items: List<T>,
    modifier: Modifier = Modifier,
    header: String? = null,
    headerTrailing: String? = null,
    footer: String? = null,
    row: @Composable (item: T, shape: Shape) -> Unit,
) {
    BonchListSection(
        modifier = modifier,
        header = header,
        headerTrailing = headerTrailing,
        footer = footer,
    ) {
        items.forEachIndexed { index, item ->
            row(item, BonchListDefaults.rowShape(index, items.size))
        }
    }
}

fun <T> LazyListScope.bonchListSection(
    items: List<T>,
    sectionKey: String,
    key: ((item: T) -> Any)? = null,
    header: String? = null,
    headerTrailing: String? = null,
    footer: String? = null,
    row: @Composable (item: T, shape: Shape) -> Unit,
) {
    if (header != null) {
        item(key = "$sectionKey-header", contentType = "section-header") {
            BonchSectionHeader(header, trailing = headerTrailing)
        }
    }

    itemsIndexed(
        items = items,
        key = key?.let { { _, item -> "$sectionKey-${it(item)}" } },
        contentType = { _, _ -> "$sectionKey-row" },
    ) { index, item ->
        val isLast = index == items.lastIndex
        Box(
            modifier = if (isLast) {
                Modifier
            } else {
                Modifier.padding(bottom = BonchListDefaults.RowSpacing)
            },
        ) {
            row(item, BonchListDefaults.rowShape(index, items.size))
        }
    }

    if (footer != null) {
        item(key = "$sectionKey-footer", contentType = "section-footer") {
            BonchSectionFooter(footer)
        }
    }
}

@Composable
fun BonchSectionHeader(
    text: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    action: BonchHeaderAction? = null,
    color: Color = MaterialTheme.colorScheme.primary,
    icon: ImageVector? = null,
    iconTint: Color = color,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = color,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (action != null) {
            Spacer(Modifier.width(8.dp))
            AnimatedContent(
                targetState = action.label,
                transitionSpec = {
                    (fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects))
                        .using(SizeTransform(clip = false) { _, _ -> BonchMotion.Expand })
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = action.onClick),
                label = "header-action",
            ) { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@androidx.compose.runtime.Immutable
data class BonchHeaderAction(val label: String, val onClick: () -> Unit)

@Composable
fun BonchSectionFooter(text: String, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects))
                .using(SizeTransform(clip = false) { _, _ -> BonchMotion.Expand })
        },
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        label = "section-footer",
    ) { shown ->
        Text(
            text = shown,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun BonchListRow(
    shape: Shape,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentPadding: androidx.compose.foundation.layout.PaddingValues =
        androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    onLongClickLabel: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val haptics = LocalHaptics.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(containerColor)
            .then(
                when {
                    onLongClick != null -> Modifier.combinedClickable(
                        onLongClickLabel = onLongClickLabel,
                        onClick = onClick ?: {},
                        onLongClick = {
                            haptics.tick()
                            onLongClick()
                        },
                    )

                    onClick != null -> Modifier.clickable(onClick = onClick)
                    else -> Modifier
                },
            )
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
fun BonchSwitchRow(
    shape: Shape,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(containerColor)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
fun BonchCheckRow(
    shape: Shape,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(containerColor)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
        Spacer(Modifier.width(12.dp))
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
fun BonchRadioRow(
    shape: Shape,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(containerColor)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
        Spacer(Modifier.width(12.dp))
        RadioButton(selected = selected, onClick = null)
    }
}

@Composable
fun <T> BonchChoiceSection(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    header: String? = null,
) {
    val latest by rememberUpdatedState(onSelect)
    BonchListSection(items = options, modifier = modifier, header = header) { option, shape ->
        BonchRadioRow(
            shape = shape,
            selected = option == selected,
            onClick = { if (option != selected) latest(option) },
        ) {
            BonchRowText(title = label(option), titleMaxLines = 1)
        }
    }
}

@Composable
fun BonchRowIcon(
    icon: ImageVector,
    container: Color,
    tint: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(if (enabled) container else MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) tint else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
fun RowScope.BonchRowText(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    titleMaxLines: Int = 2,
    titleTrailing: (@Composable () -> Unit)? = null,
) {
    Column(modifier = modifier.weight(1f)) {
        if (titleTrailing == null) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor,
                maxLines = titleMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = titleColor,
                    maxLines = titleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                titleTrailing()
            }
        }
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = subtitleColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
