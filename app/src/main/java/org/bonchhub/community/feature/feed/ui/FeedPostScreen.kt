package org.bonchhub.community.feature.feed.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withLink
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.feed.domain.FeedReplyAddressee
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.ChatScaffold
import org.bonchhub.community.core.designsystem.component.ErrorState
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.PhotoViewer
import org.bonchhub.community.core.designsystem.component.ViewerMedia
import org.bonchhub.community.core.ui.copyPlainText
import org.bonchhub.community.core.ui.toLoadError
import org.bonchhub.community.feature.feed.domain.FEED_REPLY_MAX_LENGTH
import org.bonchhub.community.feature.feed.domain.FeedPost
import org.bonchhub.community.feature.feed.domain.FeedPostAction
import org.bonchhub.community.feature.feed.domain.FeedPostNote
import org.bonchhub.community.feature.feed.domain.FeedPostRow
import org.bonchhub.community.feature.feed.domain.FeedReply
import org.bonchhub.community.feature.feed.domain.FeedReplyAction
import org.bonchhub.community.feature.feed.domain.FeedReplySort
import org.bonchhub.community.feature.feed.domain.FeedThreadToggle
import org.bonchhub.community.feature.feed.domain.feedPostMenu
import org.bonchhub.community.feature.feed.domain.feedReplyMenu
import org.bonchhub.community.feature.feed.domain.mention
import org.bonchhub.community.feature.wall.ui.components.ReactionMenuSheet
import org.bonchhub.community.feature.wall.ui.components.rememberReactionDoubleTap
import org.bonchhub.community.feature.wall.ui.components.WallPostText
import org.bonchhub.community.feature.wall.ui.components.WallReportSheet
import org.bonchhub.community.feature.wall.ui.components.viewerMedia
import org.bonchhub.community.feature.wall.ui.components.wallErrorMessage
import kotlinx.coroutines.launch

private sealed interface FeedPostSheet {
    data class Post(val post: FeedPost) : FeedPostSheet
    data class Reply(val reply: FeedReply) : FeedPostSheet
    data object Sort : FeedPostSheet
    data class DeletePost(val post: FeedPost) : FeedPostSheet
    data class DeleteReply(val reply: FeedReply) : FeedPostSheet
    data class ReportPost(val post: FeedPost) : FeedPostSheet
    data class ReportReply(val reply: FeedReply) : FeedPostSheet
}

@Composable
fun FeedPostRoute(
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onCompose: (Long) -> Unit,
    onSignIn: () -> Unit,
    viewModel: FeedPostViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val keyboard = LocalSoftwareKeyboardController.current

    FeedPostScreen(
        uiState = uiState,
        onBack = onBack,
        onOpenProfile = onOpenProfile,
        onCompose = onCompose,
        onSignIn = onSignIn,
        onRetry = viewModel::retry,
        onSort = viewModel::selectSort,
        onLoadMore = viewModel::loadMoreReplies,
        onToggleThread = viewModel::toggleThread,
        onOpenReplyReference = viewModel::openReplyReference,
        onAnswerTo = viewModel::answerTo,
        onReplyText = viewModel::changeReplyText,
        onSendReply = {
            keyboard?.hide()
            viewModel.sendReply()
        },
        onReplyFocused = viewModel::replyFocused,
        onTogglePostReaction = viewModel::togglePostReaction,
        onToggleReplyReaction = viewModel::toggleReplyReaction,
        onVote = viewModel::vote,
        onRetractVote = viewModel::retractVote,
        onToggleFollow = viewModel::toggleFollow,
        onDeletePost = viewModel::deletePost,
        onDeleteReply = viewModel::deleteReply,
        onReportPost = viewModel::reportPost,
        onReportReply = viewModel::reportReply,
        snackbarHostState = snackbarHostState,
        events = viewModel.uiEvents,
    )
}

@Composable
fun FeedPostScreen(
    uiState: FeedPostUiState,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onCompose: (Long) -> Unit,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    onSort: (FeedReplySort) -> Unit,
    onLoadMore: () -> Unit,
    onToggleThread: (Long) -> Unit,
    onOpenReplyReference: (Long) -> Unit,
    onAnswerTo: (FeedReply?) -> Unit,
    onReplyText: (String) -> Unit,
    onSendReply: () -> Unit,
    onReplyFocused: () -> Unit,
    onTogglePostReaction: (String) -> Unit,
    onToggleReplyReaction: (FeedReply, String) -> Unit,
    onVote: (Long) -> Unit,
    onRetractVote: () -> Unit,
    onToggleFollow: () -> Unit,
    onDeletePost: () -> Unit,
    onDeleteReply: (FeedReply) -> Unit,
    onReportPost: (String) -> Unit,
    onReportReply: (FeedReply, String) -> Unit,
    snackbarHostState: SnackbarHostState,
    events: kotlinx.coroutines.flow.Flow<FeedPostUiEvent>,
) {
    var sheet by remember { mutableStateOf<FeedPostSheet?>(null) }
    var photoViewer by remember { mutableStateOf<Pair<List<ViewerMedia>, Int>?>(null) }
    val listState = rememberLazyListState()
    val replyState = rememberTextFieldState(initialText = uiState.replyText)
    val replyFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val replyFailedMessage = stringResource(R.string.feed_reply_failed)
    val post = uiState.post
    var highlightedReply by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(replyState) {
        snapshotFlow { replyState.text.toString() }.collect(onReplyText)
    }
    LaunchedEffect(uiState.replyText) {
        if (uiState.replyText.isEmpty() && replyState.text.isNotEmpty()) replyState.clearText()
    }
    LaunchedEffect(uiState.shouldFocusReply) {
        if (uiState.shouldFocusReply) {
            replyFocus.requestFocus()
            onReplyFocused()
        }
    }
    LaunchedEffect(events) {
        events.collect { event ->
            when (event) {
                is FeedPostUiEvent.ScrollToReply -> {
                    val index = uiState.rows.indexOfFirst { it is FeedPostRow.Reply && it.reply.id == event.replyId }
                    if (index >= 0) {
                        highlightedReply = event.replyId
                        listState.animateScrollToItem(index, scrollOffset = -listState.layoutInfo.viewportSize.height / 3)
                        scope.launch {
                            delay(REPLY_HIGHLIGHT_MS)
                            if (highlightedReply == event.replyId) highlightedReply = null
                        }
                    }
                }
                is FeedPostUiEvent.Failed -> snackbarHostState.showSnackbar(wallErrorMessage(event.error, context))
                FeedPostUiEvent.ReplyFailed -> snackbarHostState.showSnackbar(replyFailedMessage)
                FeedPostUiEvent.PostDeleted -> onBack()
                FeedPostUiEvent.SignIn -> onSignIn()
                FeedPostUiEvent.FocusReply -> replyFocus.requestFocus()
            }
        }
    }

    ChatScaffold(
        title = stringResource(R.string.feed_post_title),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        bottomBar = {
            if (post?.acceptsReplies == true) {
                FeedReplyComposer(
                    state = replyState,
                    target = uiState.replyTarget,
                    sending = uiState.isSendingReply,
                    focusRequester = replyFocus,
                    onCancelTarget = { onAnswerTo(null) },
                    onSend = onSendReply,
                )
            }
        },
    ) { padding ->
        when {
            uiState.isGone -> Box(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                MessageState(
                    icon = BonchIcons.VisibilityOff,
                    title = stringResource(R.string.feed_post_gone),
                    body = stringResource(R.string.feed_post_gone_body),
                )
            }
            post == null && uiState.failure != null -> Box(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { ErrorState(error = uiState.failure.toLoadError(), onRetry = onRetry) }
            post == null -> Box(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            else -> CenteredContent(modifier = Modifier.padding(padding)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(items = uiState.rows, key = FeedPostRow::key, contentType = FeedPostRow::contentType) { row ->
                        when (row) {
                            FeedPostRow.Hero -> FeedPostHero(
                                post = post,
                                now = uiState.now,
                                onOpenMenu = { sheet = FeedPostSheet.Post(post) },
                                onReply = {
                                    onAnswerTo(null)
                                    replyFocus.requestFocus()
                                },
                                onShare = { sharePost(context, post.body) },
                                onOpenAuthor = { onOpenProfile(post.author.userId) },
                                onToggleReaction = onTogglePostReaction,
                                onVote = onVote,
                                onRetractVote = onRetractVote,
                                onOpenPhoto = { index -> photoViewer = post.photos.viewerMedia() to index },
                                follow = uiState.followsAuthor.takeIf { uiState.showsFollow },
                                followInFlight = uiState.followInFlight,
                                onToggleFollow = onToggleFollow,
                            )
                            is FeedPostRow.Header -> FeedRepliesHeader(
                                count = row.count,
                                sort = uiState.sort,
                                showsSort = row.showsSort,
                                onSort = { sheet = FeedPostSheet.Sort },
                            )
                            FeedPostRow.RepliesLoading -> Box(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                contentAlignment = Alignment.Center,
                            ) { CircularProgressIndicator(modifier = Modifier.size(28.dp)) }
                            is FeedPostRow.Note -> FeedReplyNote(
                                note = row.text,
                                onRetry = onRetry,
                                onSignIn = onSignIn,
                            )
                            is FeedPostRow.Reply -> FeedReplyRow(
                                reply = row.reply,
                                now = uiState.now,
                                nested = row.nested,
                                isAuthorOfPost = row.isAuthorOfPost,
                                highlighted = highlightedReply == row.reply.id,
                                canReact = post.capabilities.canReact,
                                canReply = post.acceptsReplies,
                                onOpenProfile = onOpenProfile,
                                onOpenReference = { reference -> onOpenReplyReference(reference.replyId) },
                                onAnswer = { onAnswerTo(row.reply) },
                                onMenu = { sheet = FeedPostSheet.Reply(row.reply) },
                                onToggleReaction = { onToggleReplyReaction(row.reply, it) },
                            )
                            is FeedPostRow.Toggle -> FeedThreadToggleRow(
                                toggle = row.toggle,
                                onClick = { onToggleThread(row.rootId) },
                            )
                            FeedPostRow.LoadingMore -> Box(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) { CircularProgressIndicator(modifier = Modifier.size(28.dp)) }
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(uiState.rows) {
        val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        if (last >= uiState.rows.lastIndex - 3) onLoadMore()
    }

    when (val current = sheet) {
        is FeedPostSheet.Post -> {
            val actions = feedPostMenu(current.post, uiState.viewerId != null, uiState.now, onPostScreen = true).map { action ->
                feedAction(action, current.post) {
                    sheet = null
                    when (action) {
                        FeedPostAction.REPLY -> replyFocus.requestFocus()
                        FeedPostAction.COPY -> scope.launch { clipboard.copyPlainText(current.post.body) }
                        FeedPostAction.EDIT -> onCompose(current.post.id)
                        FeedPostAction.DELETE -> sheet = FeedPostSheet.DeletePost(current.post)
                        FeedPostAction.REPORT -> sheet = FeedPostSheet.ReportPost(current.post)
                        FeedPostAction.NOT_INTERESTED, FeedPostAction.MUTE -> Unit
                    }
                }
            }
            ReactionMenuSheet(
                chosenReaction = current.post.reactions.knownMine,
                canReact = current.post.capabilities.canReact,
                actions = actions,
                onReact = onTogglePostReaction,
                onDismiss = { sheet = null },
            )
        }
        is FeedPostSheet.Reply -> {
            val reply = current.reply
            val actions = post?.let { feedReplyMenu(reply, it, uiState.viewerId) }.orEmpty().map { action ->
                when (action) {
                    FeedReplyAction.REPLY -> BonchAction(BonchIcons.Reply, stringResource(R.string.feed_action_reply)) {
                        sheet = null
                        onAnswerTo(reply)
                    }
                    FeedReplyAction.COPY -> BonchAction(BonchIcons.ContentCopy, stringResource(R.string.feed_action_copy)) {
                        sheet = null
                        scope.launch { clipboard.copyPlainText(reply.body) }
                    }
                    FeedReplyAction.DELETE -> BonchAction(
                        BonchIcons.Remove,
                        stringResource(R.string.feed_action_delete),
                        isDestructive = true,
                    ) { sheet = FeedPostSheet.DeleteReply(reply) }
                    FeedReplyAction.REPORT -> BonchAction(BonchIcons.Flag, stringResource(R.string.feed_action_report)) {
                        sheet = FeedPostSheet.ReportReply(reply)
                    }
                }
            }
            ReactionMenuSheet(
                chosenReaction = reply.reactions.knownMine,
                canReact = post?.capabilities?.canReact == true && !reply.isDeleted,
                actions = actions,
                onReact = { onToggleReplyReaction(reply, it) },
                onDismiss = { sheet = null },
            )
        }
        FeedPostSheet.Sort -> BonchActionSheet(
            title = stringResource(R.string.feed_sort),
            actions = FeedReplySort.entries.map { sort ->
                BonchAction(
                    icon = if (sort == uiState.sort) BonchIcons.CheckCircle else BonchIcons.Sort,
                    label = stringResource(
                        if (sort == FeedReplySort.TOP) R.string.feed_sort_top else R.string.feed_sort_recent,
                    ),
                    onClick = {
                        sheet = null
                        onSort(sort)
                    },
                )
            },
            onDismiss = { sheet = null },
        )
        is FeedPostSheet.DeletePost -> BonchConfirmSheet(
            icon = BonchIcons.Remove,
            title = stringResource(R.string.feed_delete_title),
            body = stringResource(R.string.feed_delete_body),
            confirmLabel = stringResource(R.string.feed_action_delete),
            isDestructive = true,
            onConfirm = {
                sheet = null
                onDeletePost()
            },
            onDismiss = { sheet = null },
        )
        is FeedPostSheet.DeleteReply -> BonchConfirmSheet(
            icon = BonchIcons.Remove,
            title = stringResource(R.string.feed_delete_reply_title),
            confirmLabel = stringResource(R.string.feed_action_delete),
            isDestructive = true,
            onConfirm = {
                sheet = null
                onDeleteReply(current.reply)
            },
            onDismiss = { sheet = null },
        )
        is FeedPostSheet.ReportPost -> WallReportSheet(
            placeholder = stringResource(R.string.feed_report_post_placeholder),
            footer = stringResource(R.string.feed_report_footer),
            onSend = {
                sheet = null
                onReportPost(it)
            },
            onDismiss = { sheet = null },
        )
        is FeedPostSheet.ReportReply -> WallReportSheet(
            placeholder = stringResource(R.string.feed_report_reply_placeholder),
            footer = stringResource(R.string.feed_report_footer),
            onSend = {
                sheet = null
                onReportReply(current.reply, it)
            },
            onDismiss = { sheet = null },
        )
        null -> Unit
    }

    photoViewer?.let { (photos, index) ->
        PhotoViewer(
            media = photos,
            initialIndex = index,
            onDismiss = { photoViewer = null },
            contentDescription = stringResource(R.string.wall_post_photo),
        )
    }
}

private const val REPLY_HIGHLIGHT_MS = 1_600L

@Composable
private fun FeedRepliesHeader(count: Int, sort: FeedReplySort, showsSort: Boolean, onSort: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(start = FeedMetrics.RowInset, end = 8.dp, top = 8.dp)
            .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.feed_replies_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        if (count > 0) {
            Text(
                text = countText(count),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        if (showsSort) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.feed_sort), onClick = onSort)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(if (sort == FeedReplySort.TOP) R.string.feed_sort_top_short else R.string.feed_sort_recent_short),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Icon(
                    imageVector = BonchIcons.SwapVert,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 4.dp).size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun FeedReplyNote(note: FeedPostNote, onRetry: () -> Unit, onSignIn: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (note) {
            FeedPostNote.Empty -> NoteText(stringResource(R.string.feed_no_replies))
            is FeedPostNote.EmptyClosed, is FeedPostNote.Closed -> {
                val denial = when (note) {
                    is FeedPostNote.EmptyClosed -> note.denial
                    is FeedPostNote.Closed -> note.denial
                    else -> null
                }
                val signIn = when (note) {
                    is FeedPostNote.EmptyClosed -> note.offersSignIn
                    is FeedPostNote.Closed -> note.offersSignIn
                    else -> false
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = BonchIcons.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 6.dp).size(16.dp),
                    )
                    NoteText(denial ?: stringResource(R.string.feed_replies_closed))
                }
                if (signIn) TextButton(onClick = onSignIn) { Text(stringResource(R.string.sign_in_submit)) }
            }
            is FeedPostNote.RepliesFailed -> {
                NoteText(stringResource(R.string.feed_replies_failed))
                OutlinedButton(onClick = onRetry, modifier = Modifier.padding(top = 10.dp)) {
                    Text(stringResource(R.string.action_retry))
                }
            }
        }
    }
}

@Composable
private fun NoteText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeedReplyRow(
    reply: FeedReply,
    now: java.time.Instant,
    nested: Boolean,
    isAuthorOfPost: Boolean,
    highlighted: Boolean,
    canReact: Boolean,
    canReply: Boolean,
    onOpenProfile: (String) -> Unit,
    onOpenReference: (FeedReplyAddressee) -> Unit,
    onAnswer: () -> Unit,
    onMenu: () -> Unit,
    onToggleReaction: (String) -> Unit,
) {
    val haptics = LocalHaptics.current
    val menuLabel = stringResource(R.string.feed_reply_actions)
    val doubleTap = rememberReactionDoubleTap(canReact && !reply.isDeleted, reply.reactions.knownMine, onToggleReaction)
    val tint by animateColorAsState(
        targetValue = if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent,
        animationSpec = BonchMotion.EffectsColor,
        label = "reply-highlight",
    )
    val linkColor = MaterialTheme.colorScheme.primary
    val leading = reply.replyTo?.let { addressee ->
        remember(addressee, linkColor) {
            buildAnnotatedString {
                withLink(
                    LinkAnnotation.Clickable(
                        tag = "reply-${addressee.replyId}",
                        styles = TextLinkStyles(SpanStyle(color = linkColor, fontWeight = FontWeight.Medium)),
                        linkInteractionListener = { onOpenReference(addressee) },
                    ),
                ) { append(addressee.mention) }
            }
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(tint)
            .then(doubleTap.modifier)
            .combinedClickable(
                interactionSource = null,
                indication = null,
                onClick = {},
                onLongClick = {
                    haptics.tick()
                    onMenu()
                },
                onLongClickLabel = menuLabel,
                onDoubleClick = doubleTap.onDoubleClick,
            )
            .semantics { customActions = listOf(CustomAccessibilityAction(menuLabel) { onMenu(); true }) }
            .padding(
                start = if (nested) FeedMetrics.TextLeading else FeedMetrics.RowInset,
                end = FeedMetrics.RowInset,
                top = if (nested) 4.dp else 16.dp,
                bottom = 4.dp,
            ),
    ) {
        Box(modifier = Modifier.width(if (nested) FeedMetrics.ReplyAvatar else FeedMetrics.Avatar)) {
            FeedAuthorAvatar(
                author = reply.author,
                size = FeedMetrics.ReplyAvatar,
                onOpen = { onOpenProfile(reply.author.userId) },
            )
        }
        Spacer(Modifier.width(FeedMetrics.ColumnSpacing))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (nested) 2.dp else 4.dp)) {
            FeedAuthorLine(
                author = reply.author,
                time = feedRelativeText(reply.createdAt, now),
                isPostAuthor = isAuthorOfPost,
                onOpenMenu = onMenu.takeUnless { reply.isDeleted },
            )
            if (reply.isDeleted) {
                Text(
                    text = stringResource(R.string.feed_reply_deleted),
                    style = MaterialTheme.typography.bodyLarge,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                WallPostText(
                    text = reply.body,
                    collapsible = false,
                    leading = leading,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!reply.reactions.isEmpty) {
                    FeedReactionPills(
                        reactions = reply.reactions,
                        canReact = canReact,
                        showsAdd = false,
                        onToggle = onToggleReaction,
                        onAdd = onMenu,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (canReply) {
                    Text(
                        text = stringResource(R.string.feed_action_reply),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .offset(x = (-6).dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onAnswer)
                            .padding(horizontal = 6.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedThreadToggleRow(toggle: FeedThreadToggle, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = FeedMetrics.TextLeading - 6.dp, end = FeedMetrics.RowInset)
            .heightIn(min = 36.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(FeedMetrics.ReplyAvatar)
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = when (toggle) {
                is FeedThreadToggle.ShowMore -> pluralStringResource(R.plurals.feed_show_more_replies, toggle.hidden, toggle.hidden)
                FeedThreadToggle.Collapse -> stringResource(R.string.feed_hide_replies)
            },
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FeedReplyComposer(
    state: TextFieldState,
    target: FeedReply?,
    sending: Boolean,
    focusRequester: FocusRequester,
    onCancelTarget: () -> Unit,
    onSend: () -> Unit,
) {
    val text by remember(state) { derivedStateOf { state.text.toString() } }
    val haptics = LocalHaptics.current
    var shownTarget by remember { mutableStateOf(target) }
    if (target != null) shownTarget = target
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = FeedMetrics.RowInset, vertical = 8.dp),
    ) {
        AnimatedVisibility(
            visible = target != null,
            enter = expandVertically(BonchMotion.Expand) + fadeIn(BonchMotion.Effects),
            exit = shrinkVertically(BonchMotion.Expand) + fadeOut(BonchMotion.Effects),
        ) {
            shownTarget?.let { FeedReplyTargetPlate(it, onCancel = onCancelTarget) }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            BasicTextField(
                state = state,
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = 5),
                inputTransformation = {
                    if (length > FEED_REPLY_MAX_LENGTH) revertAllChanges()
                },
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorator = { field ->
                    Box(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (text.isEmpty()) {
                            Text(
                                text = stringResource(R.string.feed_reply_hint),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        field()
                    }
                },
            )
            AnimatedVisibility(
                visible = text.isNotBlank(),
                enter = scaleIn(BonchMotion.Effects) + fadeIn(BonchMotion.Effects),
                exit = scaleOut(BonchMotion.Effects) + fadeOut(BonchMotion.Effects),
            ) {
                Box(
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(enabled = !sending, role = Role.Button, onClickLabel = stringResource(R.string.feed_reply_send)) {
                            haptics.confirm()
                            onSend()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (sending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(
                            imageVector = BonchIcons.ArrowUpward,
                            contentDescription = stringResource(R.string.feed_reply_send),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedReplyTargetPlate(target: FeedReply, onCancel: () -> Unit) {
    val label = stringResource(R.string.feed_reply_to, target.author.name)
    val styled = remember(label, target.author.name) {
        buildAnnotatedString {
            append(label)
            val start = label.lastIndexOf(target.author.name)
            if (start >= 0) addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), start, start + target.author.name.length)
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = BonchIcons.Reply,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = styled, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = target.body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onCancel) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.feed_reply_cancel),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
