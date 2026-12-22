package org.bonchhub.community.feature.messenger.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Create
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.feature.messenger.domain.MAX_MESSAGE_PHOTOS
import org.bonchhub.community.feature.messenger.domain.MessagePhoto
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.rememberLastNonNull
import org.bonchhub.community.feature.messenger.domain.quoteLine

const val MESSAGE_MAX_LENGTH = 4000

private const val COUNTER_VISIBLE_FROM = MESSAGE_MAX_LENGTH - 200

private val SendButtonSize = 48.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatComposer(
    state: TextFieldState,
    onSend: (String) -> Unit,
    modifier: Modifier = Modifier,
    editing: String? = null,
    onCancelEdit: () -> Unit = {},
    editingAlbum: MessagePhoto? = null,
    onAttach: (() -> Unit)? = null,
    onPasteImages: ((List<Uri>) -> Unit)? = null,
    replying: BubbleQuote? = null,
    onCancelReply: () -> Unit = {},
    focusRequester: FocusRequester? = null,
) {
    val haptics = LocalHaptics.current
    val text by remember(state) { derivedStateOf { state.text.toString() } }
    val canSend = text.isNotBlank() || (editing != null && editingAlbum != null)

    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        val banner: ComposerBanner? = when {
            editing != null -> ComposerBanner.Edit(editing, editingAlbum)
            replying != null -> ComposerBanner.Reply(replying)
            else -> null
        }
        val shown = rememberLastNonNull(banner)
        AnimatedVisibility(
            visible = banner != null,
            enter = expandVertically(BonchMotion.Expand) + fadeIn(BonchMotion.Effects),
            exit = shrinkVertically(BonchMotion.Expand) + fadeOut(BonchMotion.Effects),
        ) {
            when (shown) {
                is ComposerBanner.Edit -> EditingBanner(original = shown.original, album = shown.album, onCancel = onCancelEdit)
                is ComposerBanner.Reply -> ReplyBanner(quote = shown.quote, onCancel = onCancelReply)
                null -> Unit
            }
        }

        Row(verticalAlignment = Alignment.Bottom) {
            AnimatedVisibility(
                visible = onAttach != null && editing == null,
                enter = fadeIn(BonchMotion.Effects) + expandHorizontally(BonchMotion.Expand),
                exit = fadeOut(BonchMotion.Effects) + shrinkHorizontally(BonchMotion.Expand),
            ) {
                IconButton(
                    onClick = { onAttach?.invoke() },
                    modifier = Modifier.padding(bottom = 4.dp, end = 4.dp).size(SendButtonSize),
                ) {
                    Icon(
                        imageVector = BonchIcons.AttachFile,
                        contentDescription = stringResource(R.string.chat_action_attach),
                    )
                }
            }
            TextField(
                state = state,
                modifier = Modifier
                    .weight(1f)
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .then(
                        if (onPasteImages != null) {
                            Modifier.contentReceiver { content ->
                                if (!content.hasMediaType(MediaType.Image)) return@contentReceiver content
                                val uris = ArrayList<Uri>()
                                val rest = content.consume { item ->
                                    val uri = item.uri
                                    if (uri != null && uris.size < MAX_MESSAGE_PHOTOS) {
                                        uris += uri
                                        true
                                    } else {
                                        false
                                    }
                                }
                                if (uris.isNotEmpty()) onPasteImages(uris)
                                rest
                            }
                        } else {
                            Modifier
                        },
                    ),
                placeholder = { Text(stringResource(R.string.chat_composer_placeholder)) },
                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = 5),
                inputTransformation = {
                    if (length > MESSAGE_MAX_LENGTH) revertAllChanges()
                },
                shape = RoundedCornerShape(28.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                ),
            )

            Spacer(Modifier.width(8.dp))

            SendButton(
                isEditing = editing != null,
                enabled = canSend,
                onClick = {
                    haptics.confirm()
                    onSend(text.trim())
                    state.clearText()
                },
            )
        }

        AnimatedVisibility(
            visible = text.length >= COUNTER_VISIBLE_FROM,
            enter = expandVertically(BonchMotion.Expand) + fadeIn(BonchMotion.Effects),
            exit = shrinkVertically(BonchMotion.Expand) + fadeOut(BonchMotion.Effects),
        ) {
            Text(
                text = stringResource(R.string.chat_composer_counter, text.length, MESSAGE_MAX_LENGTH),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, top = 4.dp),
            )
        }
    }
}

@Composable
private fun SendButton(isEditing: Boolean, enabled: Boolean, onClick: () -> Unit) {
    FilledIconButton(
        onClick = { if (enabled) onClick() },
        enabled = enabled,
        modifier = Modifier.padding(bottom = 4.dp).size(SendButtonSize),
    ) {
        AnimatedContent(
            targetState = isEditing,
            transitionSpec = {
                (fadeIn(BonchMotion.Effects) + scaleIn(initialScale = 0.7f)) togetherWith
                    (fadeOut(BonchMotion.Effects) + scaleOut(targetScale = 0.7f))
            },
            label = "send-icon",
        ) { editing ->
            Icon(
                imageVector = if (editing) Icons.Default.Check else Icons.AutoMirrored.Filled.Send,
                contentDescription = stringResource(
                    if (editing) R.string.chat_action_save else R.string.chat_action_send,
                ),
            )
        }
    }
}

private sealed interface ComposerBanner {
    data class Edit(val original: String, val album: MessagePhoto?) : ComposerBanner
    data class Reply(val quote: BubbleQuote) : ComposerBanner
}

@Composable
private fun ReplyBanner(quote: BubbleQuote, onCancel: () -> Unit) {
    val reply = quote.reply
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(enabled = quote.onOpen != null) { quote.onOpen?.invoke() }
            .padding(start = 14.dp, top = 8.dp, end = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val photo = reply.photo
        if (photo != null) {
            QuoteThumbnail(photo = photo, size = 36.dp)
        } else {
            Icon(
                imageVector = BonchIcons.Reply,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = quote.author,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = quoteLine(reply).orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onCancel) {
            Icon(
                imageVector = Icons.Default.Clear,
                contentDescription = stringResource(R.string.chat_action_cancel_reply),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun EditingBanner(original: String, album: MessagePhoto?, onCancel: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(start = 14.dp, top = 8.dp, end = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (album != null) {
            AsyncImage(
                model = album.thumbnailModel,
                imageLoader = rememberMessengerImageLoader(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
        } else {
            Icon(
                imageVector = Icons.Default.Create,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(if (album != null) R.string.chat_editing_caption else R.string.chat_editing),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = original.replace('\n', ' ').ifEmpty { if (album != null) stringResource(if (album.video != null) R.string.chat_video else R.string.chat_photo) else "" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onCancel) {
            Icon(
                imageVector = Icons.Default.Clear,
                contentDescription = stringResource(R.string.chat_action_cancel_edit),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun ComposerNotice(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = NoticeMinHeight)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.width(12.dp))
            androidx.compose.material3.TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

private val NoticeMinHeight = 72.dp
