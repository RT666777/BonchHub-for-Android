package org.bonchhub.community.feature.schedule.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.BonchSearchField
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.SearchQueryEffect
import org.bonchhub.community.core.designsystem.component.rememberSkeletonAlpha
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.comparison.ui.comparisonColors
import org.bonchhub.community.feature.schedule.domain.model.StudyGroup
import org.bonchhub.community.feature.schedule.ui.GroupPickerUiState

private val ListInset = 12.dp

private val RowHeight = 56.dp

@Composable
fun GroupPickerSheet(
    state: GroupPickerUiState,
    onQueryChange: (String) -> Unit,
    onGroupSelected: (StudyGroup) -> Unit,
    onFavoriteToggled: (StudyGroup) -> Unit,
    onDismiss: () -> Unit,
    onGroupLongPress: ((StudyGroup) -> Unit)? = null,
) {
    BonchModalSheet(onDismissRequest = onDismiss) {
        GroupPickerContent(
            state = state,
            onQueryChange = onQueryChange,
            onGroupSelected = onGroupSelected,
            onFavoriteToggled = onFavoriteToggled,
            onGroupLongPress = onGroupLongPress,
            headerBackground = MaterialTheme.colorScheme.surfaceContainerLow,
        )
    }
}

@Immutable
data class ComparisonPickerMarks(
    val compared: List<String>,
    val ownGroupId: String?,
    val limit: Int,
) {
    val canAdd: Boolean get() = compared.size < limit
}

@Composable
fun ComparisonGroupPickerSheet(
    state: GroupPickerUiState,
    marks: ComparisonPickerMarks,
    onQueryChange: (String) -> Unit,
    onToggleGroup: (StudyGroup) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalHaptics.current
    BonchModalSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = ListInset + 4.dp).padding(top = 8.dp, bottom = 4.dp)) {
            Text(
                text = stringResource(R.string.comparison_picker_title),
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        GroupPickerContent(
            state = state,
            onQueryChange = onQueryChange,
            onGroupSelected = { group ->
                if (group.id == marks.ownGroupId) return@GroupPickerContent
                val isCompared = group.id in marks.compared
                if (!isCompared && !marks.canAdd) return@GroupPickerContent
                haptics.toggle(!isCompared)
                onToggleGroup(group)
            },
            headerBackground = MaterialTheme.colorScheme.surfaceContainerLow,
            comparison = marks,
            caption = {
                BonchSectionFooter(
                    text = stringResource(
                        if (marks.canAdd) R.string.comparison_picker_count else R.string.comparison_picker_full,
                        marks.compared.size,
                        marks.limit,
                    ),
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            },
        )
    }
}

@Composable
fun GroupPickerContent(
    state: GroupPickerUiState,
    onQueryChange: (String) -> Unit,
    onGroupSelected: (StudyGroup) -> Unit,
    modifier: Modifier = Modifier,
    onFavoriteToggled: ((StudyGroup) -> Unit)? = null,
    headerBackground: Color = MaterialTheme.colorScheme.surface,
    onGroupLongPress: ((StudyGroup) -> Unit)? = null,
    comparison: ComparisonPickerMarks? = null,
    caption: (@Composable () -> Unit)? = null,
) {
    val searchState = rememberTextFieldState()
    SearchQueryEffect(searchState, onQueryChange)

    Column(modifier = modifier) {
        BonchSearchField(
            state = searchState,
            placeholder = stringResource(R.string.group_picker_search),
        )
        caption?.invoke()

        when {
            state.isLoading -> GroupListSkeleton()

            !state.hasResults && !state.hasShortcuts -> MessageState(
                icon = BonchIcons.School,
                title = stringResource(R.string.group_picker_empty),
                body = stringResource(R.string.group_picker_empty_body),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 40.dp),
            )

            else -> GroupList(
                state = state,
                onGroupSelected = onGroupSelected,
                onFavoriteToggled = onFavoriteToggled,
                headerBackground = headerBackground,
                onGroupLongPress = onGroupLongPress,
                comparison = comparison,
            )
        }
    }
}

@Composable
private fun GroupList(
    state: GroupPickerUiState,
    onGroupSelected: (StudyGroup) -> Unit,
    onFavoriteToggled: ((StudyGroup) -> Unit)?,
    headerBackground: Color,
    onGroupLongPress: ((StudyGroup) -> Unit)?,
    comparison: ComparisonPickerMarks?,
) {
    val listState = rememberLazyListState()

    val shortcuts = state.favoriteGroups.map { it.id } to state.recentGroups.map { it.id }
    val seenShortcuts = remember { ShortcutsSeen(shortcuts) }
    if (seenShortcuts.value != shortcuts) {
        if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
            listState.requestScrollToItem(0)
        }
        seenShortcuts.value = shortcuts
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(BonchListDefaults.RowSpacing),
    ) {
        if (state.favoriteGroups.isNotEmpty()) {
            stickyHeader(key = "header-favorites") {
                SectionHeader(stringResource(R.string.group_picker_favorites), headerBackground)
            }
            groupRows(
                groups = state.favoriteGroups,
                keyPrefix = "favorite",
                state = state,
                onGroupSelected = onGroupSelected,
                onFavoriteToggled = onFavoriteToggled,
                onGroupLongPress = onGroupLongPress,
                comparison = comparison,
            )
        }

        if (state.recentGroups.isNotEmpty()) {
            stickyHeader(key = "header-recent") {
                SectionHeader(stringResource(R.string.group_picker_recent), headerBackground)
            }
            groupRows(
                groups = state.recentGroups,
                keyPrefix = "recent",
                state = state,
                onGroupSelected = onGroupSelected,
                onFavoriteToggled = onFavoriteToggled,
                onGroupLongPress = onGroupLongPress,
                comparison = comparison,
            )
        }

        state.faculties.forEach { faculty ->
            stickyHeader(key = "header-${faculty.name}") {
                SectionHeader(faculty.name, headerBackground, count = faculty.groups.size)
            }
            groupRows(
                groups = faculty.groups,
                keyPrefix = "group",
                state = state,
                onGroupSelected = onGroupSelected,
                onFavoriteToggled = onFavoriteToggled,
                onGroupLongPress = onGroupLongPress,
                comparison = comparison,
            )
        }
    }
}

private class ShortcutsSeen(var value: Pair<List<String>, List<String>>)

private fun LazyListScope.groupRows(
    groups: List<StudyGroup>,
    keyPrefix: String,
    state: GroupPickerUiState,
    onGroupSelected: (StudyGroup) -> Unit,
    onFavoriteToggled: ((StudyGroup) -> Unit)?,
    onGroupLongPress: ((StudyGroup) -> Unit)?,
    comparison: ComparisonPickerMarks?,
) {
    itemsIndexed(
        items = groups,
        key = { _, group -> "$keyPrefix-${group.id}" },
        contentType = { _, _ -> "group-row" },
    ) { index, group ->
        if (comparison != null) {
            CompareGroupRow(
                name = group.name,
                mark = compareMark(group.id, comparison),
                shape = BonchListDefaults.rowShape(index, groups.size),
                onClick = { onGroupSelected(group) },
                modifier = Modifier.animateItem(),
            )
        } else {
            GroupRow(
                name = group.name,
                isSelected = group.id == state.selectedGroupId,
                isFavorite = group.id in state.favoriteIds,
                shape = BonchListDefaults.rowShape(index, groups.size),
                onClick = { onGroupSelected(group) },
                onToggleFavorite = onFavoriteToggled?.let { toggle -> { toggle(group) } },
                onLongClick = onGroupLongPress?.let { press -> { press(group) } },
                modifier = Modifier.animateItem(),
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String, background: Color, count: Int? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(background)
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        if (count != null) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GroupRow(
    name: String,
    isSelected: Boolean,
    isFavorite: Boolean,
    shape: Shape,
    onClick: () -> Unit,
    onToggleFavorite: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val haptics = LocalHaptics.current
    val starLabel = stringResource(
        if (isFavorite) R.string.group_picker_favorite_remove else R.string.group_picker_favorite_add,
    )
    val toggleStar: (() -> Unit)? = onToggleFavorite?.let { toggle ->
        {
            haptics.toggle(!isFavorite)
            toggle()
        }
    }

    BonchListRow(
        shape = shape,
        onClick = onClick,
        onLongClick = onLongClick,
        onLongClickLabel = onLongClick?.let { stringResource(R.string.comparison_long_press_label) },
        containerColor = if (isSelected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentPadding = PaddingValues(
            start = 16.dp,
            end = if (toggleStar != null) 4.dp else 16.dp,
            top = 4.dp,
            bottom = 4.dp,
        ),
        modifier = modifier
            .padding(horizontal = ListInset)
            .heightIn(min = RowHeight)
            .semantics {
                role = Role.RadioButton
                selected = isSelected
                if (toggleStar != null) {
                    customActions = listOf(
                        CustomAccessibilityAction(starLabel) {
                            toggleStar()
                            true
                        },
                    )
                }
            },
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodyLarge,
            color = if (isSelected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        if (toggleStar != null) {
            IconButton(
                onClick = toggleStar,
                modifier = Modifier.clearAndSetSemantics {},
            ) {
                Icon(
                    imageVector = if (isFavorite) BonchIcons.Star else BonchIcons.StarOutline,
                    contentDescription = null,
                    tint = if (isFavorite) {
                        LocalAccentPalette.current.orange.accent
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

private sealed interface CompareMark {
    data class Selected(val colorIndex: Int) : CompareMark

    data class Unselected(val isEnabled: Boolean) : CompareMark

    data object Own : CompareMark
}

private fun compareMark(groupId: String, marks: ComparisonPickerMarks): CompareMark {
    if (groupId == marks.ownGroupId) return CompareMark.Own
    val index = marks.compared.indexOf(groupId)
    return if (index >= 0) CompareMark.Selected(index) else CompareMark.Unselected(marks.canAdd)
}

@Composable
private fun CompareGroupRow(
    name: String,
    mark: CompareMark,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val enabled = when (mark) {
        is CompareMark.Selected -> true
        is CompareMark.Unselected -> mark.isEnabled
        CompareMark.Own -> false
    }
    val inComparison = stringResource(R.string.comparison_in_comparison)
    val own = stringResource(R.string.comparison_picker_own)

    BonchListRow(
        shape = shape,
        onClick = onClick,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
        modifier = modifier
            .padding(horizontal = ListInset)
            .heightIn(min = RowHeight)
            .semantics {
                role = Role.Checkbox
                selected = mark is CompareMark.Selected
                when (mark) {
                    is CompareMark.Selected -> stateDescription = inComparison
                    CompareMark.Own -> stateDescription = own
                    is CompareMark.Unselected -> Unit
                }
            },
    ) {
        Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            when (mark) {
                is CompareMark.Selected -> Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = comparisonColors(mark.colorIndex).accent,
                )
                else -> Box(
                    modifier = Modifier
                        .size(20.dp)
                        .border(
                            width = 2.dp,
                            color = if (enabled) scheme.outline else scheme.outlineVariant,
                            shape = CircleShape,
                        ),
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) scheme.onSurface else scheme.onSurface.copy(alpha = DisabledAlpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (mark == CompareMark.Own) {
                Text(
                    text = own,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

private const val DisabledAlpha = 0.38f

@Composable
private fun GroupListSkeleton(rows: Int = 7) {
    val alpha = rememberSkeletonAlpha()
    Column(
        modifier = Modifier.padding(horizontal = ListInset, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(BonchListDefaults.RowSpacing),
    ) {
        repeat(rows) { index ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = RowHeight)
                    .clip(BonchListDefaults.rowShape(index, rows))
                    .background(
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha),
                    ),
            )
        }
    }
}
