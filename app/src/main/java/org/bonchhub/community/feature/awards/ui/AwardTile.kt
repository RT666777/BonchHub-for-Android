package org.bonchhub.community.feature.awards.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.awards.domain.AwardTier
import org.bonchhub.community.feature.awards.domain.UserAward
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AwardTile(
    award: UserAward,
    showsOwnerMarks: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) PRESSED_SCALE else 1f,
        animationSpec = if (pressed) BonchMotion.Effects else BonchMotion.Rebound,
        label = "tile-press",
    )
    val haptics = LocalHaptics.current
    val contentAlpha = if (showsOwnerMarks && award.isHidden) HIDDEN_ALPHA else 1f
    val description = tileDescription(award, showsOwnerMarks)

    BoxWithConstraints(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(TileShape)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick?.let {
                    {
                        haptics.confirm()
                        it()
                    }
                },
            )
            .semantics {
                contentDescription = description.first
                stateDescription = description.second
            },
    ) {
        val side = maxWidth
        AwardBackdrop(
            tier = award.award.tier,
            backdrop = award.backdrop,
            placement = AwardBackdropPlacement.TILE,
            cornerRadius = BonchListDefaults.OuterCorner,
            modifier = Modifier.fillMaxSize().alpha(contentAlpha),
        )

        val density = LocalDensity.current
        val medalSide = with(density) { (side.toPx() * MEDAL_FRACTION).roundToInt().toDp() }
        AwardMedal(
            sticker = award.award.sticker,
            playback = AwardMedalPlayback.ONCE,
            modifier = Modifier
                .align(Alignment.Center)
                .size(medalSide)
                .alpha(contentAlpha),
        )

        val serial = award.serialNumber
        val backdrop = award.backdrop
        if (serial != null && backdrop != null) {
            SerialRibbon(
                text = stringResource(R.string.awards_serial_short, serial),
                color = Color(backdrop.patternColor or (0xFF shl 24)),
                side = side,
                modifier = Modifier.alpha(contentAlpha),
            )
        }

        if (award.grantCount > 1) {
            RepeatCount(
                count = award.grantCount,
                onColour = backdrop != null,
                modifier = Modifier.align(Alignment.BottomEnd).padding(7.dp),
            )
        }

        if (showsOwnerMarks && (award.isHidden || award.isPinned)) {
            Icon(
                imageVector = if (award.isHidden) BonchIcons.VisibilityOff else ImageVector.vectorResource(R.drawable.ic_push_pin),
                contentDescription = null,
                tint = if (backdrop != null) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .size(OwnerMarkSize),
            )
        }
    }
}

@Composable
private fun SerialRibbon(text: String, color: Color, side: Dp, modifier: Modifier = Modifier) {
    val length = side * RIBBON_LENGTH
    val thickness = maxOf(16.dp, side * RIBBON_THICKNESS)
    val centre = side * RIBBON_OFFSET

    Box(
        modifier = modifier
            .layout { measurable, constraints ->
                val width = length.roundToPx()
                val height = thickness.roundToPx()
                val placeable = measurable.measure(
                    constraints.copy(minWidth = width, maxWidth = width, minHeight = height, maxHeight = height),
                )
                layout(constraints.maxWidth, constraints.maxHeight) {
                    val x = (side - centre).roundToPx() - width / 2
                    val y = centre.roundToPx() - height / 2
                    placeable.placeWithLayer(x, y) { rotationZ = 45f }
                }
            }
            .background(color.copy(alpha = RIBBON_ALPHA)),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 11.sp, stepSize = 0.5.sp),
            modifier = Modifier.padding(horizontal = length * RIBBON_LABEL_INSET),
        )
    }
}

@Composable
private fun RepeatCount(count: Int, onColour: Boolean, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.awards_repeat_count, count),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = if (onColour) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .clip(CircleShape)
            .background(
                if (onColour) Color.Black.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

@Composable
private fun tileDescription(award: UserAward, showsOwnerMarks: Boolean): Pair<String, String> {
    val parts = buildList {
        when (award.award.tier) {
            AwardTier.SPECIAL -> add(stringResource(R.string.awards_tier_special_award))
            AwardTier.LEGENDARY -> add(stringResource(R.string.awards_tier_legendary_award))
            AwardTier.COMMON -> Unit
        }
        award.serialNumber?.let { add(stringResource(R.string.awards_serial_spoken, it)) }
        if (award.grantCount > 1) add(pluralStringResource(R.plurals.awards_times, award.grantCount, award.grantCount))
        if (showsOwnerMarks && award.isPinned) add(stringResource(R.string.awards_state_pinned))
        if (showsOwnerMarks && award.isHidden) add(stringResource(R.string.awards_state_hidden))
    }
    return award.award.title to parts.joinToString(", ")
}

val TileShape = RoundedCornerShape(BonchListDefaults.OuterCorner)

private val OwnerMarkSize = 14.dp
private const val PRESSED_SCALE = 0.95f
private const val HIDDEN_ALPHA = 0.4f
private const val MEDAL_FRACTION = 0.74f
private const val RIBBON_LENGTH = 0.72f
private const val RIBBON_THICKNESS = 0.15f
private const val RIBBON_OFFSET = 0.21f
private const val RIBBON_LABEL_INSET = 0.26f
private const val RIBBON_ALPHA = 0.92f
