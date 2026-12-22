package org.bonchhub.community.feature.messenger.ui.chats

import androidx.compose.material.icons.filled.Favorite
import org.bonchhub.community.feature.messenger.domain.UnseenReaction
import org.bonchhub.community.feature.messenger.domain.oneLine
import org.bonchhub.community.feature.wall.domain.ReactionCatalog
import org.bonchhub.community.feature.messenger.ui.components.rememberMessengerImageLoader
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.ErrorState
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.SectionSkeleton
import org.bonchhub.community.core.designsystem.component.StatusEmojiIcon
import org.bonchhub.community.core.designsystem.component.bonchListSection
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.ui.formatChatTime
import org.bonchhub.community.core.ui.formatShortDate
import org.bonchhub.community.feature.messenger.data.MessengerRelations
import org.bonchhub.community.feature.messenger.domain.ChatSummary
import org.bonchhub.community.feature.messenger.domain.DeliveryState
import org.bonchhub.community.feature.messenger.domain.ServiceStrings
import org.bonchhub.community.feature.messenger.domain.serviceMessageText
import org.bonchhub.community.feature.messenger.domain.shortNameOf
import org.bonchhub.community.feature.messenger.ui.components.GroupAvatar
import org.bonchhub.community.feature.messenger.ui.components.rememberServiceStrings
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListSection(
    uiState: ChatListUiState,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onOpenChat: (Long) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onMute: (ChatSummary, Boolean) -> Unit,
    onDelete: (Long) -> Unit,
    onLeaveGroup: (Long) -> Unit,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHaptics.current

    var actionsFor by remember { mutableStateOf<ChatSummary?>(null) }
    var deleting by remember { mutableStateOf<ChatSummary?>(null) }
    var leaving by remember { mutableStateOf<ChatSummary?>(null) }
    val serviceStrings = rememberServiceStrings()

    if (!uiState.isSignedIn) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MessageState(
                icon = BonchIcons.Chat,
                title = stringResource(R.string.messages_signed_out_title),
                body = stringResource(R.string.messages_signed_out_body),
                action = {
                    Button(onClick = onSignIn) { Text(stringResource(R.string.messages_sign_in)) }
                },
            )
        }
        return
    }

    PullToRefreshBox(
        isRefreshing = uiState.status.isRefreshing,
        onRefresh = {
            haptics.threshold()
            onRefresh()
        },
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
            contentPadding = contentPadding,
        ) {
            when {
                uiState.chats.isNotEmpty() -> bonchListSection(
                    items = uiState.chats,
                    sectionKey = "chats",
                    key = { it.chatId },
                ) { chat, shape ->
                    ChatRow(
                        chat = chat,
                        today = uiState.today,
                        isMuted = chat.isMutedFor(uiState.relations),
                        serviceStrings = serviceStrings,
                        currentUserId = uiState.currentUserId,
                        shape = shape,
                        onClick = { onOpenChat(chat.chatId) },
                        onLongClick = { actionsFor = chat },
                    )
                }

                uiState.status.isLoading -> item(key = "skeleton") {
                    SectionSkeleton(rows = 5, showsAvatar = true)
                }

                uiState.status.error != null -> item(key = "error") {
                    ErrorState(
                        error = uiState.status.error,
                        onRetry = onRetry,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 56.dp),
                    )
                }

                uiState.hasSettled -> item(key = "empty") {
                    MessageState(
                        icon = BonchIcons.Chat,
                        title = stringResource(R.string.messages_empty_title),
                        body = stringResource(R.string.messages_empty_body),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 56.dp),
                    )
                }
            }
        }
    }

    actionsFor?.let { chat ->
        val isMuted = chat.isMutedFor(uiState.relations)
        val mute = BonchAction(
            icon = if (isMuted) BonchIcons.Notifications else BonchIcons.NotificationsOff,
            label = stringResource(
                if (isMuted) R.string.chat_action_unmute else R.string.chat_action_mute,
            ),
            onClick = {
                actionsFor = null
                onMute(chat, !isMuted)
            },
        )
        BonchActionSheet(
            title = chat.peer.displayName,
            onDismiss = { actionsFor = null },
            actions = if (chat.isGroup) {
                listOf(
                    mute,
                    BonchAction(
                        icon = BonchIcons.Logout,
                        label = stringResource(R.string.group_action_leave),
                        isDestructive = true,
                        onClick = {
                            actionsFor = null
                            leaving = chat
                        },
                    ),
                )
            } else {
                listOf(
                    mute,
                    BonchAction(
                        icon = Icons.Default.Delete,
                        label = stringResource(R.string.chat_action_delete_chat),
                        isDestructive = true,
                        onClick = {
                            actionsFor = null
                            deleting = chat
                        },
                    ),
                )
            },
        )
    }

    leaving?.let { chat ->
        BonchConfirmSheet(
            icon = BonchIcons.Logout,
            title = stringResource(R.string.group_leave_confirm_title),
            body = stringResource(R.string.group_leave_confirm_body, chat.peer.displayName),
            confirmLabel = stringResource(R.string.group_action_leave),
            isDestructive = true,
            onConfirm = {
                leaving = null
                onLeaveGroup(chat.chatId)
            },
            onDismiss = { leaving = null },
        )
    }

    deleting?.let { chat ->
        BonchConfirmSheet(
            icon = Icons.Default.Delete,
            title = stringResource(R.string.chat_delete_confirm_title),
            body = stringResource(R.string.chat_delete_confirm_body),
            confirmLabel = stringResource(R.string.chat_action_delete_chat),
            isDestructive = true,
            onConfirm = {
                deleting = null
                onDelete(chat.chatId)
            },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun ChatRow(
    chat: ChatSummary,
    today: LocalDate,
    isMuted: Boolean,
    serviceStrings: ServiceStrings,
    currentUserId: String?,
    shape: Shape,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val hasUnread = chat.unreadCount > 0

    BonchListRow(shape = shape, onClick = onClick, onLongClick = onLongClick) {
        val group = chat.group
        if (group != null) {
            GroupAvatar(title = group.title, photo = group.photo, size = AvatarSize)
        } else {
            BonchAvatar(name = chat.peer.displayName, size = AvatarSize, photoUrl = chat.peer.avatarUrl)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = chat.peer.displayName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (hasUnread) FontWeight.Medium else null,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    chat.peer.emoji?.let {
                        Spacer(Modifier.width(6.dp))
                        StatusEmojiIcon(it)
                    }
                }
                if (isMuted) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = BonchIcons.NotificationsOff,
                        contentDescription = stringResource(R.string.chat_action_unmute),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(MetaIconSize),
                    )
                }
                chat.preview?.let { preview ->
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = chatStamp(preview.sentAt, today),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.padding(top = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChatPreviewLine(
                    chat = chat,
                    serviceStrings = serviceStrings,
                    currentUserId = currentUserId,
                    modifier = Modifier.weight(1f),
                )
                if (chat.unseenReaction != null) {
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = stringResource(R.string.chat_unseen_reaction_badge),
                        tint = if (isMuted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (hasUnread) {
                    Spacer(Modifier.width(8.dp))
                    Badge(
                        containerColor = if (isMuted) {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        contentColor = if (isMuted) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        },
                    ) {
                        Text(chat.unreadCount.coerceAtMost(MAX_BADGE_COUNT).toString())
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatPreviewLine(
    chat: ChatSummary,
    serviceStrings: ServiceStrings,
    currentUserId: String?,
    modifier: Modifier = Modifier,
) {
    val preview = chat.preview ?: return
    val hasUnread = chat.unreadCount > 0
    val service = preview.service
    val unseen = chat.unseenReaction?.takeIf { it.outranks(preview.sentAt) }
    val text = when {
        unseen != null -> unseenReactionText(unseen)
        service != null -> serviceMessageText(
            service = service,
            actorUserId = preview.senderUserId,
            currentUserId = currentUserId,
            strings = serviceStrings,
            name = { chat.memberNames[it] },
        )
        preview.isDeleted -> stringResource(R.string.chat_message_deleted)
        preview.text.isBlank() -> stringResource(R.string.chat_message_empty)
        preview.isOwn -> stringResource(R.string.messages_preview_own, preview.text)
        else -> preview.text
    }
    val author = if (unseen == null && chat.isGroup && service == null && !preview.isOwn && !preview.isDeleted) {
        chat.memberNames[preview.senderUserId]?.let(::shortNameOf)
    } else {
        null
    }

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        if (preview.isOwn && service == null && unseen == null) {
            DeliveryMark(preview.deliveryState)
            Spacer(Modifier.width(4.dp))
        }
        if (author != null) {
            Text(
                text = stringResource(R.string.group_preview_author, author),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
        val photo = preview.photo?.takeIf { service == null && !preview.isDeleted && unseen == null }
        if (photo != null) {
            AsyncImage(
                model = photo.thumbnailModel,
                imageLoader = rememberMessengerImageLoader(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(PreviewPhotoSize)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = text.replace('\n', ' '),
            style = MaterialTheme.typography.bodyMedium,
            color = if (hasUnread) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            fontWeight = if (hasUnread) FontWeight.Medium else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DeliveryMark(state: DeliveryState) {
    val size = Modifier.size(MetaIconSize)
    when (state) {
        DeliveryState.PENDING -> Spacer(size)
        DeliveryState.SENT -> Icon(
            imageVector = Icons.Default.Check,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = size,
        )

        DeliveryState.DELIVERED -> Icon(
            imageVector = BonchIcons.DoneAll,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = size,
        )

        DeliveryState.READ -> Icon(
            imageVector = BonchIcons.DoneAll,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = size,
        )

        DeliveryState.FAILED -> Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = size,
        )
    }
}

@Composable
private fun chatStamp(instant: Instant, today: LocalDate): String {
    val date = instant.atZone(UniversityZone).toLocalDate()
    return when {
        date == today -> formatChatTime(instant)
        date == today.minusDays(1) -> stringResource(R.string.chat_day_yesterday)
        else -> formatShortDate(date)
    }
}

private fun ChatSummary.isMutedFor(relations: MessengerRelations): Boolean =
    isMuted || (!isGroup && relations.isMuted(peer.userId))

private const val MAX_BADGE_COUNT = 99

private val AvatarSize = 48.dp

private val PreviewPhotoSize = 18.dp

private val MetaIconSize = 14.dp

@Composable
private fun unseenReactionText(unseen: UnseenReaction): String {
    val emoji = ReactionCatalog.display(unseen.emoji)
    val body = unseen.messageBody?.let(::oneLine)?.takeIf { it.isNotEmpty() }
    return when {
        body != null -> stringResource(R.string.chat_unseen_reaction_text, emoji, body)
        unseen.photoCount > 1 -> stringResource(R.string.chat_unseen_reaction_album, emoji)
        unseen.photoCount == 1 && unseen.isVideo -> stringResource(R.string.chat_unseen_reaction_video, emoji)
        unseen.photoCount == 1 -> stringResource(R.string.chat_unseen_reaction_photo, emoji)
        else -> stringResource(R.string.chat_unseen_reaction_message, emoji)
    }
}
