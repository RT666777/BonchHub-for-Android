package org.bonchhub.community.feature.navigator.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.navigator.domain.Floor

val FloorSwitcherWidth = 48.dp

@Composable
fun FloorSwitcher(
    floors: List<Floor>,
    selected: Floor,
    markedFloors: Set<Floor>,
    onSelect: (Floor) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHaptics.current
    val ordered = floors.sortedByDescending(Floor::number)

    val selectedIndex = ordered.indexOf(selected).coerceAtLeast(0)
    val indicatorOffset = animateDpAsState(
        targetValue = (FloorButtonSize + FloorButtonSpacing) * selectedIndex,
        animationSpec = BonchMotion.Resize,
        label = "floorIndicator",
    )

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(FloorSwitcherWidth / 2),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 3.dp,
    ) {
        Box(
            modifier = Modifier.padding(vertical = SwitcherPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(0, indicatorOffset.value.roundToPx()) }
                    .size(FloorButtonSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )

            Column(
                modifier = Modifier.selectableGroup(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(FloorButtonSpacing),
            ) {
                for (floor in ordered) {
                    FloorButton(
                        floor = floor,
                        isSelected = floor == selected,
                        isOnRoute = floor in markedFloors,
                        onSelect = {
                            haptics.tick()
                            onSelect(floor)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FloorButton(
    floor: Floor,
    isSelected: Boolean,
    isOnRoute: Boolean,
    onSelect: () -> Unit,
) {
    val content by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = BonchMotion.EffectsColor,
        label = "floorContent",
    )

    val description = stringResource(R.string.navigator_floor, floor.number)

    Box(
        modifier = Modifier
            .size(FloorButtonSize)
            .clip(CircleShape)
            .selectable(selected = isSelected, onClick = onSelect)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.navigator_floor_short, floor.number),
            style = MaterialTheme.typography.labelLarge,
            color = content,
        )

        if (isOnRoute && !isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp)
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

private val FloorButtonSize = 40.dp

private val FloorButtonSpacing = 0.dp

private val SwitcherPadding = 4.dp
