package org.bonchhub.community.feature.messenger.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.IntrinsicSize
import coil3.compose.AsyncImage
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.messenger.domain.MessagePhoto
import org.bonchhub.community.feature.messenger.domain.MessageReply
import org.bonchhub.community.feature.messenger.domain.quoteLine
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

data class BubbleQuote(
    val reply: MessageReply,
    val author: String,
    val accent: Color,
    val onOpen: (() -> Unit)?,
)

@Composable
fun MessageQuote(
    quote: BubbleQuote,
    contentColor: Color,
    modifier: Modifier = Modifier,
    isOutgoing: Boolean = false,
) {
    val reply = quote.reply
    val line = quoteLine(reply)
    val accent = if (isOutgoing) contentColor else quote.accent
    Row(
        modifier = modifier
            .height(IntrinsicSize.Min)
            .clip(QuoteShape)
            .background(accent.copy(alpha = QuoteTintAlpha))
            .drawBehind {
                drawRect(color = accent, size = Size(QuoteBarWidth.toPx(), size.height))
            }
            .clickable(enabled = quote.onOpen != null) { quote.onOpen?.invoke() }
            .padding(start = QuoteBarWidth + 9.dp, top = 6.dp, end = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        reply.photo?.let { photo ->
            QuoteThumbnail(photo = photo, size = 34.dp)
            Spacer(Modifier.width(8.dp))
        }
        Column {
            if (quote.author.isNotEmpty()) {
                Text(
                    text = quote.author,
                    style = MaterialTheme.typography.labelLarge,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = line ?: stringResource(R.string.chat_message_deleted),
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = if (line == null) FontStyle.Italic else FontStyle.Normal,
                color = contentColor.copy(alpha = if (line == null) 0.65f else 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun QuoteThumbnail(photo: MessagePhoto, size: Dp) {
    AsyncImage(
        model = photo.thumbnailModel,
        imageLoader = rememberMessengerImageLoader(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    )
}

@Composable
fun SwipeToReply(
    enabled: Boolean,
    onReply: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        Box(modifier) { content() }
        return
    }
    val haptics = LocalHaptics.current
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val density = LocalDensity.current
    val threshold = with(density) { SwipeThreshold.toPx() }
    val limit = with(density) { SwipeLimit.toPx() }
    val reply by rememberUpdatedState(onReply)

    Box(
        modifier = modifier.pointerInput(Unit) {
            var dragged = 0f
            var armed = false
            detectHorizontalDragGestures(
                onDragStart = {
                    dragged = 0f
                    armed = false
                },
                onDragEnd = {
                    if (armed) reply()
                    scope.launch { offset.animateTo(0f, BonchMotion.Rebound) }
                },
                onDragCancel = { scope.launch { offset.animateTo(0f, BonchMotion.Rebound) } },
            ) { change, amount ->
                dragged = (dragged + amount).coerceAtMost(0f)
                val pulled = abs(dragged)
                val shown = if (pulled <= threshold) {
                    pulled
                } else {
                    threshold + (limit - threshold) * (1f - 1f / (1f + (pulled - threshold) / (limit - threshold)))
                }
                val nowArmed = pulled >= threshold
                if (nowArmed != armed) {
                    armed = nowArmed
                    if (nowArmed) haptics.threshold()
                }
                change.consume()
                scope.launch { offset.snapTo(-shown) }
            }
        },
    ) {
        val progress = (abs(offset.value) / threshold).coerceIn(0f, 1f)
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 8.dp)
                .size(32.dp)
                .graphicsLayer {
                    alpha = progress
                    scaleX = 0.6f + 0.4f * progress
                    scaleY = 0.6f + 0.4f * progress
                }
                .clip(CircleShape)
                .background(
                    if (progress >= 1f) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = BonchIcons.Reply,
                contentDescription = null,
                tint = if (progress >= 1f) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(18.dp),
            )
        }
        Box(Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }) { content() }
    }
}

private val QuoteShape = RoundedCornerShape(12.dp)
private val QuoteBarWidth = 3.dp
private const val QuoteTintAlpha = 0.1f

private val SwipeThreshold = 64.dp

private val SwipeLimit = 96.dp
