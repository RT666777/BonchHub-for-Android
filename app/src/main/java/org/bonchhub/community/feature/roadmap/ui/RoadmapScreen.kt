package org.bonchhub.community.feature.roadmap.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchBadge
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.StaleBanner
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.ui.openUrl
import org.bonchhub.community.feature.roadmap.domain.RoadmapItem
import org.bonchhub.community.feature.roadmap.domain.RoadmapMilestone
import org.bonchhub.community.feature.roadmap.domain.RoadmapRail
import org.bonchhub.community.feature.roadmap.domain.RoadmapStage
import org.bonchhub.community.feature.roadmap.domain.RoadmapTimelineEntry
import org.bonchhub.community.navigation.AppLink

@Composable
fun RoadmapRoute(
    onBack: () -> Unit,
    onOpenAppLink: (AppLink) -> Unit,
    viewModel: RoadmapViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    RoadmapScreen(
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onOpen = { target ->
            when (target) {
                is RoadmapLinkTarget.InApp -> onOpenAppLink(target.link)
                is RoadmapLinkTarget.Web -> context.openUrl(target.url)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoadmapScreen(
    uiState: RoadmapUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpen: (RoadmapLinkTarget) -> Unit,
) {
    val listState = rememberLazyListState()
    val haptics = LocalHaptics.current
    var expanded by rememberSaveable { mutableStateOf(listOf<String>()) }

    DetailScaffold(title = stringResource(R.string.roadmap_title), onBack = onBack) { padding ->
        ScrollToTopHandler(listState)

        CenteredContent(modifier = Modifier.padding(padding)) {
            PullToRefreshBox(
                isRefreshing = uiState.status.isRefreshing,
                onRefresh = {
                    haptics.threshold()
                    onRefresh()
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                val timeline = uiState.timeline
                if (timeline == null) {
                    Box(Modifier.fillMaxSize())
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
                    ) {
                        if (uiState.status.hasFailed) {
                            item(key = "stale", contentType = "stale") { StaleBanner() }
                        }
                        items(timeline, key = { it.milestone.id }, contentType = { "milestone" }) { entry ->
                            val id = entry.milestone.id
                            MilestoneBlock(
                                entry = entry,
                                isExpanded = !entry.isCollapsible || id in expanded,
                                onToggle = {
                                    expanded = if (id in expanded) expanded - id else expanded + id
                                },
                                onOpen = onOpen,
                            )
                        }
                    }
                }
            }
        }
    }
}

private object RoadmapMetrics {
    val RailWidth = 22.dp
    val RailSpacing = 10.dp
    val NodeSize = 14.dp
    val HaloSize = 24.dp
    val LineWidth = 2.dp

    val NodeGap = 5.dp

    val MilestoneSpacing = 24.dp
    val DotPitch = 6.dp
    val CardOutline = 1.5.dp
    val CardDash = 5.dp
    val CardDashGap = 4.dp
}

private data class RailColors(
    val solid: Color,
    val dashed: Color,
    val inProgress: Color,
    val latestRelease: Color,
    val page: Color,
)

@Composable
private fun rememberRailColors(): RailColors {
    val scheme = MaterialTheme.colorScheme
    val green = LocalAccentPalette.current.green.accent
    return remember(scheme, green) {
        RailColors(
            solid = scheme.outlineVariant,
            dashed = scheme.outline,
            inProgress = scheme.primary,
            latestRelease = green,
            page = scheme.surface,
        )
    }
}

@Composable
private fun MilestoneBlock(
    entry: RoadmapTimelineEntry,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    onOpen: (RoadmapLinkTarget) -> Unit,
) {
    val milestone = entry.milestone
    val colors = rememberRailColors()
    var nodeCenter by remember { mutableFloatStateOf(Float.NaN) }
    var cardBottom by remember { mutableFloatStateOf(Float.NaN) }
    val hasCard = milestone.items.isNotEmpty() || milestone.stage == RoadmapStage.IN_PROGRESS

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                if (!nodeCenter.isNaN()) drawRail(entry, nodeCenter, cardBottom.takeIf { hasCard }, colors)
            },
    ) {
        Column(
            modifier = Modifier.padding(
                start = RoadmapMetrics.RailWidth + RoadmapMetrics.RailSpacing,
                bottom = RoadmapMetrics.MilestoneSpacing,
            ),
        ) {
            MilestoneHeader(
                entry = entry,
                onFirstLineCenter = { nodeCenter = it },
            )
            if (hasCard) {
                MilestoneCard(
                    entry = entry,
                    isExpanded = isExpanded,
                    onToggle = onToggle,
                    onOpen = onOpen,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .onPlaced { cardBottom = it.positionInParent().y + it.size.height },
                )
            }
        }
    }
}

private fun DrawScope.drawRail(
    entry: RoadmapTimelineEntry,
    nodeCenter: Float,
    cardBottom: Float?,
    colors: RailColors,
) {
    val x = RoadmapMetrics.RailWidth.toPx() / 2
    val radius = RoadmapMetrics.NodeSize.toPx() / 2
    val gap = RoadmapMetrics.NodeGap.toPx()

    entry.railAbove?.let { rail -> drawSegment(rail, x, 0f, nodeCenter - radius - gap, colors) }
    val end = if (entry.isLast) cardBottom else size.height
    end?.let { drawSegment(entry.railBelow, x, nodeCenter + radius + gap, it, colors) }

    drawNode(entry, Offset(x, nodeCenter), radius, colors)
}

private fun DrawScope.drawSegment(rail: RoadmapRail, x: Float, from: Float, to: Float, colors: RailColors) {
    if (to <= from) return
    val width = RoadmapMetrics.LineWidth.toPx()
    when (rail) {
        RoadmapRail.SOLID -> drawLine(
            color = colors.solid,
            start = Offset(x, from),
            end = Offset(x, to),
            strokeWidth = width,
            cap = StrokeCap.Round,
        )
        RoadmapRail.DASHED -> drawLine(
            color = colors.dashed,
            start = Offset(x, from),
            end = Offset(x, to),
            strokeWidth = width,
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.5f, RoadmapMetrics.DotPitch.toPx())),
        )
    }
}

private fun DrawScope.drawNode(entry: RoadmapTimelineEntry, center: Offset, radius: Float, colors: RailColors) {
    when (entry.milestone.stage) {
        RoadmapStage.PLANNED -> {
            val stroke = RoadmapMetrics.LineWidth.toPx()
            drawCircle(colors.page, radius, center)
            drawCircle(colors.dashed, radius - stroke / 2, center, style = Stroke(stroke))
        }

        RoadmapStage.IN_PROGRESS -> {
            drawCircle(colors.inProgress.copy(alpha = 0.2f), RoadmapMetrics.HaloSize.toPx() / 2, center)
            drawCircle(colors.inProgress, radius, center)
        }

        RoadmapStage.RELEASED ->
            drawCircle(if (entry.isLatestRelease) colors.latestRelease else colors.dashed, radius, center)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MilestoneHeader(
    entry: RoadmapTimelineEntry,
    onFirstLineCenter: (Float) -> Unit,
) {
    val milestone = entry.milestone
    var titleTop by remember { mutableFloatStateOf(0f) }
    var lineCenter by remember { mutableFloatStateOf(Float.NaN) }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = milestone.title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (milestone.stage == RoadmapStage.RELEASED && !entry.isLatestRelease) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            onTextLayout = { layout ->
                lineCenter = (layout.getLineTop(0) + layout.getLineBottom(0)) / 2
                onFirstLineCenter(titleTop + lineCenter)
            },
            modifier = Modifier
                .semantics { heading() }
                .onPlaced {
                    titleTop = it.positionInParent().y
                    if (!lineCenter.isNaN()) onFirstLineCenter(titleTop + lineCenter)
                },
        )
        MilestoneBadge(entry)
        milestone.date?.let { date ->
            Text(
                text = date,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MilestoneBadge(entry: RoadmapTimelineEntry) {
    when {
        entry.milestone.stage == RoadmapStage.IN_PROGRESS -> BonchBadge(
            text = stringResource(R.string.roadmap_in_progress, entry.milestone.progressPercent),
            container = MaterialTheme.colorScheme.primaryContainer,
            content = MaterialTheme.colorScheme.onPrimaryContainer,
        )

        entry.isLatestRelease -> {
            val green = LocalAccentPalette.current.green
            BonchBadge(
                text = stringResource(R.string.roadmap_current),
                container = green.container,
                content = green.onContainer,
            )
        }
    }
}

@Composable
private fun MilestoneCard(
    entry: RoadmapTimelineEntry,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    onOpen: (RoadmapLinkTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val milestone = entry.milestone
    val planned = milestone.stage == RoadmapStage.PLANNED
    val dashColor = MaterialTheme.colorScheme.outline
    val tileColor = if (planned) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh

    val group = modifier
        .fillMaxWidth()
        .then(
            if (planned) {
                Modifier.drawBehind {
                    val stroke = RoadmapMetrics.CardOutline.toPx()
                    val outline = BonchListDefaults.RowShape.createOutline(
                        size.copy(width = size.width - stroke, height = size.height - stroke),
                        layoutDirection,
                        this,
                    )
                    translate(stroke / 2, stroke / 2) {
                        drawOutline(
                            outline = outline,
                            color = dashColor,
                            style = Stroke(
                                width = stroke,
                                pathEffect = PathEffect.dashPathEffect(
                                    floatArrayOf(RoadmapMetrics.CardDash.toPx(), RoadmapMetrics.CardDashGap.toPx()),
                                ),
                            ),
                        )
                    }
                }
            } else {
                Modifier
            },
        )

    if (!entry.isCollapsible) {
        Column(modifier = group, verticalArrangement = Arrangement.spacedBy(BonchListDefaults.RowSpacing)) {
            val inProgress = milestone.stage == RoadmapStage.IN_PROGRESS
            val count = milestone.items.size + if (inProgress) 1 else 0
            milestone.items.forEachIndexed { index, item ->
                ItemRow(item, BonchListDefaults.rowShape(index, count), tileColor, onOpen)
            }
            if (inProgress) {
                ProgressRow(milestone, BonchListDefaults.rowShape(count - 1, count))
            }
        }
        return
    }

    AnimatedContent(
        targetState = isExpanded,
        transitionSpec = {
            fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) using
                SizeTransform(clip = true) { _, _ -> BonchMotion.Expand }
        },
        modifier = group,
        label = "roadmap-release",
    ) { expanded ->
        Column(verticalArrangement = Arrangement.spacedBy(BonchListDefaults.RowSpacing)) {
            if (expanded) {
                val count = milestone.items.size + 1
                milestone.items.forEachIndexed { index, item ->
                    ItemRow(item, BonchListDefaults.rowShape(index, count), tileColor, onOpen)
                }
                ToggleRow(
                    label = stringResource(R.string.roadmap_collapse),
                    icon = Icons.Default.KeyboardArrowUp,
                    shape = BonchListDefaults.rowShape(count - 1, count),
                    onClick = onToggle,
                )
            } else {
                SummaryRow(milestone, onClick = onToggle)
            }
        }
    }
}

@Composable
private fun ItemRow(
    item: RoadmapItem,
    shape: Shape,
    containerColor: Color,
    onOpen: (RoadmapLinkTarget) -> Unit,
) {
    val target = remember(item.link) { roadmapLinkTarget(item.link) }
    val colors = roadmapTopicColors(item.topic)

    BonchListRow(
        shape = shape,
        containerColor = containerColor,
        onClick = target?.let { { onOpen(it) } },
    ) {
        BonchRowIcon(
            icon = ImageVector.vectorResource(roadmapGlyph(item.symbol)),
            container = colors.container,
            tint = colors.onContainer,
        )
        Spacer(Modifier.width(14.dp))
        ItemText(item)
        when (target) {
            null -> Unit
            is RoadmapLinkTarget.InApp -> {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            is RoadmapLinkTarget.Web -> {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = BonchIcons.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun RowScope.ItemText(item: RoadmapItem) {
    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (item.details.isNotBlank()) {
            Text(
                text = item.details,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ProgressRow(milestone: RoadmapMilestone, shape: Shape) {
    val caption = stringResource(R.string.roadmap_progress, milestone.progressPercent)
    BonchListRow(shape = shape, modifier = Modifier.clearAndSetSemantics { contentDescription = caption }) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LinearProgressIndicator(
                progress = { milestone.progressPercent / 100f },
                modifier = Modifier.fillMaxWidth().height(6.dp),
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SummaryRow(milestone: RoadmapMilestone, onClick: () -> Unit) {
    BonchListRow(shape = BonchListDefaults.RowShape, onClick = onClick) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = milestone.items.joinToString(" · ") { it.title },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ToggleLabel(stringResource(R.string.roadmap_show_all), Icons.Default.KeyboardArrowDown)
        }
    }
}

@Composable
private fun ToggleRow(label: String, icon: ImageVector, shape: Shape, onClick: () -> Unit) {
    BonchListRow(
        shape = shape,
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        ToggleLabel(label, icon)
    }
}

@Composable
private fun ToggleLabel(label: String, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
    }
}
