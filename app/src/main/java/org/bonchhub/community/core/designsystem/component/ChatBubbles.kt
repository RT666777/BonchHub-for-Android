package org.bonchhub.community.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class BubblePosition { SINGLE, FIRST, MIDDLE, LAST }

val BubbleOuterCorner = 20.dp

val BubbleJointCorner = 6.dp

const val BubbleMaxWidthFraction = 0.78f

fun bubbleShape(position: BubblePosition, isOutgoing: Boolean): RoundedCornerShape {
    val outer = CornerSize(BubbleOuterCorner)
    val joint = CornerSize(BubbleJointCorner)
    val opensRun = position == BubblePosition.FIRST || position == BubblePosition.SINGLE
    val closesRun = position == BubblePosition.LAST || position == BubblePosition.SINGLE

    val topNear = if (opensRun) outer else joint
    val bottomNear = if (closesRun) outer else joint

    return if (isOutgoing) {
        RoundedCornerShape(
            topStart = outer,
            topEnd = topNear,
            bottomEnd = bottomNear,
            bottomStart = outer,
        )
    } else {
        RoundedCornerShape(
            topStart = topNear,
            topEnd = outer,
            bottomEnd = outer,
            bottomStart = bottomNear,
        )
    }
}

fun bubbleTopSpacing(position: BubblePosition): Dp = when (position) {
    BubblePosition.FIRST, BubblePosition.SINGLE -> 8.dp
    BubblePosition.MIDDLE, BubblePosition.LAST -> 2.dp
}

@Composable
fun ChatDayHeader(label: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(RoundedCornerShape(percent = 50))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }
}

@Composable
fun ChatSkeleton(modifier: Modifier = Modifier) {
    val alpha = rememberSkeletonAlpha()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        SkeletonBubbles.forEach { (fraction, isOutgoing) ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(SkeletonBubbleHeight)
                        .clip(bubbleShape(BubblePosition.SINGLE, isOutgoing))
                        .alpha(alpha)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                )
            }
        }
    }
}

private val SkeletonBubbles = listOf(
    0.52f to false,
    0.34f to true,
    0.68f to false,
    0.45f to true,
    0.28f to false,
)

private val SkeletonBubbleHeight = 40.dp
