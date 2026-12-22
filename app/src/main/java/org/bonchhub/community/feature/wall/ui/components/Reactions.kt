package org.bonchhub.community.feature.wall.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.wall.domain.ReactionCatalog
import org.bonchhub.community.feature.wall.domain.ReactionSummary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReactionChips(
    reactions: ReactionSummary,
    canReact: Boolean,
    onToggle: (String) -> Unit,
    onAddReaction: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    borderless: Boolean = false,
) {
    val haptics = LocalHaptics.current
    val showsAdd = canReact && reactions.isEmpty
    if (reactions.isEmpty && !showsAdd) return

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        reactions.counts.forEach { reaction ->
            val selected = reaction.emoji == reactions.knownMine
            val description = stringResource(R.string.wall_reaction_chip, ReactionCatalog.display(reaction.emoji), reaction.count)
            FilterChip(
                selected = selected,
                onClick = {
                    haptics.toggle(!selected)
                    onToggle(reaction.emoji)
                },
                enabled = canReact,
                label = {
                    Text(text = ReactionCatalog.display(reaction.emoji), fontSize = if (compact) 14.sp else 16.sp)
                    AnimatedContent(
                        targetState = reaction.count,
                        transitionSpec = {
                            val up = targetState > initialState
                            (slideInVertically(BonchMotion.Slide) { if (up) it else -it } + fadeIn(BonchMotion.Effects)) togetherWith
                                (slideOutVertically(BonchMotion.Slide) { if (up) -it else it } + fadeOut(BonchMotion.Effects))
                        },
                        label = "reaction-count",
                    ) { count ->
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = if (borderless) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.secondaryContainer,
                    disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    disabledSelectedContainerColor = if (borderless) {
                        androidx.compose.ui.graphics.Color.Transparent
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                ),
                border = if (borderless) null else FilterChipDefaults.filterChipBorder(
                    enabled = canReact,
                    selected = selected,
                    disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.semantics { contentDescription = description },
            )
        }

        if (showsAdd) {
            FilterChip(
                selected = false,
                onClick = onAddReaction,
                label = {
                    Icon(
                        imageVector = BonchIcons.AddReaction,
                        contentDescription = stringResource(R.string.wall_reactions_add),
                        modifier = Modifier.size(18.dp),
                    )
                },
                border = if (borderless) null else FilterChipDefaults.filterChipBorder(enabled = true, selected = false),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReactionPicker(
    chosen: String?,
    onChoose: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val haptics = LocalHaptics.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 6.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) {
                ReactionCatalog.Quick.forEach { emoji ->
                    PickerEmoji(emoji = emoji, selected = chosen == ReactionCatalog.canonical(emoji)) {
                        haptics.tick()
                        onChoose(emoji)
                    }
                }
            }
            IconButton(onClick = { expanded = !expanded }) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = stringResource(
                        if (expanded) R.string.wall_reactions_less else R.string.wall_reactions_more,
                    ),
                    modifier = Modifier.rotate(if (expanded) 180f else 0f),
                )
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(BonchMotion.Expand) + fadeIn(BonchMotion.Effects),
            exit = shrinkVertically(BonchMotion.Expand) + fadeOut(BonchMotion.Effects),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                ReactionCatalog.Extra.forEach { emoji ->
                    PickerEmoji(emoji = emoji, selected = chosen == ReactionCatalog.canonical(emoji)) {
                        haptics.tick()
                        onChoose(emoji)
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerEmoji(emoji: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Text(text = emoji, fontSize = 24.sp)
    }
}
