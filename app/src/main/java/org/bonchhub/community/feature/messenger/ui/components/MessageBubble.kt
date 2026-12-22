package org.bonchhub.community.feature.messenger.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import org.bonchhub.community.core.ui.rememberLastNonNull
import org.bonchhub.community.feature.wall.ui.components.ReactionDoubleTap
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import org.bonchhub.community.feature.messenger.domain.MessagePhoto
import androidx.compose.ui.text.style.TextOverflow
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.avatarColorIndex
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BubblePosition
import org.bonchhub.community.core.designsystem.component.bubbleShape
import org.bonchhub.community.core.designsystem.component.bubbleTopSpacing
import org.bonchhub.community.core.ui.formatChatTime
import org.bonchhub.community.feature.messenger.domain.ChatMessage
import org.bonchhub.community.feature.messenger.domain.DeliveryState
import org.bonchhub.community.feature.username.ui.MentionText

@Composable
fun MessageBubble(
    message: ChatMessage,
    position: BubblePosition,
    showsMeta: Boolean,
    maxWidth: Dp,
    onLongPress: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    sender: BubbleSender? = null,
    onOpenPhoto: (Int) -> Unit = {},
    uploadFractions: Map<String, Float> = emptyMap(),
    quote: BubbleQuote? = null,
    highlighted: Boolean = false,
    reactions: BubbleReactions? = null,
    doubleTap: ReactionDoubleTap? = null,
) {
    val isOutgoing = message.isOutgoing
    val shape = bubbleShape(position, isOutgoing)
    val album = message.photos.takeIf { !message.isDeleted && it.isNotEmpty() }

    val container = when {
        message.isDeleted -> MaterialTheme.colorScheme.surfaceContainer
        isOutgoing -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val content = when {
        message.isDeleted -> MaterialTheme.colorScheme.onSurfaceVariant
        isOutgoing -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    val highlight by animateColorAsState(
        targetValue = if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
        animationSpec = BonchMotion.EffectsColor,
        label = "reveal-highlight",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = bubbleTopSpacing(position))
            .background(highlight, HighlightShape),
        horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (sender != null && !isOutgoing) {
            SenderAvatarSlot(sender = sender, showsMeta = showsMeta)
        }
        Column(horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start) {
            if (album != null) {
                AlbumBubble(
                    message = message,
                    photos = album,
                    position = position,
                    shape = shape,
                    container = container,
                    content = content,
                    maxWidth = maxWidth,
                    sender = sender?.takeIf { it.showsName && !isOutgoing },
                    quote = quote,
                    doubleTap = doubleTap,
                    uploadFractions = uploadFractions,
                    onOpenPhoto = { index ->
                        if (message.deliveryState == DeliveryState.FAILED) onRetry() else onOpenPhoto(index)
                    },
                    onLongPress = onLongPress,
                )
                BubbleReactionRow(reactions, isOutgoing, maxWidth)
                if (showsMeta) MessageMeta(message = message, isOutgoing = isOutgoing)
                return@Column
            }
            val quoted = quote != null && !message.isDeleted
            Column(
                modifier = Modifier
                    .widthIn(max = maxWidth)
                    .then(if (quoted) Modifier.width(IntrinsicSize.Max) else Modifier)
                    .clip(shape)
                    .background(container)
                    .then(doubleTap?.modifier ?: Modifier)
                    .combinedClickable(
                        onClick = { if (message.deliveryState == DeliveryState.FAILED) onRetry() },
                        onLongClick = onLongPress,
                        onDoubleClick = doubleTap?.onDoubleClick,
                    )
                    .padding(
                        horizontal = if (quoted) QuoteInset else 14.dp,
                        vertical = if (quoted) QuoteInset else 9.dp,
                    ),
            ) {
                val words = if (quoted) Modifier.padding(horizontal = 14.dp - QuoteInset) else Modifier
                if (sender?.showsName == true && !isOutgoing) {
                    SenderName(
                        sender = sender,
                        modifier = words.padding(top = if (quoted) 1.dp else 0.dp, bottom = if (quoted) 6.dp else 2.dp),
                    )
                }
                if (quoted && quote != null) {
                    MessageQuote(
                        quote = quote,
                        contentColor = content,
                        isOutgoing = isOutgoing,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    )
                }
                if (message.isDeleted) {
                    Text(
                        text = stringResource(R.string.chat_message_deleted),
                        style = MaterialTheme.typography.bodyLarge,
                        fontStyle = FontStyle.Italic,
                        color = content,
                        modifier = words,
                    )
                } else {
                    MentionText(
                        text = message.body.orEmpty(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = content,
                        modifier = words.padding(bottom = if (quoted) 1.dp else 0.dp),
                    )
                }
            }

            BubbleReactionRow(reactions, isOutgoing, maxWidth)
            if (showsMeta) {
                MessageMeta(message = message, isOutgoing = isOutgoing)
            }
        }
    }
}

@Composable
private fun BubbleReactionRow(reactions: BubbleReactions?, isOutgoing: Boolean, maxWidth: Dp) {
    val current = reactions?.takeIf { it.chips.isNotEmpty() }
    val shown = rememberLastNonNull(current)
    AnimatedVisibility(
        visible = current != null,
        enter = expandVertically(BonchMotion.Expand) + fadeIn(BonchMotion.Effects),
        exit = shrinkVertically(BonchMotion.Expand) + fadeOut(BonchMotion.Effects),
    ) {
        shown?.let {
            MessageReactionChips(
                reactions = it,
                isOutgoing = isOutgoing,
                maxWidth = maxWidth,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun AlbumBubble(
    message: ChatMessage,
    photos: List<MessagePhoto>,
    position: BubblePosition,
    shape: Shape,
    container: Color,
    content: Color,
    maxWidth: Dp,
    sender: BubbleSender?,
    quote: BubbleQuote?,
    doubleTap: ReactionDoubleTap?,
    uploadFractions: Map<String, Float>,
    onOpenPhoto: (Int) -> Unit,
    onLongPress: () -> Unit,
) {
    val layout = remember(photos, maxWidth) { albumLayout(photos, maxWidth - AlbumInset * 2) }
    val caption = message.body?.takeIf { it.isNotBlank() }
    val blockShape = albumBlockShape(
        position = position,
        isOutgoing = message.isOutgoing,
        squareTop = sender != null || quote != null,
        squareBottom = caption != null,
    )
    Column(
        modifier = Modifier
            .width(layout.width.dp + AlbumInset * 2)
            .clip(shape)
            .background(container)
            .then(doubleTap?.modifier ?: Modifier)
            .combinedClickable(onClick = {}, onLongClick = onLongPress, onDoubleClick = doubleTap?.onDoubleClick),
    ) {
        if (sender != null) {
            SenderName(
                sender = sender,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 7.dp, bottom = 5.dp),
            )
        }
        if (quote != null) {
            MessageQuote(
                quote = quote,
                contentColor = content,
                isOutgoing = message.isOutgoing,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = QuoteInset, end = QuoteInset, top = if (sender != null) 0.dp else QuoteInset),
            )
        }
        MessageAlbum(
            photos = photos,
            layout = layout,
            uploadFractions = uploadFractions,
            onOpen = onOpenPhoto,
            onLongPress = onLongPress,
            modifier = Modifier.padding(AlbumInset).clip(blockShape),
        )
        if (caption != null) {
            MentionText(
                text = caption,
                style = MaterialTheme.typography.bodyLarge,
                color = content,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 9.dp),
            )
        }
    }
}

@Composable
private fun SenderName(sender: BubbleSender, modifier: Modifier = Modifier) {
    val families = LocalAccentPalette.current.families
    Text(
        text = sender.name,
        style = MaterialTheme.typography.labelLarge,
        color = families[avatarColorIndex(sender.name, families.size)].accent,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.clickable(enabled = sender.onOpen != null) { sender.onOpen?.invoke() },
    )
}

@Immutable
data class BubbleSender(
    val name: String,
    val avatarUrl: String?,
    val showsName: Boolean,
    val showsAvatar: Boolean,
    val onOpen: (() -> Unit)?,
)

@Composable
private fun SenderAvatarSlot(sender: BubbleSender, showsMeta: Boolean) {
    Box(
        modifier = Modifier
            .width(AvatarSlotWidth)
            .padding(bottom = if (showsMeta) MetaLineHeight else 0.dp),
    ) {
        if (sender.showsAvatar) {
            BonchAvatar(
                name = sender.name,
                size = SenderAvatarSize,
                photoUrl = sender.avatarUrl,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = sender.onOpen != null) { sender.onOpen?.invoke() },
            )
        }
    }
}

private val SenderAvatarSize = 30.dp

private val HighlightShape = RoundedCornerShape(12.dp)

private val QuoteInset = 8.dp
private val AvatarSlotWidth = 38.dp

private val MetaLineHeight = 20.dp

@Composable
private fun MessageMeta(message: ChatMessage, isOutgoing: Boolean) {
    Row(
        modifier = Modifier.padding(top = 4.dp, start = 6.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (message.isEdited) {
            Text(
                text = stringResource(R.string.chat_message_edited),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = formatChatTime(message.sentAt),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (isOutgoing) {
            Spacer(Modifier.width(4.dp))
            DeliveryTick(message.deliveryState)
        }
    }
}

@Composable
private fun DeliveryTick(state: DeliveryState) {
    val size = Modifier.size(14.dp)
    when (state) {
        DeliveryState.PENDING -> Spacer(size)

        DeliveryState.SENT -> Icon(
            imageVector = Icons.Default.Check,
            contentDescription = stringResource(R.string.chat_state_sent),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = size,
        )

        DeliveryState.DELIVERED -> Icon(
            imageVector = BonchIcons.DoneAll,
            contentDescription = stringResource(R.string.chat_state_delivered),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = size,
        )

        DeliveryState.READ -> Icon(
            imageVector = BonchIcons.DoneAll,
            contentDescription = stringResource(R.string.chat_state_read),
            tint = MaterialTheme.colorScheme.primary,
            modifier = size,
        )

        DeliveryState.FAILED -> Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = stringResource(R.string.chat_state_failed),
            tint = MaterialTheme.colorScheme.error,
            modifier = size,
        )
    }
}
