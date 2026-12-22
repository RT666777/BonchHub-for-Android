package org.bonchhub.community.feature.messenger.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import android.net.Uri
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.feature.messenger.domain.MAX_MESSAGE_PHOTOS
import org.bonchhub.community.feature.messenger.domain.MessagePhoto
import org.bonchhub.community.feature.messenger.domain.canDeleteMessage
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BubbleMaxWidthFraction
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.ChatDayHeader
import org.bonchhub.community.core.designsystem.component.ChatScaffold
import org.bonchhub.community.core.designsystem.component.ChatSkeleton
import org.bonchhub.community.core.designsystem.component.ErrorState
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.rememberSettled
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.formatFullDate
import org.bonchhub.community.feature.messenger.data.realtime.RealtimeState
import org.bonchhub.community.feature.messenger.domain.ChatMessage
import org.bonchhub.community.feature.messenger.domain.ChatTimelineItem
import org.bonchhub.community.feature.messenger.domain.ComposerLock
import org.bonchhub.community.feature.messenger.ui.components.ChatActionsSheet
import org.bonchhub.community.feature.messenger.ui.components.ChatComposer
import org.bonchhub.community.feature.messenger.ui.components.ComposerNotice
import org.bonchhub.community.feature.messenger.ui.components.MessageActionsSheet
import org.bonchhub.community.feature.messenger.ui.components.MessageBubble
import org.bonchhub.community.feature.messenger.ui.components.BubbleSender
import org.bonchhub.community.feature.messenger.ui.components.GroupAvatar
import org.bonchhub.community.feature.messenger.ui.components.ServiceMessageRow
import org.bonchhub.community.feature.messenger.ui.components.rememberServiceStrings
import org.bonchhub.community.feature.messenger.domain.GroupRole
import org.bonchhub.community.feature.messenger.domain.groupHeir
import org.bonchhub.community.feature.messenger.domain.serviceMessageText
import org.bonchhub.community.feature.messenger.ui.groups.GroupFailure
import org.bonchhub.community.feature.messenger.ui.groups.GroupFailureSheet
import androidx.compose.ui.res.pluralStringResource
import kotlinx.coroutines.delay
import org.bonchhub.community.feature.messenger.domain.mineOf
import org.bonchhub.community.feature.messenger.ui.components.BubbleReactions
import org.bonchhub.community.feature.messenger.ui.components.ReactorFace
import org.bonchhub.community.feature.wall.ui.components.rememberReactionDoubleTap
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.FocusRequester
import org.bonchhub.community.core.designsystem.component.avatarColorIndex
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.messenger.domain.MessageReply
import org.bonchhub.community.feature.messenger.domain.quoteOf
import org.bonchhub.community.feature.messenger.ui.components.BubbleQuote
import org.bonchhub.community.feature.messenger.ui.components.SwipeToReply
import java.time.LocalDate

private const val HISTORY_PREFETCH_DISTANCE = 6

private const val JUMP_BUTTON_THRESHOLD = 4

private enum class ChatPrompt { DELETE, BLOCK, LEAVE }

private enum class ChatPhase { ERROR, SKELETON, EMPTY, TIMELINE, PENDING }

@Composable
fun ChatRoute(
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenGroupInfo: (Long) -> Unit = {},
    viewModel: ChatViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var groupFailure by remember { mutableStateOf<GroupFailure?>(null) }
    var revealRequest by remember { mutableStateOf<RevealRequest?>(null) }
    val quoteNotFound = stringResource(R.string.chat_quote_not_found)

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResumed() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { viewModel.onPaused() }

    val failureMessages = mapOf(
        LoadError.NETWORK to stringResource(R.string.state_error_network_title),
        LoadError.UNAUTHORIZED to stringResource(R.string.state_error_unauthorized_title),
        LoadError.UNKNOWN to stringResource(R.string.state_error_unknown_title),
    )
    val photoMessages = mapOf(
        PhotoProblemKind.READ_FAILED to stringResource(R.string.chat_photo_read_failed),
        PhotoProblemKind.LIMIT to stringResource(R.string.chat_photo_limit),
        PhotoProblemKind.SAVE_FAILED to stringResource(R.string.chat_viewer_save_failed),
        PhotoProblemKind.SAVED to stringResource(R.string.chat_viewer_saved),
        PhotoProblemKind.VIDEO_UNREADABLE to stringResource(R.string.video_error_unreadable),
        PhotoProblemKind.VIDEO_TOO_LONG to stringResource(R.string.video_error_too_long),
        PhotoProblemKind.VIDEO_DISK_FULL to stringResource(R.string.video_error_disk_full),
        PhotoProblemKind.VIDEO_SAVE_FAILED to stringResource(R.string.chat_video_save_failed),
    )
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ChatEvent.Failure ->
                    failureMessages[event.error]?.let { snackbarHostState.showSnackbar(it) }

                ChatEvent.ChatDeleted -> onBack()
                ChatEvent.RemovedFromGroup -> onBack()
                is ChatEvent.GroupFailed -> groupFailure = event.failure
                is ChatEvent.PhotoProblem ->
                    photoMessages[event.problem]?.let { snackbarHostState.showSnackbar(it) }

                is ChatEvent.Reveal -> revealRequest = event.request
                ChatEvent.QuoteNotFound -> snackbarHostState.showSnackbar(quoteNotFound)
            }
        }
    }

    groupFailure?.let { failure ->
        GroupFailureSheet(failure = failure, onDismiss = { groupFailure = null })
    }

    ChatScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onOpenProfile = onOpenProfile,
        onRetryOpen = viewModel::open,
        onSend = viewModel::onSend,
        onLoadOlder = viewModel::onLoadOlder,
        onMessagesShown = viewModel::onMessagesShown,
        onStartEditing = viewModel::onStartEditing,
        onCancelEditing = viewModel::onCancelEditing,
        onDelete = viewModel::onDelete,
        onRetryMessage = viewModel::onRetry,
        onToggleBlocked = viewModel::onToggleBlocked,
        onToggleMuted = viewModel::onToggleMuted,
        onDeleteChat = viewModel::onDeleteChat,
        onOpenGroupInfo = { onOpenGroupInfo(uiState.chatId) },
        onLeaveGroup = viewModel::onLeaveGroup,
        onToggleReaction = viewModel::onToggleReaction,
        replyActions = ReplyActions(
            onStart = viewModel::onStartReply,
            onCancel = viewModel::onCancelReply,
            onReveal = viewModel::onRevealMessage,
            request = revealRequest,
        ),
        photoActions = PhotoActions(
            onPick = viewModel::onPickPhotos,
            onRemove = viewModel::onRemoveDraftPhoto,
            onMove = viewModel::onMoveDraftPhoto,
            onCancel = viewModel::onCancelPhotoDraft,
            onSend = viewModel::onSendPhotoDraft,
            onSave = viewModel::onSavePhoto,
        ),
    )
}

class ReplyActions(
    val onStart: (ChatMessage) -> Unit = {},
    val onCancel: () -> Unit = {},
    val onReveal: (Long) -> Unit = {},
    val request: RevealRequest? = null,
)

class PhotoActions(
    val onPick: (List<Uri>) -> Unit = {},
    val onRemove: (Long) -> Unit = {},
    val onMove: (Int, Int) -> Unit = { _, _ -> },
    val onCancel: () -> Unit = {},
    val onSend: (String) -> Unit = {},
    val onSave: (MessagePhoto) -> Unit = {},
)

@Composable
fun ChatScreen(
    uiState: ChatUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onRetryOpen: () -> Unit,
    onSend: (String) -> Unit,
    onLoadOlder: () -> Unit,
    onMessagesShown: () -> Unit,
    onStartEditing: (ChatMessage) -> Unit,
    onCancelEditing: () -> Unit,
    onDelete: (ChatMessage) -> Unit,
    onRetryMessage: (ChatMessage) -> Unit,
    onToggleBlocked: () -> Unit,
    onToggleMuted: () -> Unit,
    onDeleteChat: () -> Unit,
    onOpenGroupInfo: () -> Unit = {},
    onLeaveGroup: () -> Unit = {},
    onToggleReaction: (ChatMessage, String) -> Unit = { _, _ -> },
    replyActions: ReplyActions = ReplyActions(),
    photoActions: PhotoActions = PhotoActions(),
) {
    val listState = rememberLazyListState()
    val composerState = rememberTextFieldState()
    val composerFocus = remember { FocusRequester() }
    val resolveQuote = rememberQuoteResolver(uiState, onOpen = replyActions.onReveal)
    val captionState = rememberTextFieldState()
    var attachSheet by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var deletingAlbum by remember { mutableStateOf<ChatMessage?>(null) }
    val pickers = rememberPhotoPickers(onPicked = photoActions.onPick)

    val previewOpen = uiState.photoDraft != null
    LaunchedEffect(previewOpen) {
        if (previewOpen && captionState.text.isEmpty() && composerState.text.isNotEmpty()) {
            captionState.setTextAndPlaceCursorAtEnd(composerState.text.toString())
            composerState.clearText()
        }
    }
    val settled = rememberSettled(key = uiState.chatId)
    var actionsFor by remember { mutableStateOf<ChatMessage?>(null) }
    var chatActions by remember { mutableStateOf(false) }
    var prompt by remember { mutableStateOf<ChatPrompt?>(null) }

    val peer = uiState.peer
    val openProfile: (() -> Unit)? = peer
        ?.takeIf { !it.isDeleted }
        ?.userId
        ?.takeIf(String::isNotBlank)
        ?.let { userId -> { onOpenProfile(userId) } }

    LaunchedEffect(uiState.editing?.localId) {
        uiState.editing?.body?.let { composerState.setTextAndPlaceCursorAtEnd(it) }
    }
    LaunchedEffect(uiState.replyingTo?.localId) {
        if (uiState.replyingTo != null) runCatching { composerFocus.requestFocus() }
    }

    val group = uiState.group
    ChatScaffold(
        title = group?.title ?: peer?.displayName ?: if (uiState.hasSettled) {
            stringResource(R.string.chat_title_fallback)
        } else {
            ""
        },
        subtitle = chatSubtitle(uiState),
        avatar = when {
            group != null -> {
                { GroupAvatar(title = group.title, photo = group.photo, size = TitleAvatarSize) }
            }
            peer != null -> {
                {
                    BonchAvatar(
                        name = peer.displayName,
                        size = TitleAvatarSize,
                        photoUrl = peer.avatarUrl,
                    )
                }
            }
            else -> null
        },
        onTitleClick = if (group != null) onOpenGroupInfo else openProfile,
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        actions = {
            IconButton(onClick = { chatActions = true }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.chat_actions),
                )
            }
        },
        bottomBar = {
            if (uiState.hasChat) {
                when (uiState.composerLock) {
                    ComposerLock.NONE -> ChatComposer(
                        state = composerState,
                        onSend = onSend,
                        editing = uiState.editing?.let { it.body.orEmpty() },
                        editingAlbum = uiState.editing?.photos?.firstOrNull(),
                        onCancelEdit = {
                            onCancelEditing()
                            composerState.clearText()
                        },
                        onAttach = { attachSheet = true },
                        onPasteImages = photoActions.onPick,
                        replying = uiState.replyingTo?.let { target -> resolveQuote(target.senderUserId, quoteOf(target)) },
                        onCancelReply = replyActions.onCancel,
                        focusRequester = composerFocus,
                    )

                    ComposerLock.BLOCKED_BY_ME -> ComposerNotice(
                        icon = BonchIcons.Block,
                        text = stringResource(R.string.chat_blocked_notice),
                        actionLabel = stringResource(R.string.chat_action_unblock),
                        onAction = onToggleBlocked,
                    )

                    ComposerLock.PEER_DELETED -> ComposerNotice(
                        icon = BonchIcons.Block,
                        text = stringResource(R.string.chat_peer_deleted_notice),
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            val phase = when {
                uiState.openError != null -> ChatPhase.ERROR
                !uiState.hasSettled -> if (settled) ChatPhase.SKELETON else ChatPhase.PENDING
                !uiState.hasMessages -> ChatPhase.EMPTY
                else -> ChatPhase.TIMELINE
            }

            AnimatedContent(
                targetState = phase,
                transitionSpec = {
                    fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects)
                },
                label = "chat-phase",
            ) { current ->
                when (current) {
                    ChatPhase.ERROR -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        uiState.openError?.let { ErrorState(error = it, onRetry = onRetryOpen) }
                    }

                    ChatPhase.SKELETON -> ChatSkeleton()

                    ChatPhase.EMPTY -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (uiState.isGroup) {
                            MessageState(
                                icon = BonchIcons.Group,
                                title = stringResource(R.string.group_empty_title),
                                body = stringResource(R.string.group_empty_body),
                            )
                        } else {
                            MessageState(
                                icon = BonchIcons.Chat,
                                title = stringResource(R.string.chat_empty_title),
                                body = stringResource(
                                    R.string.chat_empty_body,
                                    peer?.displayName.orEmpty(),
                                ),
                            )
                        }
                    }

                    ChatPhase.TIMELINE -> ChatTimeline(
                        uiState = uiState,
                        listState = listState,
                        onLoadOlder = onLoadOlder,
                        onMessagesShown = onMessagesShown,
                        onLongPress = { actionsFor = it },
                        onRetryMessage = onRetryMessage,
                        onOpenProfile = onOpenProfile,
                        onOpenPhoto = { message, index -> viewing = message.localId to index },
                        onReply = replyActions.onStart,
                        onToggleReaction = onToggleReaction,
                        resolveQuote = resolveQuote,
                        revealRequest = replyActions.request,
                    )

                    ChatPhase.PENDING -> Box(Modifier.fillMaxSize())
                }
            }

            JumpToNewest(listState = listState, modifier = Modifier.align(Alignment.BottomEnd))
        }
    }

    actionsFor?.let { message ->
        MessageActionsSheet(
            message = message,
            onDismiss = { actionsFor = null },
            onEdit = {
                actionsFor = null
                onStartEditing(message)
            },
            onDelete = {
                actionsFor = null
                onDelete(message)
            },
            viewerRole = uiState.group?.viewerRole,
            onRetry = {
                actionsFor = null
                onRetryMessage(message)
            },
            onReply = if (uiState.canReplyTo(message)) {
                {
                    actionsFor = null
                    replyActions.onStart(message)
                }
            } else {
                null
            },
            onReact = if (uiState.canReactTo(message)) {
                { emoji -> onToggleReaction(message, emoji) }
            } else {
                null
            },
            chosenReaction = message.reactions.mineOf(uiState.currentUserId),
        )
    }

    if (attachSheet) {
        BonchActionSheet(
            actions = listOf(
                BonchAction(
                    icon = BonchIcons.Image,
                    label = stringResource(R.string.chat_attach_gallery),
                    onClick = {
                        attachSheet = false
                        pickers.gallery(MAX_MESSAGE_PHOTOS)
                    },
                ),
                BonchAction(
                    icon = BonchIcons.PhotoCamera,
                    label = stringResource(R.string.chat_attach_camera),
                    onClick = {
                        attachSheet = false
                        pickers.camera()
                    },
                ),
                BonchAction(
                    icon = BonchIcons.Videocam,
                    label = stringResource(R.string.chat_attach_video_camera),
                    onClick = {
                        attachSheet = false
                        pickers.videoCamera()
                    },
                ),
            ),
            onDismiss = { attachSheet = false },
        )
    }

    uiState.photoDraft?.let { draft ->
        PhotoSendPreview(
            draft = draft,
            caption = captionState,
            onAddMore = { pickers.gallery(MAX_MESSAGE_PHOTOS - draft.items.size) },
            onRemove = photoActions.onRemove,
            onMove = photoActions.onMove,
            onSend = {
                photoActions.onSend(captionState.text.toString())
                captionState.clearText()
            },
            onCancel = {
                if (captionState.text.isNotEmpty() && composerState.text.isEmpty()) {
                    composerState.setTextAndPlaceCursorAtEnd(captionState.text.toString())
                }
                captionState.clearText()
                photoActions.onCancel()
            },
        )
    }

    viewing?.let { (localId, index) ->
        val message = uiState.timeline.firstNotNullOfOrNull { item ->
            (item as? ChatTimelineItem.Bubble)?.message?.takeIf { it.localId == localId }
        }
        if (message == null || message.photos.isEmpty()) {
            LaunchedEffect(Unit) { viewing = null }
        } else {
            AlbumViewer(
                message = message,
                initialIndex = index,
                author = when {
                    message.isOutgoing -> stringResource(R.string.chat_viewer_you)
                    uiState.group != null -> uiState.members[message.senderUserId]?.displayName
                        ?: stringResource(R.string.chat_title_fallback)
                    else -> peer?.displayName.orEmpty()
                },
                today = uiState.today,
                savedKeys = uiState.savedPhotoKeys,
                canDelete = message.messageId != null && canDeleteMessage(message, uiState.group?.viewerRole),
                onSave = photoActions.onSave,
                onDelete = {
                    viewing = null
                    deletingAlbum = message
                },
                onDismiss = { viewing = null },
            )
        }
    }

    deletingAlbum?.let { message ->
        val single = message.photos.size == 1
        val video = single && message.photos.first().video != null
        BonchConfirmSheet(
            icon = Icons.Default.Delete,
            title = stringResource(R.string.chat_album_delete_title),
            body = stringResource(
                when {
                    uiState.isGroup && video -> R.string.chat_album_delete_body_video_group
                    video -> R.string.chat_album_delete_body_video
                    uiState.isGroup && single -> R.string.chat_album_delete_body_photo_group
                    uiState.isGroup -> R.string.chat_album_delete_body_album_group
                    single -> R.string.chat_album_delete_body_photo
                    else -> R.string.chat_album_delete_body_album
                },
            ),
            confirmLabel = stringResource(R.string.chat_viewer_delete),
            isDestructive = true,
            onConfirm = {
                deletingAlbum = null
                onDelete(message)
            },
            onDismiss = { deletingAlbum = null },
        )
    }

    if (chatActions) {
        ChatActionsSheet(
            uiState = uiState,
            onDismiss = { chatActions = false },
            onOpenProfile = {
                chatActions = false
                openProfile?.invoke()
            },
            onToggleMuted = {
                chatActions = false
                onToggleMuted()
            },
            onToggleBlocked = {
                chatActions = false
                if (uiState.isBlocked) onToggleBlocked() else prompt = ChatPrompt.BLOCK
            },
            onDeleteChat = {
                chatActions = false
                prompt = ChatPrompt.DELETE
            },
            onOpenGroupInfo = {
                chatActions = false
                onOpenGroupInfo()
            },
            onLeaveGroup = {
                chatActions = false
                prompt = ChatPrompt.LEAVE
            },
        )
    }

    when (prompt) {
        ChatPrompt.DELETE -> BonchConfirmSheet(
            icon = Icons.Default.Delete,
            title = stringResource(
                if (uiState.isGroup) R.string.group_clear_confirm_title else R.string.chat_delete_confirm_title,
            ),
            body = stringResource(
                if (uiState.isGroup) R.string.group_clear_confirm_body else R.string.chat_delete_confirm_body,
            ),
            confirmLabel = stringResource(
                if (uiState.isGroup) R.string.group_action_clear_history else R.string.chat_action_delete_chat,
            ),
            isDestructive = true,
            onConfirm = {
                prompt = null
                onDeleteChat()
            },
            onDismiss = { prompt = null },
        )

        ChatPrompt.BLOCK -> BonchConfirmSheet(
            icon = BonchIcons.Block,
            title = stringResource(R.string.chat_block_confirm_title),
            body = stringResource(R.string.chat_block_confirm_body),
            confirmLabel = stringResource(R.string.chat_action_block),
            isDestructive = true,
            onConfirm = {
                prompt = null
                onToggleBlocked()
            },
            onDismiss = { prompt = null },
        )

        ChatPrompt.LEAVE -> {
            val heir = uiState.group
                ?.takeIf { it.viewerRole == GroupRole.OWNER }
                ?.let { uiState.currentUserId?.let { me -> groupHeir(uiState.members.values.toList(), me) } }
            BonchConfirmSheet(
                icon = BonchIcons.Logout,
                title = stringResource(R.string.group_leave_confirm_title),
                body = if (heir != null) {
                    stringResource(R.string.group_leave_confirm_body_heir, uiState.group?.title.orEmpty(), heir.displayName)
                } else {
                    stringResource(R.string.group_leave_confirm_body, uiState.group?.title.orEmpty())
                },
                confirmLabel = stringResource(R.string.group_action_leave),
                isDestructive = true,
                onConfirm = {
                    prompt = null
                    onLeaveGroup()
                },
                onDismiss = { prompt = null },
            )
        }

        null -> Unit
    }
}

@Composable
private fun ChatTimeline(
    uiState: ChatUiState,
    listState: LazyListState,
    onLoadOlder: () -> Unit,
    onMessagesShown: () -> Unit,
    onLongPress: (ChatMessage) -> Unit,
    onRetryMessage: (ChatMessage) -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenPhoto: (ChatMessage, Int) -> Unit,
    onReply: (ChatMessage) -> Unit,
    onToggleReaction: (ChatMessage, String) -> Unit,
    resolveQuote: QuoteResolver,
    revealRequest: RevealRequest?,
) {
    val reversed = remember(uiState.timeline) { uiState.timeline.asReversed() }
    var highlightedKey by remember { mutableStateOf<String?>(null) }
    val faceOf = rememberReactorFaces(uiState)

    LaunchedEffect(revealRequest) {
        val request = revealRequest ?: return@LaunchedEffect
        val index = reversed.indexOfFirst { it.key == request.localId }
        if (index < 0) return@LaunchedEffect
        highlightedKey = request.localId
        listState.revealItem(index)
        delay(REVEAL_HIGHLIGHT_MILLIS)
        highlightedKey = null
    }
    val serviceStrings = rememberServiceStrings()

    val shouldLoadOlder by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - HISTORY_PREFETCH_DISTANCE
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { shouldLoadOlder }.collect { if (it) onLoadOlder() }
    }

    val newestKey = reversed.firstOrNull()?.key
    LaunchedEffect(newestKey) {
        if (newestKey == null) return@LaunchedEffect
        onMessagesShown()
        if (listState.firstVisibleItemIndex <= 2) listState.animateScrollToItem(0)
    }

    CenteredContent {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val maxBubbleWidth = maxWidth * BubbleMaxWidthFraction

            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                items(
                    items = reversed,
                    key = { it.key },
                    contentType = {
                        when (it) {
                            is ChatTimelineItem.Bubble -> "bubble"
                            is ChatTimelineItem.DayHeader -> "day"
                            is ChatTimelineItem.Service -> "service"
                        }
                    },
                ) { item ->
                    val animated = Modifier.animateItem(
                        fadeInSpec = BonchMotion.Effects,
                        placementSpec = BonchMotion.Slide,
                        fadeOutSpec = BonchMotion.Effects,
                    )
                    when (item) {
                        is ChatTimelineItem.DayHeader -> ChatDayHeader(
                            label = dayLabel(item.date, uiState.today),
                            modifier = animated,
                        )

                        is ChatTimelineItem.Bubble -> SwipeToReply(
                            enabled = uiState.canReplyTo(item.message),
                            onReply = { onReply(item.message) },
                            modifier = animated,
                        ) {
                        val canReact = uiState.canReactTo(item.message)
                        val toggle: (String) -> Unit = { emoji -> onToggleReaction(item.message, emoji) }
                        MessageBubble(
                            message = item.message,
                            position = item.position,
                            showsMeta = item.showsMeta,
                            maxWidth = maxBubbleWidth,
                            onLongPress = { onLongPress(item.message) },
                            onRetry = { onRetryMessage(item.message) },
                            onOpenPhoto = { index -> onOpenPhoto(item.message, index) },
                            uploadFractions = uiState.uploadFractions,
                            quote = item.message.replyTo?.let { reply -> resolveQuote(reply.senderUserId, reply) },
                            highlighted = highlightedKey == item.key,
                            reactions = BubbleReactions(
                                chips = item.message.reactions,
                                viewerId = uiState.currentUserId,
                                isGroup = uiState.isGroup,
                                faceOf = faceOf,
                                onToggle = toggle.takeIf { canReact },
                            ),
                            doubleTap = rememberReactionDoubleTap(
                                canReact = canReact,
                                mine = item.message.reactions.mineOf(uiState.currentUserId),
                                onToggle = toggle,
                            ).takeIf { canReact },
                            sender = if (item.inGroup && !item.message.isOutgoing) {
                                val author = uiState.members[item.message.senderUserId]
                                BubbleSender(
                                    name = author?.displayName ?: stringResource(R.string.chat_title_fallback),
                                    avatarUrl = author?.avatarUrl,
                                    showsName = item.showsSender,
                                    showsAvatar = item.showsAvatar,
                                    onOpen = author?.takeUnless { it.isDeleted }
                                        ?.let { member -> { onOpenProfile(member.userId) } },
                                )
                            } else {
                                null
                            },
                        )
                        }

                        is ChatTimelineItem.Service -> ServiceMessageRow(
                            text = serviceMessageText(
                                service = item.service,
                                actorUserId = item.message.senderUserId,
                                currentUserId = uiState.currentUserId,
                                strings = serviceStrings,
                                name = { uiState.members[it]?.displayName },
                            ),
                            service = item.service,
                            groupTitle = uiState.group?.title.orEmpty(),
                            modifier = animated,
                        )
                    }
                }

                if (uiState.isLoadingHistory) {
                    item(key = "history-loading") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun chatSubtitle(uiState: ChatUiState): String? = when {
    uiState.connection == RealtimeState.CONNECTING -> stringResource(R.string.chat_connecting)
    uiState.group != null -> pluralStringResource(
        R.plurals.group_members_count,
        uiState.group.memberCount,
        uiState.group.memberCount,
    )
    uiState.peer?.status?.isNotBlank() == true -> uiState.peer.status
    else -> null
}

@Composable
private fun JumpToNewest(
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val visible by remember {
        derivedStateOf { listState.firstVisibleItemIndex > JUMP_BUTTON_THRESHOLD }
    }
    val scope = rememberCoroutineScope()

    AnimatedVisibility(
        visible = visible,
        modifier = modifier.padding(16.dp),
        enter = fadeIn(BonchMotion.Effects) + scaleIn(initialScale = 0.8f),
        exit = fadeOut(BonchMotion.Effects) + scaleOut(targetScale = 0.8f),
    ) {
        SmallFloatingActionButton(
            onClick = { scope.launch { listState.animateScrollToItem(0) } },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Icon(
                imageVector = BonchIcons.ArrowDownward,
                contentDescription = stringResource(R.string.chat_jump_to_newest),
            )
        }
    }
}

@Composable
private fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> stringResource(R.string.chat_day_today)
    today.minusDays(1) -> stringResource(R.string.chat_day_yesterday)
    else -> formatFullDate(date)
}

private val TitleAvatarSize = 36.dp

private const val REVEAL_HIGHLIGHT_MILLIS = 900L

private suspend fun LazyListState.revealItem(index: Int) {
    if (layoutInfo.visibleItemsInfo.none { it.index == index }) scrollToItem(index)
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return
    val viewport = layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
    val target = (viewport - item.size) / 2
    val delta = (item.offset - target).toFloat()
    val movable = if (delta > 0) canScrollForward else canScrollBackward
    if (movable && delta != 0f) animateScrollBy(delta, BonchMotion.SlideScroll)
}

typealias QuoteResolver = (senderUserId: String?, reply: MessageReply) -> BubbleQuote

@Composable
private fun rememberQuoteResolver(uiState: ChatUiState, onOpen: (Long) -> Unit): QuoteResolver {
    val you = stringResource(R.string.chat_viewer_you)
    val fallback = stringResource(R.string.chat_title_fallback)
    val accent = MaterialTheme.colorScheme.primary
    val families = LocalAccentPalette.current.families
    val open by rememberUpdatedState(onOpen)
    return remember(uiState.currentUserId, uiState.members, uiState.peer, uiState.group != null, you, fallback, accent, families) {
        { senderUserId, reply ->
            val author = when {
                senderUserId == null -> ""
                senderUserId == uiState.currentUserId -> you
                uiState.group != null -> uiState.members[senderUserId]?.displayName ?: fallback
                else -> uiState.peer?.displayName ?: fallback
            }
            val colour = if (uiState.group != null && senderUserId != null && senderUserId != uiState.currentUserId) {
                families[avatarColorIndex(author, families.size)].accent
            } else {
                accent
            }
            BubbleQuote(
                reply = reply,
                author = author,
                accent = colour,
                onOpen = { open(reply.messageId) },
            )
        }
    }
}

@Composable
private fun rememberReactorFaces(uiState: ChatUiState): (String) -> ReactorFace {
    val you = stringResource(R.string.chat_viewer_you)
    val fallback = stringResource(R.string.chat_title_fallback)
    return remember(uiState.members, uiState.peer, uiState.currentUserId, you, fallback) {
        { userId ->
            val member = uiState.members[userId]
            when {
                member != null -> ReactorFace(member.displayName, member.avatarUrl)
                uiState.peer?.userId == userId -> ReactorFace(uiState.peer.displayName, uiState.peer.avatarUrl)
                userId == uiState.currentUserId -> ReactorFace(you, null)
                else -> ReactorFace(fallback, null)
            }
        }
    }
}
