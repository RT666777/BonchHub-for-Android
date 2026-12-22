package org.bonchhub.community.feature.messenger.ui.components

import org.bonchhub.community.feature.wall.ui.components.ReactionMenuSheet
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.copyPlainText
import org.bonchhub.community.feature.messenger.domain.ChatMessage
import org.bonchhub.community.feature.messenger.domain.DeliveryState
import org.bonchhub.community.feature.messenger.domain.GroupRole
import org.bonchhub.community.feature.messenger.domain.canDeleteMessage
import org.bonchhub.community.feature.messenger.ui.chat.ChatUiState
import kotlinx.coroutines.launch

@Composable
fun ChatActionsSheet(
    uiState: ChatUiState,
    onOpenProfile: () -> Unit,
    onToggleMuted: () -> Unit,
    onToggleBlocked: () -> Unit,
    onDeleteChat: () -> Unit,
    onDismiss: () -> Unit,
    onOpenGroupInfo: () -> Unit = {},
    onLeaveGroup: () -> Unit = {},
) {
    val group = uiState.group
    if (group != null) {
        BonchActionSheet(
            title = group.title,
            onDismiss = onDismiss,
            actions = listOf(
                BonchAction(
                    icon = BonchIcons.Group,
                    label = stringResource(R.string.group_action_info),
                    onClick = onOpenGroupInfo,
                ),
                BonchAction(
                    icon = if (uiState.isChatMuted) BonchIcons.Notifications else BonchIcons.NotificationsOff,
                    label = stringResource(
                        if (uiState.isChatMuted) R.string.chat_action_unmute else R.string.chat_action_mute,
                    ),
                    onClick = onToggleMuted,
                ),
                BonchAction(
                    icon = Icons.Default.Delete,
                    label = stringResource(R.string.group_action_clear_history),
                    onClick = onDeleteChat,
                ),
                BonchAction(
                    icon = BonchIcons.Logout,
                    label = stringResource(R.string.group_action_leave),
                    isDestructive = true,
                    onClick = onLeaveGroup,
                ),
            ),
        )
        return
    }

    val actions = listOf(
        BonchAction(
            icon = Icons.Default.Person,
            label = stringResource(R.string.chat_action_open_profile),
            enabled = uiState.peer?.isDeleted == false,
            onClick = onOpenProfile,
        ),
        BonchAction(
            icon = if (uiState.isMuted) BonchIcons.Notifications else BonchIcons.NotificationsOff,
            label = stringResource(
                if (uiState.isMuted) R.string.chat_action_unmute else R.string.chat_action_mute,
            ),
            onClick = onToggleMuted,
        ),
        BonchAction(
            icon = BonchIcons.Block,
            label = stringResource(
                if (uiState.isBlocked) R.string.chat_action_unblock else R.string.chat_action_block,
            ),
            onClick = onToggleBlocked,
        ),
        BonchAction(
            icon = Icons.Default.Delete,
            label = stringResource(R.string.chat_action_delete_chat),
            isDestructive = true,
            onClick = onDeleteChat,
        ),
    )

    BonchActionSheet(
        actions = actions,
        onDismiss = onDismiss,
        title = uiState.peer?.displayName ?: stringResource(R.string.chat_title_fallback),
    )
}

@Composable
fun MessageActionsSheet(
    message: ChatMessage,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    viewerRole: GroupRole? = null,
    onRetry: (() -> Unit)? = null,
    onReply: (() -> Unit)? = null,
    onReact: ((String) -> Unit)? = null,
    chosenReaction: String? = null,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHaptics.current

    val actions = buildList {
        if (onReply != null) {
            add(
                BonchAction(
                    icon = BonchIcons.Reply,
                    label = stringResource(R.string.chat_action_reply),
                    onClick = onReply,
                ),
            )
        }
        if (message.deliveryState == DeliveryState.FAILED && onRetry != null) {
            add(
                BonchAction(
                    icon = BonchIcons.Sync,
                    label = stringResource(R.string.chat_action_retry),
                    onClick = onRetry,
                ),
            )
        }
        if (!message.isDeleted && !message.body.isNullOrBlank()) {
            add(
                BonchAction(
                    icon = BonchIcons.ContentCopy,
                    label = stringResource(R.string.chat_action_copy),
                    onClick = {
                        scope.launch { clipboard.copyPlainText(message.body.orEmpty()) }
                        haptics.confirm()
                        onDismiss()
                    },
                ),
            )
        }
        if (message.isOutgoing && !message.isDeleted && message.messageId != null) {
            add(
                BonchAction(
                    icon = Icons.Default.Create,
                    label = stringResource(R.string.chat_action_edit),
                    onClick = onEdit,
                ),
            )
        }
        if (canDeleteMessage(message, viewerRole)) {
            add(
                BonchAction(
                    icon = Icons.Default.Delete,
                    label = stringResource(R.string.chat_action_delete),
                    isDestructive = true,
                    onClick = onDelete,
                ),
            )
        }
    }

    ReactionMenuSheet(
        chosenReaction = chosenReaction,
        canReact = onReact != null,
        actions = actions,
        onReact = { emoji -> onReact?.invoke(emoji) },
        onDismiss = onDismiss,
    )
}
