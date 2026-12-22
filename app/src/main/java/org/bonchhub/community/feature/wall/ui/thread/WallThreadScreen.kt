package org.bonchhub.community.feature.wall.ui.thread

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.ChatScaffold
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.PhotoViewer
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.copyPlainText
import org.bonchhub.community.feature.messenger.ui.components.ComposerNotice
import org.bonchhub.community.feature.wall.domain.CommentPhoto
import org.bonchhub.community.feature.wall.domain.ThreadComment
import org.bonchhub.community.feature.wall.domain.WALL_COMMENT_MAX_LENGTH
import org.bonchhub.community.feature.wall.ui.WallPhase
import org.bonchhub.community.feature.wall.ui.components.ReactionChips
import org.bonchhub.community.feature.wall.ui.components.ReactionMenuSheet
import org.bonchhub.community.feature.wall.ui.components.rememberReactionDoubleTap
import org.bonchhub.community.feature.wall.ui.components.WallPostCard
import org.bonchhub.community.feature.wall.ui.components.WallPostText
import org.bonchhub.community.feature.wall.ui.components.WallReportSheet
import org.bonchhub.community.feature.wall.ui.components.wallDateText
import org.bonchhub.community.feature.wall.ui.components.wallErrorMessage
import org.bonchhub.community.feature.wall.ui.components.wallErrorText
import kotlinx.coroutines.launch

@Composable
fun WallThreadRoute(
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onSignIn: () -> Unit,
    viewModel: WallThreadViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val reportSent = stringResource(R.string.wall_report_sent)
    val reactionFailed = stringResource(R.string.wall_error_reaction)

    LaunchedEffect(viewModel) {
        viewModel.uiEvents.collect { event ->
            when (event) {
                is WallThreadEvent.ActionFailed -> snackbarHostState.showSnackbar(wallErrorMessage(event.error, context))
                WallThreadEvent.ReportSent -> snackbarHostState.showSnackbar(reportSent)
                WallThreadEvent.PostDeleted -> onBack()
            }
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.reactionFailures.collect { error ->
            if (!error.isShownAsRateLimitAlert) snackbarHostState.showSnackbar(reactionFailed)
        }
    }

    WallThreadScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onOpenProfile = onOpenProfile,
        onSignIn = onSignIn,
        onRetry = viewModel::retry,
        onLoadHistory = viewModel::loadHistory,
        onSend = viewModel::send,
        onPickPhoto = viewModel::pickPhoto,
        onRemovePhoto = viewModel::removePhoto,
        onToggleCommentReaction = viewModel::toggleCommentReaction,
        onTogglePostReaction = viewModel::togglePostReaction,
        onDeleteComment = viewModel::deleteComment,
        onDeletePost = viewModel::deletePost,
        onReportComment = viewModel::reportComment,
        onReportPost = viewModel::reportPost,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WallThreadScreen(
    uiState: WallThreadUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    onLoadHistory: () -> Unit,
    onSend: (String) -> Boolean,
    onPickPhoto: (android.net.Uri) -> Unit,
    onRemovePhoto: () -> Unit,
    onToggleCommentReaction: (emoji: String, key: String) -> Unit,
    onTogglePostReaction: (String) -> Unit,
    onDeleteComment: (ThreadComment) -> Unit,
    onDeletePost: () -> Unit,
    onReportComment: (ThreadComment, String) -> Unit,
    onReportPost: (String) -> Unit,
) {
    val post = uiState.post
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptics = LocalHaptics.current
    val clipboard = LocalClipboard.current
    val copiedMessage = stringResource(R.string.wall_copied)

    var postMenu by rememberSaveable { mutableStateOf(false) }
    var deletingPost by rememberSaveable { mutableStateOf(false) }
    var reportingPost by rememberSaveable { mutableStateOf(false) }
    var commentMenu by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingComment by rememberSaveable { mutableStateOf<String?>(null) }
    var reportingComment by rememberSaveable { mutableStateOf<String?>(null) }
    var viewing by rememberSaveable { mutableStateOf<Pair<String, Int>?>(null) }

    val copy: (String) -> Unit = { text ->
        scope.launch { if (clipboard.copyPlainText(text)) snackbarHostState.showSnackbar(copiedMessage) }
    }
    val commentOf: (String?) -> ThreadComment? = { key -> key?.let { k -> uiState.comments.firstOrNull { it.key == k } } }

    val count = post?.commentsCount ?: 0
    val firstName = post?.author?.name?.substringBefore(' ')?.takeIf { it.isNotBlank() }

    ChatScaffold(
        title = stringResource(R.string.wall_thread_title),
        subtitle = when {
            count > 0 -> pluralStringResource(R.plurals.wall_comments, count, count)
            firstName != null -> stringResource(R.string.wall_thread_subtitle_of, firstName)
            else -> stringResource(R.string.wall_thread_subtitle)
        },
        onBack = onBack,
        avatar = post?.let { { BonchAvatar(name = it.author.name, size = 36.dp, photoUrl = it.author.avatarUrl) } },
        onTitleClick = post?.let { { onOpenProfile(it.author.userId) } },
        snackbarHostState = snackbarHostState,
        bottomBar = {
            ThreadBottomBar(
                uiState = uiState,
                onSignIn = onSignIn,
                onPickPhoto = onPickPhoto,
                onRemovePhoto = onRemovePhoto,
                onSend = { text ->
                    val sent = onSend(text)
                    if (sent) {
                        haptics.confirm()
                        scope.launch { listState.animateScrollToItem((listState.layoutInfo.totalItemsCount).coerceAtLeast(1) - 1) }
                    }
                    sent
                },
            )
        },
    ) { padding ->
        if (uiState.isPostGone) {
            MessageState(
                icon = Icons.Default.Delete,
                title = stringResource(R.string.wall_thread_gone_title),
                body = stringResource(R.string.wall_thread_gone_body),
                modifier = Modifier.padding(padding),
            )
            return@ChatScaffold
        }

        CenteredContent {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + 16.dp,
                ),
            ) {
                item(key = "post", contentType = "post") {
                    Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                        if (post != null) {
                            WallPostCard(
                                post = post,
                                now = uiState.now,
                                canReact = uiState.capabilities.canReact,
                                showsComments = false,
                                onToggleReaction = onTogglePostReaction,
                                onOpenMenu = { postMenu = true },
                                onOpenPhoto = { index -> viewing = "post" to index },
                                onOpenAuthor = { onOpenProfile(post.author.userId) },
                                collapsible = false,
                            )
                        } else {
                            Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                }

                item(key = "comments-header", contentType = "header") {
                    BonchSectionHeader(
                        text = stringResource(R.string.wall_thread_title),
                        trailing = count.takeIf { it > 0 }?.toString(),
                    )
                }

                when (uiState.phase) {
                    WallPhase.LOADING -> item(key = "comments-loading", contentType = "status") {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    WallPhase.FAILED -> item(key = "comments-failed", contentType = "status") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = uiState.failure?.let { wallErrorText(it) } ?: stringResource(R.string.wall_thread_failed),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            OutlinedButton(onClick = onRetry, modifier = Modifier.padding(top = 12.dp)) {
                                Text(stringResource(R.string.wall_retry))
                            }
                        }
                    }

                    WallPhase.LOADED -> {
                        if (uiState.canLoadHistory) {
                            item(key = "history", contentType = "status") {
                                LaunchedEffect(uiState.comments.firstOrNull()?.key) { onLoadHistory() }
                                Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                }
                            }
                        }
                        if (uiState.comments.isEmpty()) {
                            item(key = "comments-empty", contentType = "status") {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = stringResource(R.string.wall_thread_empty_title),
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    if (uiState.canComment) {
                                        Text(
                                            text = stringResource(R.string.wall_thread_empty_body),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(top = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                        items(uiState.comments, key = { it.key }, contentType = { "comment" }) { comment ->
                            CommentRow(
                                comment = comment,
                                now = uiState.now,
                                canReact = uiState.capabilities.canReact && !comment.isDeleted && comment.serverId != null,
                                onToggleReaction = { emoji -> onToggleCommentReaction(emoji, comment.key) },
                                onOpenMenu = {
                                    if (!comment.isDeleted && !comment.isPending) {
                                        haptics.tick()
                                        commentMenu = comment.key
                                    }
                                },
                                onOpenAuthor = { onOpenProfile(comment.authorUserId) },
                                onOpenPhoto = { viewing = comment.key to 0 },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }
    }

    if (postMenu && post != null) {
        val isOwn = post.isAuthoredBy(uiState.viewerId)
        ReactionMenuSheet(
            chosenReaction = post.reactions.knownMine,
            canReact = uiState.capabilities.canReact,
            onReact = onTogglePostReaction,
            onDismiss = { postMenu = false },
            actions = buildList {
                if (post.body.isNotBlank()) {
                    add(BonchAction(BonchIcons.ContentCopy, stringResource(R.string.wall_action_copy)) { copy(post.body) })
                }
                if (!isOwn && uiState.viewerId != null) {
                    add(BonchAction(BonchIcons.Flag, stringResource(R.string.wall_action_report)) { reportingPost = true })
                }
                if (uiState.capabilities.canDelete(post, uiState.viewerId)) {
                    add(
                        BonchAction(Icons.Default.Delete, stringResource(R.string.wall_action_delete), isDestructive = true) {
                            deletingPost = true
                        },
                    )
                }
            },
        )
    }

    if (deletingPost) {
        BonchConfirmSheet(
            icon = Icons.Default.Delete,
            title = stringResource(R.string.wall_delete_post_title),
            body = stringResource(R.string.wall_delete_post_body),
            confirmLabel = stringResource(R.string.wall_action_delete),
            isDestructive = true,
            onConfirm = {
                deletingPost = false
                haptics.confirm()
                onDeletePost()
            },
            onDismiss = { deletingPost = false },
        )
    }

    if (reportingPost) {
        WallReportSheet(
            placeholder = stringResource(R.string.wall_report_post_placeholder),
            footer = stringResource(R.string.wall_report_post_footer),
            onSend = onReportPost,
            onDismiss = { reportingPost = false },
        )
    }

    commentOf(commentMenu)?.let { comment ->
        val canDelete = comment.isMine || uiState.capabilities.isOwner || uiState.capabilities.isModerator
        ReactionMenuSheet(
            chosenReaction = comment.reactions.knownMine,
            canReact = uiState.capabilities.canReact && comment.serverId != null,
            onReact = { emoji -> onToggleCommentReaction(emoji, comment.key) },
            onDismiss = { commentMenu = null },
            actions = buildList {
                if (comment.body.isNotBlank()) {
                    add(BonchAction(BonchIcons.ContentCopy, stringResource(R.string.wall_action_copy)) { copy(comment.body) })
                }
                if (!comment.isMine && uiState.viewerId != null) {
                    add(BonchAction(BonchIcons.Flag, stringResource(R.string.wall_action_report)) { reportingComment = comment.key })
                }
                if (canDelete) {
                    add(
                        BonchAction(Icons.Default.Delete, stringResource(R.string.wall_action_delete), isDestructive = true) {
                            deletingComment = comment.key
                        },
                    )
                }
            },
        )
    }

    commentOf(deletingComment)?.let { comment ->
        BonchConfirmSheet(
            icon = Icons.Default.Delete,
            title = stringResource(R.string.wall_delete_comment_title),
            body = stringResource(R.string.wall_delete_comment_body),
            confirmLabel = stringResource(R.string.wall_action_delete),
            isDestructive = true,
            onConfirm = {
                deletingComment = null
                haptics.confirm()
                onDeleteComment(comment)
            },
            onDismiss = { deletingComment = null },
        )
    }

    commentOf(reportingComment)?.let { comment ->
        WallReportSheet(
            placeholder = stringResource(R.string.wall_report_comment_placeholder),
            footer = stringResource(R.string.wall_report_comment_footer),
            onSend = { description -> onReportComment(comment, description) },
            onDismiss = { reportingComment = null },
        )
    }

    viewing?.let { (source, index) ->
        val photos = if (source == "post") {
            post?.photos?.map { it.url }.orEmpty()
        } else {
            listOfNotNull(commentOf(source)?.photo?.fullModel)
        }
        if (photos.isEmpty()) {
            LaunchedEffect(source) { viewing = null }
        } else {
            PhotoViewer(
                photos = photos,
                initialIndex = index,
                onDismiss = { viewing = null },
                contentDescription = stringResource(R.string.wall_comment_photo),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CommentRow(
    comment: ThreadComment,
    now: java.time.Instant,
    canReact: Boolean,
    onToggleReaction: (String) -> Unit,
    onOpenMenu: () -> Unit,
    onOpenAuthor: () -> Unit,
    onOpenPhoto: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = when {
        comment.isDeleted -> MaterialTheme.colorScheme.surfaceContainer
        comment.isMine -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val content = if (comment.isMine && !comment.isDeleted) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val doubleTap = rememberReactionDoubleTap(canReact, comment.reactions.knownMine, onToggleReaction)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .alpha(if (comment.isPending) 0.7f else 1f),
    ) {
        BonchAvatar(
            name = comment.authorName,
            size = 36.dp,
            photoUrl = comment.authorAvatarUrl,
            modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onOpenAuthor),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp))
                    .background(container)
                    .then(doubleTap.modifier)
                    .combinedClickable(onClick = {}, onLongClick = onOpenMenu, onDoubleClick = doubleTap.onDoubleClick)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = comment.authorName,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(onClick = onOpenAuthor),
                )
                if (comment.isDeleted) {
                    Text(
                        text = stringResource(R.string.wall_comment_deleted),
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                } else {
                    comment.photo?.let { photo ->
                        CommentPhotoView(
                            photo = photo,
                            onClick = onOpenPhoto,
                            onDoubleClick = doubleTap.onDoubleClick,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    if (comment.body.isNotBlank()) {
                        WallPostText(
                            text = comment.body,
                            style = MaterialTheme.typography.bodyMedium,
                            collapsible = false,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
            Text(
                text = if (comment.isPending) stringResource(R.string.wall_comment_pending) else wallDateText(comment.createdAt, now),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, top = 2.dp),
            )
            if (!comment.isDeleted && !comment.reactions.isEmpty) {
                ReactionChips(
                    reactions = comment.reactions,
                    canReact = canReact,
                    onToggle = onToggleReaction,
                    onAddReaction = onOpenMenu,
                    compact = true,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun CommentPhotoView(
    photo: CommentPhoto,
    onClick: () -> Unit,
    onDoubleClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val width = minOf(maxWidth, 260.dp)
        val aspect = (photo.width.coerceAtLeast(1).toFloat() / photo.height.coerceAtLeast(1)).coerceIn(0.6f, 1.8f)
        AsyncImage(
            model = photo.displayModel,
            contentDescription = stringResource(R.string.wall_comment_photo),
            placeholder = (photo as? CommentPhoto.Remote)?.photo?.placeholder
                ?.let { org.bonchhub.community.feature.wall.ui.components.rememberPlaceholderPainter(it) },
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(width, width / aspect)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .combinedClickable(role = Role.Image, onDoubleClick = onDoubleClick, onClick = onClick),
        )
    }
}

@Composable
private fun ThreadBottomBar(
    uiState: WallThreadUiState,
    onSignIn: () -> Unit,
    onPickPhoto: (android.net.Uri) -> Unit,
    onRemovePhoto: () -> Unit,
    onSend: (String) -> Boolean,
) {
    when {
        uiState.isPostGone -> Unit
        uiState.canComment -> CommentComposer(
            photoDraft = uiState.photoDraft,
            onPickPhoto = onPickPhoto,
            onRemovePhoto = onRemovePhoto,
            onSend = onSend,
        )
        uiState.capabilities == org.bonchhub.community.feature.wall.domain.WallCapabilities.Unknown -> ComposerNotice(
            icon = Icons.Default.Lock,
            text = stringResource(R.string.wall_comment_loading_rights),
        )
        else -> {
            val denial = uiState.capabilities.commentDenial
            ComposerNotice(
                icon = Icons.Default.Lock,
                text = denial?.message ?: stringResource(R.string.wall_comment_denied),
                actionLabel = if (denial?.code == "sign_in") stringResource(R.string.wall_sign_in) else null,
                onAction = onSignIn.takeIf { denial?.code == "sign_in" },
            )
        }
    }
}

@Composable
private fun CommentComposer(
    photoDraft: CommentPhotoDraftState?,
    onPickPhoto: (android.net.Uri) -> Unit,
    onRemovePhoto: () -> Unit,
    onSend: (String) -> Boolean,
) {
    val state = rememberTextFieldState()
    val text by remember(state) { derivedStateOf { state.text.toString() } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(onPickPhoto)
    }
    val photoBlocks = photoDraft?.failure != null
    val canSend = (text.isNotBlank() || photoDraft != null) && !photoBlocks && text.length <= WALL_COMMENT_MAX_LENGTH

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        AnimatedVisibility(
            visible = photoDraft != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            photoDraft?.let { draft ->
                DraftPhoto(draft = draft, onRemove = onRemovePhoto, onRetry = { onPickPhoto(draft.uri.toUri()) })
            }
        }

        Row(verticalAlignment = Alignment.Bottom) {
            IconButton(
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.padding(bottom = 4.dp),
            ) {
                Icon(
                    imageVector = BonchIcons.AddPhotoAlternate,
                    contentDescription = stringResource(R.string.wall_composer_add_photo),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            TextField(
                state = state,
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.wall_comment_placeholder)) },
                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = 5),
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
            FilledIconButton(
                onClick = { if (onSend(text)) state.clearText() },
                enabled = canSend,
                modifier = Modifier.padding(bottom = 4.dp).size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(R.string.wall_comment_send),
                )
            }
        }

        if (text.length >= WALL_COMMENT_MAX_LENGTH - 100) {
            Text(
                text = stringResource(R.string.wall_composer_counter, text.length, WALL_COMMENT_MAX_LENGTH),
                style = MaterialTheme.typography.labelSmall,
                color = if (text.length > WALL_COMMENT_MAX_LENGTH) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 64.dp, top = 4.dp),
            )
        }
    }
}

@Composable
private fun DraftPhoto(draft: CommentPhotoDraftState, onRemove: () -> Unit, onRetry: () -> Unit) {
    Row(
        modifier = Modifier.padding(start = 48.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .then(if (draft.failure != null) Modifier.clickable(onClick = onRetry) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = draft.uri,
                contentDescription = stringResource(R.string.wall_comment_photo),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (draft.isUploading || draft.failure != null) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                    if (draft.isUploading) {
                        val uploading = stringResource(R.string.wall_photo_uploading)
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp).semantics { contentDescription = uploading },
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.wall_photo_retry), tint = Color.White)
                    }
                }
            }
        }
        draft.failure?.let {
            Text(
                text = wallErrorText(it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.wall_photo_remove))
        }
    }
}
