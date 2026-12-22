package org.bonchhub.community.feature.feedback.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchBadge
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.feedback.domain.Suggestion
import org.bonchhub.community.feature.feedback.domain.SuggestionStatus

@Immutable
data class SuggestionStatusTint(
    val accent: Color,
    val container: Color,
    val onContainer: Color,
)

@Composable
fun SuggestionStatus?.tint(): SuggestionStatusTint {
    val palette = LocalAccentPalette.current
    return when (this) {
        SuggestionStatus.ACCEPTED -> palette.blue.let {
            SuggestionStatusTint(it.accent, it.container, it.onContainer)
        }

        SuggestionStatus.IN_PROGRESS -> palette.orange.let {
            SuggestionStatusTint(it.accent, it.container, it.onContainer)
        }

        SuggestionStatus.DONE -> palette.green.let {
            SuggestionStatusTint(it.accent, it.container, it.onContainer)
        }

        SuggestionStatus.DEFERRED -> palette.purple.let {
            SuggestionStatusTint(it.accent, it.container, it.onContainer)
        }

        SuggestionStatus.REJECTED -> SuggestionStatusTint(
            accent = MaterialTheme.colorScheme.error,
            container = MaterialTheme.colorScheme.errorContainer,
            onContainer = MaterialTheme.colorScheme.onErrorContainer,
        )

        SuggestionStatus.NEW, null -> SuggestionStatusTint(
            accent = MaterialTheme.colorScheme.onSurfaceVariant,
            container = MaterialTheme.colorScheme.surfaceContainerHighest,
            onContainer = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@get:StringRes
val SuggestionStatus.titleRes: Int
    get() = when (this) {
        SuggestionStatus.NEW -> R.string.suggestion_status_new
        SuggestionStatus.ACCEPTED -> R.string.suggestion_status_accepted
        SuggestionStatus.IN_PROGRESS -> R.string.suggestion_status_in_progress
        SuggestionStatus.DONE -> R.string.suggestion_status_done
        SuggestionStatus.REJECTED -> R.string.suggestion_status_rejected
        SuggestionStatus.DEFERRED -> R.string.suggestion_status_deferred
    }

@get:StringRes
private val SuggestionStatus.stageRes: Int
    get() = when (this) {
        SuggestionStatus.NEW -> R.string.suggestion_stage_new
        SuggestionStatus.ACCEPTED -> R.string.suggestion_stage_accepted
        SuggestionStatus.IN_PROGRESS -> R.string.suggestion_stage_in_progress
        SuggestionStatus.DONE -> R.string.suggestion_stage_done
        SuggestionStatus.REJECTED -> R.string.suggestion_stage_rejected
        SuggestionStatus.DEFERRED -> R.string.suggestion_stage_deferred
    }

@Composable
fun SuggestionStatus?.icon(): ImageVector = when (this) {
    SuggestionStatus.REJECTED -> Icons.Default.Close
    SuggestionStatus.DEFERRED -> BonchIcons.Schedule
    SuggestionStatus.DONE, SuggestionStatus.ACCEPTED, SuggestionStatus.IN_PROGRESS ->
        Icons.Default.Check

    SuggestionStatus.NEW, null -> BonchIcons.Lightbulb
}

@Composable
fun SuggestionStatusBadge(
    status: SuggestionStatus?,
    rawStatus: String,
    modifier: Modifier = Modifier,
) {
    val tint = status.tint()
    BonchBadge(
        text = status?.let { stringResource(it.titleRes) } ?: rawStatus,
        container = tint.container,
        content = tint.onContainer,
        modifier = modifier,
        leading = {
            Icon(
                imageVector = status.icon(),
                contentDescription = null,
                tint = tint.onContainer,
                modifier = Modifier.size(BadgeGlyphSize),
            )
        },
    )
}

@Composable
fun SuggestionProgressBar(suggestion: Suggestion, modifier: Modifier = Modifier) {
    val status = suggestion.status
    val offRamp = status?.takeIf { it.isOffRamp }
    val reached = suggestion.reachedPipelineIndex
    val trackTint = (offRamp ?: status).tint().accent
    val stages = SuggestionStatus.PIPELINE

    Row(modifier = modifier.fillMaxWidth()) {
        stages.forEachIndexed { index, stage ->
            StageCell(
                modifier = Modifier.weight(1f),
                label = stringResource(stage.stageRes),
                isReached = index <= reached,
                isCurrent = index == reached && offRamp == null && status != SuggestionStatus.DONE,
                icon = when {
                    index < reached || status == SuggestionStatus.DONE -> Icons.Default.Check
                    offRamp != null && index <= reached -> Icons.Default.Check
                    else -> null
                },
                trackTint = trackTint,
                hasLeftSegment = index > 0,
                hasRightSegment = index < stages.lastIndex || offRamp != null,
                isLeftFilled = index <= reached,
                isRightFilled = index < reached || (offRamp != null && index == reached),
            )
        }

        if (offRamp != null) {
            StageCell(
                modifier = Modifier.weight(1f),
                label = stringResource(offRamp.stageRes),
                isReached = true,
                isCurrent = false,
                icon = offRamp.icon(),
                trackTint = trackTint,
                hasLeftSegment = true,
                hasRightSegment = false,
                isLeftFilled = true,
                isRightFilled = false,
            )
        }
    }
}

@Composable
private fun StageCell(
    label: String,
    isReached: Boolean,
    isCurrent: Boolean,
    icon: ImageVector?,
    trackTint: Color,
    hasLeftSegment: Boolean,
    hasRightSegment: Boolean,
    isLeftFilled: Boolean,
    isRightFilled: Boolean,
    modifier: Modifier = Modifier,
) {
    val idle = MaterialTheme.colorScheme.surfaceContainerHighest

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            modifier = Modifier.fillMaxWidth().height(NodeRingSize),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Segment(
                modifier = Modifier.weight(1f),
                color = if (hasLeftSegment && isLeftFilled) trackTint else idle,
                visible = hasLeftSegment,
            )
            Node(
                isReached = isReached,
                isCurrent = isCurrent,
                icon = icon,
                trackTint = trackTint,
                idle = idle,
            )
            Segment(
                modifier = Modifier.weight(1f),
                color = if (hasRightSegment && isRightFilled) trackTint else idle,
                visible = hasRightSegment,
            )
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isReached) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Node(
    isReached: Boolean,
    isCurrent: Boolean,
    icon: ImageVector?,
    trackTint: Color,
    idle: Color,
) {
    Box(
        modifier = Modifier
            .size(NodeRingSize)
            .then(
                if (isCurrent) {
                    Modifier.border(RingWidth, trackTint.copy(alpha = RingAlpha), CircleShape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(NodeSize)
                .background(if (isReached) trackTint else idle, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.size(NodeGlyphSize),
                )
            }
        }
    }
}

@Composable
private fun Segment(color: Color, visible: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(SegmentHeight)
            .background(if (visible) color else Color.Transparent, RoundedCornerShape(50)),
    )
}

private val NodeRingSize = 34.dp
private val NodeSize = 26.dp
private val NodeGlyphSize = 14.dp
private val BadgeGlyphSize = 12.dp
private val SegmentHeight = 3.dp
private val RingWidth = 3.dp
private const val RingAlpha = 0.35f
