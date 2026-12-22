package org.bonchhub.community.feature.navigator.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.BonchSwitchRow
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.navigator.domain.EndpointRole
import org.bonchhub.community.feature.navigator.domain.NavigatorEndpoint
import org.bonchhub.community.feature.navigator.domain.PlaceDirectory
import org.bonchhub.community.feature.navigator.domain.RouteOptions
import org.bonchhub.community.feature.navigator.domain.RouteSegment
import org.bonchhub.community.feature.navigator.domain.RouteSegmentExit
import org.bonchhub.community.feature.navigator.ui.NavigatorIntents
import org.bonchhub.community.feature.navigator.ui.NavigatorUiState
import org.bonchhub.community.feature.navigator.ui.PlaceNaming

@Composable
internal fun RouteCard(
    state: NavigatorUiState,
    directory: PlaceDirectory,
    naming: PlaceNaming,
    intents: NavigatorIntents,
    maxHeight: Dp,
    bottomInset: Dp,
    onRestingHeight: (Dp) -> Unit,
) {
    val haptics = LocalHaptics.current
    val route = state.route
    val failure = state.routeFailure?.let(naming::failure)
    val hasElevators = state.content?.map?.hasElevators == true
    val hasOutdoor = state.content?.map?.hasOutdoorPaths == true

    val title = route?.let { stringResource(R.string.navigator_route_summary, it.minutes, it.walkingMeters) }
        ?: stringResource(R.string.navigator_route_title)
    val subtitle = when {
        route != null -> state.destination?.let {
            stringResource(R.string.navigator_route_to, naming.endpointTitle(it, directory))
        }
        failure != null -> failure
        state.destination == null -> stringResource(R.string.navigator_route_need_destination)
        else -> stringResource(R.string.navigator_route_need_origin)
    }

    val hasEnds = state.origin != null && state.destination != null
    val modeTexts = RouteOptions.Mode.entries.associateWith { mode ->
        val minutes = state.minutesByMode[mode]
        ModeText(
            title = stringResource(mode.titleRes),
            summary = stringResource(mode.summaryRes),
            minutes = when {
                !hasEnds -> null
                minutes != null -> stringResource(R.string.navigator_mode_minutes, minutes)
                else -> stringResource(R.string.navigator_mode_no_path)
            },
        )
    }
    val texts = RouteTexts(
        how = stringResource(R.string.navigator_section_how),
        avoidOutdoor = stringResource(R.string.navigator_avoid_outdoor),
        avoidOutdoorSubtitle = stringResource(R.string.navigator_avoid_outdoor_subtitle),
        steps = stringResource(R.string.navigator_section_steps),
        footer = stringResource(R.string.navigator_steps_footer),
        failed = stringResource(R.string.navigator_route_failed),
    )
    val stepTexts = route?.segments?.map { segment ->
        StepText(
            instruction = naming.instruction(segment, directory),
            detail = listOfNotNull(naming.floor(segment.floor.number), naming.stepDistance(segment)).joinToString(" · "),
        )
    }.orEmpty()
    val stepIcons = route?.segments?.map { it.icon }.orEmpty()
    val warning = BonchIcons.Warning

    NavigatorCardLayout(
        maxHeight = maxHeight,
        bottomInset = bottomInset,
        onRestingHeight = onRestingHeight,
        peek = {
            CardHeader(
                title = title,
                subtitle = subtitle,
                subtitleColor = if (route == null && failure != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                onClose = intents::onCloseTopCard,
            )
            if (route != null && stepTexts.isNotEmpty()) {
                val index = state.selectedSegment.coerceIn(stepTexts.indices)
                StepPager(
                    instruction = stepTexts[index].instruction,
                    position = if (stepTexts.size > 1) {
                        stringResource(R.string.navigator_step_position, index + 1, stepTexts.size, naming.floor(route.segments[index].floor.number))
                    } else {
                        naming.floor(route.segments[index].floor.number)
                    },
                    canGoBack = index > 0,
                    canGoForward = index < stepTexts.lastIndex,
                    showsArrows = stepTexts.size > 1,
                    onBack = {
                        haptics.tick()
                        intents.onSelectSegment(index - 1)
                    },
                    onForward = {
                        haptics.tick()
                        intents.onSelectSegment(index + 1)
                    },
                )
            }
        },
        body = {
            item(key = "ends") {
                EndpointFields(
                    origin = state.origin,
                    destination = state.destination,
                    naming = naming,
                    directory = directory,
                    onEdit = intents::onEditEndpoint,
                    onSwap = intents::onSwapEndpoints,
                )
            }
            if (hasElevators) {
                modesSection(state, modeTexts, texts) { mode ->
                    haptics.tick()
                    intents.onSetRouteMode(mode)
                }
            }
            if (hasOutdoor) {
                item(key = "outdoor") {
                    BonchSwitchRow(
                        shape = BonchListDefaults.RowShape,
                        checked = state.routeOptions.avoidsOutdoor,
                        onCheckedChange = intents::onSetAvoidsOutdoor,
                        modifier = Modifier.padding(top = 12.dp),
                    ) {
                        BonchRowText(title = texts.avoidOutdoor, subtitle = texts.avoidOutdoorSubtitle)
                    }
                }
            }
            if (route != null) {
                item(key = "steps-header") { BonchSectionHeader(texts.steps) }
                stepTexts.forEachIndexed { index, step ->
                    item(key = "step-$index") {
                        Box(Modifier.padding(bottom = if (index < stepTexts.lastIndex) BonchListDefaults.RowSpacing else 0.dp)) {
                            StepRow(
                                step = step,
                                icon = stepIcons[index],
                                isSelected = index == state.selectedSegment,
                                shape = BonchListDefaults.rowShape(index, stepTexts.size),
                                onClick = {
                                    haptics.tick()
                                    intents.onSelectSegment(index)
                                },
                            )
                        }
                    }
                }
                item(key = "steps-footer") { BonchSectionFooter(texts.footer) }
            } else if (failure != null) {
                item(key = "failure-header") { BonchSectionHeader(texts.steps) }
                item(key = "failure") {
                    BonchListRow(shape = BonchListDefaults.RowShape) {
                        RowGlyph(warning, MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(16.dp))
                        BonchRowText(title = texts.failed, subtitle = failure)
                    }
                }
            }
        },
    )
}

private class ModeText(val title: String, val summary: String, val minutes: String?)

private class StepText(val instruction: String, val detail: String)

private class RouteTexts(
    val how: String,
    val avoidOutdoor: String,
    val avoidOutdoorSubtitle: String,
    val steps: String,
    val footer: String,
    val failed: String,
)

private fun LazyListScope.modesSection(
    state: NavigatorUiState,
    texts: Map<RouteOptions.Mode, ModeText>,
    routeTexts: RouteTexts,
    onSelect: (RouteOptions.Mode) -> Unit,
) {
    item(key = "modes-header") { BonchSectionHeader(routeTexts.how) }
    val modes = RouteOptions.Mode.entries
    val hasEnds = state.origin != null && state.destination != null
    modes.forEachIndexed { index, mode ->
        item(key = "mode-${mode.key}") {
            val text = texts.getValue(mode)
            val isSelected = mode == state.routeOptions.mode
            val isAvailable = !hasEnds || isSelected || state.minutesByMode.containsKey(mode)
            val content = if (isAvailable) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            Box(Modifier.padding(bottom = if (index < modes.lastIndex) BonchListDefaults.RowSpacing else 0.dp)) {
                BonchListRow(
                    shape = BonchListDefaults.rowShape(index, modes.size),
                    onClick = { onSelect(mode) }.takeIf { isAvailable && !isSelected },
                ) {
                    BonchRowText(
                        title = text.title,
                        subtitle = text.summary.takeIf { text.minutes == null },
                        titleColor = content,
                    )
                    text.minutes?.let {
                        Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.size(24.dp)) {
                        if (isSelected) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepPager(
    instruction: String,
    position: String,
    canGoBack: Boolean,
    canGoForward: Boolean,
    showsArrows: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = SheetPadding + 4.dp, end = SheetPadding - 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(instruction, style = MaterialTheme.typography.titleMedium)
            Text(position, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (showsArrows) {
            IconButton(onClick = onBack, enabled = canGoBack) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.navigator_step_previous))
            }
            IconButton(onClick = onForward, enabled = canGoForward) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.navigator_step_next))
            }
        }
    }
}

@Composable
private fun StepRow(step: StepText, icon: ImageVector, isSelected: Boolean, shape: Shape, onClick: () -> Unit) {
    val container by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = BonchMotion.EffectsColor,
        label = "stepContainer",
    )
    BonchListRow(shape = shape, onClick = onClick, containerColor = container) {
        BonchRowIcon(
            icon = icon,
            container = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
            tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(12.dp))
        BonchRowText(
            title = step.instruction,
            subtitle = step.detail,
            titleMaxLines = Int.MAX_VALUE,
            titleColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            subtitleColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val RouteSegment.icon: ImageVector
    @Composable get() = when (exit) {
        is RouteSegmentExit.Stairs -> ImageVector.vectorResource(R.drawable.ic_stairs)
        is RouteSegmentExit.Elevator -> BonchIcons.Elevator
        RouteSegmentExit.Arrival -> BonchIcons.Flag
    }

@Composable
private fun EndpointFields(
    origin: NavigatorEndpoint?,
    destination: NavigatorEndpoint?,
    naming: PlaceNaming,
    directory: PlaceDirectory,
    onEdit: (EndpointRole) -> Unit,
    onSwap: () -> Unit,
) {
    var turns by remember { mutableIntStateOf(0) }
    val rotation by animateFloatAsState(turns * 180f, BonchMotion.Effects, label = "swapRotation")

    Box(Modifier.padding(top = 4.dp)) {
        Column {
            EndpointRow(EndpointRole.ORIGIN, origin, naming, directory, BonchListDefaults.rowShape(0, 2)) { onEdit(EndpointRole.ORIGIN) }
            Spacer(Modifier.padding(top = BonchListDefaults.RowSpacing))
            EndpointRow(EndpointRole.DESTINATION, destination, naming, directory, BonchListDefaults.rowShape(1, 2)) {
                onEdit(EndpointRole.DESTINATION)
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = SwapInset)
                .size(SwapDiameter + SwapRing * 2)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
            contentAlignment = Alignment.Center,
        ) {
            FilledIconButton(
                onClick = {
                    turns++
                    onSwap()
                },
                enabled = origin != null || destination != null,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier.size(SwapDiameter),
            ) {
                Icon(
                    imageVector = BonchIcons.SwapVert,
                    contentDescription = stringResource(R.string.navigator_swap),
                    modifier = Modifier.graphicsLayer { rotationZ = rotation },
                )
            }
        }
    }
}

@Composable
private fun EndpointRow(
    role: EndpointRole,
    endpoint: NavigatorEndpoint?,
    naming: PlaceNaming,
    directory: PlaceDirectory,
    shape: Shape,
    onClick: () -> Unit,
) {
    val isOrigin = role == EndpointRole.ORIGIN
    val accent = if (isOrigin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    val container = if (isOrigin) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
    BonchListRow(
        shape = shape,
        onClick = onClick,
        contentPadding = PaddingValues(start = 16.dp, top = 14.dp, end = SwapInset + SwapDiameter + SwapRing * 2 + 8.dp, bottom = 14.dp),
    ) {
        BonchRowIcon(icon = if (isOrigin) BonchIcons.LocationOn else BonchIcons.Flag, container = container, tint = accent)
        Spacer(Modifier.width(12.dp))
        if (endpoint == null) {
            BonchRowText(
                title = stringResource(if (isOrigin) R.string.navigator_origin_placeholder else R.string.navigator_destination_placeholder),
                titleColor = MaterialTheme.colorScheme.primary,
                subtitle = stringResource(if (isOrigin) R.string.navigator_origin else R.string.navigator_destination),
            )
        } else {
            BonchRowText(
                title = naming.endpointTitle(endpoint, directory),
                subtitle = naming.endpointDetail(endpoint, directory),
            )
        }
    }
}

private val RouteOptions.Mode.titleRes: Int
    get() = when (this) {
        RouteOptions.Mode.OPTIMAL -> R.string.navigator_mode_optimal
        RouteOptions.Mode.STAIRS -> R.string.navigator_mode_stairs
        RouteOptions.Mode.ELEVATOR -> R.string.navigator_mode_elevator
    }

private val RouteOptions.Mode.summaryRes: Int
    get() = when (this) {
        RouteOptions.Mode.OPTIMAL -> R.string.navigator_mode_optimal_summary
        RouteOptions.Mode.STAIRS -> R.string.navigator_mode_stairs_summary
        RouteOptions.Mode.ELEVATOR -> R.string.navigator_mode_elevator_summary
    }

private val SwapInset = 8.dp
private val SwapDiameter = 40.dp
private val SwapRing = 3.dp
