package org.bonchhub.community.feature.feed.ui

import android.content.Intent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.ErrorState
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.PhotoViewer
import org.bonchhub.community.core.designsystem.component.ViewerMedia
import org.bonchhub.community.core.designsystem.component.rememberSkeletonAlpha
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.ui.copyPlainText
import org.bonchhub.community.core.ui.toLoadError
import org.bonchhub.community.core.winter.WinterMood
import org.bonchhub.community.feature.feed.data.FeedNotice
import org.bonchhub.community.feature.feed.domain.FeedPost
import org.bonchhub.community.feature.feed.domain.FeedPostAction
import org.bonchhub.community.feature.feed.domain.FeedRow
import org.bonchhub.community.feature.feed.domain.FeedSection
import org.bonchhub.community.feature.feed.domain.FeedWallAction
import org.bonchhub.community.feature.feed.domain.feedPostMenu
import org.bonchhub.community.feature.feed.domain.feedWallMenu
import org.bonchhub.community.feature.wall.domain.WallPost
import org.bonchhub.community.feature.wall.ui.components.ReactionMenuSheet
import org.bonchhub.community.feature.wall.ui.components.WallPostCard
import org.bonchhub.community.feature.wall.ui.components.WallReportSheet
import org.bonchhub.community.feature.wall.ui.components.viewerMedia
import org.bonchhub.community.feature.wall.ui.components.wallErrorMessage
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private sealed interface FeedSheet {
    data object More : FeedSheet
    data class Post(val post: FeedPost) : FeedSheet
    data class Wall(val post: WallPost, val canReact: Boolean) : FeedSheet
    data class Delete(val post: FeedPost) : FeedSheet
    data class ReportPost(val post: FeedPost) : FeedSheet
    data class ReportWall(val post: WallPost) : FeedSheet
}

@Composable
fun FeedRoute(
    onBack: () -> Unit,
    onOpenPost: (Long, Boolean) -> Unit,
    onOpenWallPost: (Long) -> Unit,
    onOpenProfile: (String) -> Unit,
    onCompose: (Long?) -> Unit,
    onMutedAuthors: () -> Unit,
    onSignIn: () -> Unit,
    viewModel: FeedViewModel = hiltViewModel(),
    noticeViewModel: FeedNoticeViewModel = hiltViewModel(),
    tabViewModel: FeedTabViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val feedTabEnabled by tabViewModel.enabled.collectAsStateWithLifecycle(initialValue = false)
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val refreshFailed = stringResource(R.string.feed_reaction_failed)
    val hiddenNotice = stringResource(R.string.feed_hidden)
    val mutedNotice = stringResource(R.string.feed_muted, "%1\$s")
    val undoLabel = stringResource(R.string.feed_undo)
    val reportedNotice = stringResource(R.string.feed_reported)
    val replyReportedNotice = stringResource(R.string.feed_report_reply_sent)
    val copiedNotice = stringResource(R.string.feed_copied)
    val draftKeptNotice = stringResource(R.string.feed_draft_kept)
    val retryLabel = stringResource(R.string.action_retry)

    LaunchedEffect(viewModel) {
        viewModel.uiEvents.collect { event ->
            when (event) {
                is FeedUiEvent.Failed -> snackbarHostState.showSnackbar(wallErrorMessage(event.error, context))
                FeedUiEvent.PostDeleted -> Unit
            }
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.writeFailures.collect {
            snackbarHostState.showSnackbar(refreshFailed)
        }
    }
    LaunchedEffect(noticeViewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            noticeViewModel.notices.collect { notice ->
                when (notice) {
                    is FeedNotice.Hidden -> {
                        val result = snackbarHostState.showSnackbar(
                            message = hiddenNotice,
                            actionLabel = undoLabel,
                        )
                        if (result == SnackbarResult.ActionPerformed) notice.undo()
                    }
                    is FeedNotice.Muted -> {
                        val result = snackbarHostState.showSnackbar(
                            message = mutedNotice.format(notice.name),
                            actionLabel = undoLabel,
                        )
                        if (result == SnackbarResult.ActionPerformed) notice.undo()
                    }
                    is FeedNotice.Reported -> snackbarHostState.showSnackbar(
                        if (notice.isReply) replyReportedNotice else reportedNotice,
                    )
                    is FeedNotice.Copied -> snackbarHostState.showSnackbar(copiedNotice)
                    is FeedNotice.Failed -> snackbarHostState.showSnackbar(wallErrorMessage(notice.error, context))
                    is FeedNotice.DraftKept -> snackbarHostState.showSnackbar(draftKeptNotice)
                }
            }
        }
    }

    FeedScreen(
        uiState = uiState,
        onBack = onBack,
        onSelectSection = viewModel::selectSection,
        onRefresh = viewModel::refresh,
        onRetry = viewModel::retry,
        onLoadMore = viewModel::loadMore,
        onOpenPost = { post, reply ->
            viewModel.opened(post.id)
            onOpenPost(post.id, reply)
        },
        onOpenWallPost = onOpenWallPost,
        onOpenProfile = onOpenProfile,
        onCompose = onCompose,
        onMutedAuthors = onMutedAuthors,
        onSignIn = onSignIn,
        onToggleReaction = viewModel::toggleReaction,
        onToggleWallReaction = viewModel::toggleWallReaction,
        onVote = viewModel::vote,
        onRetractVote = viewModel::retractVote,
        onHide = viewModel::hide,
        onMuteFeed = viewModel::mute,
        onMuteWall = viewModel::mute,
        onDelete = viewModel::delete,
        onReportFeed = viewModel::report,
        onReportWall = viewModel::report,
        snackbarHostState = snackbarHostState,
        onVisible = noticeViewModel::setVisible,
        onEndSession = noticeViewModel::endSession,
        feedTabEnabled = feedTabEnabled,
        onFeedTabChanged = tabViewModel::setEnabled,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    uiState: FeedUiState,
    onBack: () -> Unit,
    onSelectSection: (FeedSection) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: (Int) -> Unit,
    onOpenPost: (FeedPost, Boolean) -> Unit,
    onOpenWallPost: (Long) -> Unit,
    onOpenProfile: (String) -> Unit,
    onCompose: (Long?) -> Unit,
    onMutedAuthors: () -> Unit,
    onSignIn: () -> Unit,
    onToggleReaction: (FeedPost, String) -> Unit,
    onToggleWallReaction: (WallPost, Boolean, String) -> Unit,
    onVote: (FeedPost, Long) -> Unit,
    onRetractVote: (Long) -> Unit,
    onHide: (FeedPost) -> Unit,
    onMuteFeed: (FeedPost) -> Unit,
    onMuteWall: (WallPost) -> Unit,
    onDelete: (FeedPost) -> Unit,
    onReportFeed: (FeedPost, String) -> Unit,
    onReportWall: (WallPost, String) -> Unit,
    snackbarHostState: SnackbarHostState,
    onVisible: (String, Map<Long, Int>) -> Unit,
    onEndSession: (String) -> Unit,
    feedTabEnabled: Boolean,
    onFeedTabChanged: (Boolean) -> Unit,
) {
    var sheet by remember { mutableStateOf<FeedSheet?>(null) }
    var photoViewer by remember { mutableStateOf<Pair<List<ViewerMedia>, Int>?>(null) }
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val refreshFailed = stringResource(R.string.feed_reaction_failed)
    val retryLabel = stringResource(R.string.action_retry)
    val copyScope = rememberCoroutineScope()
    val listStates = FeedSection.entries.associateWith { section ->
        rememberSaveable(section, saver = LazyListState.Saver) { LazyListState() }
    }
    val listState = listStates.getValue(uiState.section)
    val sectionBar = remember { FeedSectionBarState() }
    val sectionBarScroll = remember(listState) { sectionBar.connection { listState.canScrollForward } }
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 80 } }

    DetailScaffold(
        title = stringResource(R.string.feed_title),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        mood = WinterMood.BACKDROP,
        actions = {
            IconButton(onClick = { sheet = FeedSheet.More }) {
                Icon(imageVector = Icons.Default.MoreVert, contentDescription = stringResource(R.string.feed_screen_actions))
            }
        },
        floatingActionButton = {
            if (uiState.isSignedIn) {
                ExtendedFloatingActionButton(
                    onClick = { onCompose(null) },
                    expanded = fabExpanded,
                    icon = { Icon(imageVector = Icons.Default.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.feed_write)) },
                )
            }
        },
    ) { innerPadding ->
        ScrollToTopHandler(listState)
        if (uiState.section.postScope != null) {
            FeedImpressionEffect(
                owner = "feed:${uiState.section.key}",
                listState = listState,
                onVisible = onVisible,
                onEndSession = onEndSession,
            )
        }
        LaunchedEffect(uiState.section) { sectionBar.reveal() }
        LaunchedEffect(listState) {
            snapshotFlow { listState.canScrollBackward }.collect { if (!it) sectionBar.reveal() }
        }
        Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            CenteredContent(fillHeight = false) {
                with(sectionBar) {
                    FeedSectionBar(
                        selected = uiState.section,
                        onSelect = onSelectSection,
                        modifier = Modifier.collapsing(),
                    )
                }
            }
            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                CenteredContent {
                    when {
                        uiState.signedOut -> FeedAccessState(
                            title = stringResource(R.string.feed_signed_out_title),
                            body = stringResource(R.string.feed_signed_out_body),
                            action = { TextButton(onClick = onSignIn) { Text(stringResource(R.string.sign_in_submit)) } },
                        )
                        uiState.failure != null && uiState.rows.isEmpty() -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            ErrorState(error = uiState.failure.toLoadError(), onRetry = onRetry)
                        }
                        !uiState.didLoad -> FeedSkeleton()
                        uiState.rows.isEmpty() -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            when (uiState.section) {
                                FeedSection.WALLS -> MessageState(
                                    icon = BonchIcons.People,
                                    title = stringResource(R.string.feed_walls_empty_title),
                                    body = stringResource(R.string.feed_walls_empty_body),
                                )
                                FeedSection.FOR_YOU, FeedSection.FOLLOWING -> MessageState(
                                    icon = BonchIcons.Forum,
                                    title = stringResource(R.string.feed_empty),
                                    body = stringResource(
                                        if (uiState.section == FeedSection.FOLLOWING) R.string.feed_empty_following else R.string.feed_empty,
                                    ),
                                )
                            }
                        }
                        else -> LazyColumn(
                            state = listState,
                            modifier = Modifier.collapsingAppBarScroll().nestedScroll(sectionBarScroll).fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 104.dp),
                        ) {
                            items(items = uiState.rows, key = FeedRow::key, contentType = FeedRow::contentType) { row ->
                                when (row) {
                                    is FeedRow.Post -> FeedPostItem(
                                        post = row.post,
                                        now = uiState.now,
                                        onOpen = { onOpenPost(row.post, false) },
                                        onShowReplies = {
                                            onOpenPost(row.post, row.post.acceptsReplies && !row.post.capabilities.isMine)
                                        },
                                        onOpenMenu = { sheet = FeedSheet.Post(row.post) },
                                        onShare = { sharePost(context, row.post.body) },
                                        onOpenAuthor = { onOpenProfile(row.post.author.userId) },
                                        onToggleReaction = { onToggleReaction(row.post, it) },
                                        onVote = { onVote(row.post, it) },
                                        onRetractVote = { onRetractVote(row.post.id) },
                                        onOpenPhoto = { index ->
                                            photoViewer = row.post.photos.viewerMedia() to index
                                        },
                                    )
                                    FeedRow.SeenBoundary -> FeedSeenBoundary()
                                    FeedRow.Gap, FeedRow.LoadingMore, FeedRow.WallsLoadingMore -> Box(
                                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                                        contentAlignment = Alignment.Center,
                                    ) { CircularProgressIndicator(modifier = Modifier.size(28.dp)) }
                                    is FeedRow.Wall -> WallPostCard(
                                        post = row.post,
                                        now = uiState.now,
                                        canReact = row.extras?.capabilities?.canReact == true,
                                        showsComments = true,
                                        onToggleReaction = { emoji ->
                                            onToggleWallReaction(row.post, row.extras?.capabilities?.canReact == true, emoji)
                                        },
                                        onOpenMenu = {
                                            sheet = FeedSheet.Wall(row.post, row.extras?.capabilities?.canReact == true)
                                        },
                                        onOpenPhoto = { index -> photoViewer = row.post.photos.viewerMedia() to index },
                                        onOpenAuthor = { onOpenProfile(row.post.author.userId) },
                                        onOpenComments = { onOpenWallPost(row.post.id) },
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(listState, uiState.rows, uiState.section) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .distinctUntilChanged()
            .collect { onLoadMore(it) }
    }
    LaunchedEffect(uiState.failure, uiState.rows.isNotEmpty()) {
        if (uiState.failure != null && uiState.rows.isNotEmpty()) {
            val result = snackbarHostState.showSnackbar(
                message = refreshFailed,
                actionLabel = retryLabel,
            )
            if (result == SnackbarResult.ActionPerformed) onRetry()
        }
    }

    when (val current = sheet) {
        FeedSheet.More -> BonchActionSheet(
            title = stringResource(R.string.feed_title),
            actions = listOf(
                BonchAction(
                    icon = BonchIcons.VisibilityOff,
                    label = stringResource(R.string.feed_muted_authors),
                    onClick = {
                        sheet = null
                        onMutedAuthors()
                    },
                ),
                BonchAction(
                    icon = if (feedTabEnabled) BonchIcons.Remove else BonchIcons.AddReaction,
                    label = stringResource(if (feedTabEnabled) R.string.feed_tab_remove else R.string.feed_tab_add),
                    onClick = {
                        sheet = null
                        onFeedTabChanged(!feedTabEnabled)
                    },
                ),
            ),
            onDismiss = { sheet = null },
        )
        is FeedSheet.Post -> {
            val post = current.post
            val actions = feedPostMenu(post, uiState.isSignedIn, uiState.now, onPostScreen = false).map { action ->
                feedAction(action, post) {
                    sheet = null
                    when (action) {
                        FeedPostAction.REPLY -> onOpenPost(post, true)
                        FeedPostAction.COPY -> copyScope.launch { clipboard.copyPlainText(post.body) }
                        FeedPostAction.NOT_INTERESTED -> onHide(post)
                        FeedPostAction.MUTE -> onMuteFeed(post)
                        FeedPostAction.EDIT -> onCompose(post.id)
                        FeedPostAction.DELETE -> sheet = FeedSheet.Delete(post)
                        FeedPostAction.REPORT -> sheet = FeedSheet.ReportPost(post)
                    }
                }
            } + BonchAction(icon = BonchIcons.Share, label = stringResource(R.string.feed_action_share)) {
                sheet = null
                sharePost(context, post.body)
            }
            ReactionMenuSheet(
                chosenReaction = post.reactions.knownMine,
                canReact = post.capabilities.canReact,
                actions = actions,
                onReact = { onToggleReaction(post, it) },
                onDismiss = { sheet = null },
            )
        }
        is FeedSheet.Wall -> {
            val post = current.post
            ReactionMenuSheet(
                chosenReaction = post.reactions.knownMine,
                canReact = current.canReact,
                actions = feedWallMenu(post, uiState.viewerId).map { action ->
                    when (action) {
                        FeedWallAction.COPY -> BonchAction(BonchIcons.ContentCopy, stringResource(R.string.feed_action_copy)) {
                            sheet = null
                            copyScope.launch { clipboard.copyPlainText(post.body) }
                        }
                        FeedWallAction.MUTE -> BonchAction(BonchIcons.VisibilityOff, stringResource(R.string.feed_action_mute)) {
                            sheet = null
                            onMuteWall(post)
                        }
                        FeedWallAction.REPORT -> BonchAction(BonchIcons.Flag, stringResource(R.string.feed_action_report)) {
                            sheet = FeedSheet.ReportWall(post)
                        }
                    }
                },
                onReact = { onToggleWallReaction(post, current.canReact, it) },
                onDismiss = { sheet = null },
            )
        }
        is FeedSheet.Delete -> BonchConfirmSheet(
            icon = BonchIcons.Remove,
            title = stringResource(R.string.feed_delete_title),
            body = stringResource(R.string.feed_delete_body),
            confirmLabel = stringResource(R.string.feed_action_delete),
            isDestructive = true,
            onConfirm = {
                sheet = null
                onDelete(current.post)
            },
            onDismiss = { sheet = null },
        )
        is FeedSheet.ReportPost -> WallReportSheet(
            placeholder = stringResource(R.string.feed_report_post_placeholder),
            footer = stringResource(R.string.feed_report_footer),
            onSend = {
                sheet = null
                onReportFeed(current.post, it)
            },
            onDismiss = { sheet = null },
        )
        is FeedSheet.ReportWall -> WallReportSheet(
            placeholder = stringResource(R.string.feed_report_post_placeholder),
            footer = stringResource(R.string.feed_report_footer),
            onSend = {
                sheet = null
                onReportWall(current.post, it)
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

@Composable
internal fun feedAction(action: FeedPostAction, post: FeedPost, onClick: () -> Unit): BonchAction = when (action) {
    FeedPostAction.REPLY -> BonchAction(BonchIcons.Reply, stringResource(R.string.feed_action_reply), onClick = onClick)
    FeedPostAction.COPY -> BonchAction(BonchIcons.ContentCopy, stringResource(R.string.feed_action_copy), onClick = onClick)
    FeedPostAction.NOT_INTERESTED -> BonchAction(BonchIcons.VisibilityOff, stringResource(R.string.feed_action_not_interested), onClick = onClick)
    FeedPostAction.MUTE -> BonchAction(BonchIcons.Block, stringResource(R.string.feed_action_mute), onClick = onClick)
    FeedPostAction.EDIT -> BonchAction(BonchIcons.Description, stringResource(R.string.feed_action_edit), onClick = onClick)
    FeedPostAction.DELETE -> BonchAction(BonchIcons.Remove, stringResource(R.string.feed_action_delete), isDestructive = true, onClick = onClick)
    FeedPostAction.REPORT -> BonchAction(BonchIcons.Flag, stringResource(R.string.feed_action_report), onClick = onClick)
}

@Composable
private fun FeedAccessState(title: String, body: String, action: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        MessageState(icon = BonchIcons.Group, title = title, body = body, action = action)
    }
}

@Composable
private fun FeedSkeleton() {
    val alpha = rememberSkeletonAlpha()
    Column {
        listOf(3, 2, 4, 2).forEach { lines -> FeedRowSkeleton(alpha = alpha, lines = lines) }
    }
}

@Composable
private fun FeedSectionBar(selected: FeedSection, onSelect: (FeedSection) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHaptics.current
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val track = scheme.surfaceContainerHigh
    val thumb = if (dark) scheme.onSurface.copy(alpha = 0.16f).compositeOver(track) else scheme.surfaceContainerLowest
    BoxWithConstraints(
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .height(38.dp)
            .clip(CircleShape)
            .background(track)
            .padding(3.dp),
    ) {
        val segment = maxWidth / FeedSection.entries.size
        val offset by animateDpAsState(
            targetValue = segment * selected.ordinal,
            animationSpec = BonchMotion.Resize,
            label = "scope-thumb",
        )
        Box(
            modifier = Modifier
                .offset(x = offset)
                .width(segment)
                .fillMaxHeight()
                .shadow(elevation = if (dark) 0.dp else 1.dp, shape = CircleShape)
                .clip(CircleShape)
                .background(thumb),
        )
        Row(modifier = Modifier.fillMaxSize().selectableGroup()) {
            FeedSection.entries.forEach { section ->
                val isSelected = section == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .selectable(selected = isSelected, role = Role.Tab) {
                            if (!isSelected) {
                                haptics.tick()
                                onSelect(section)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(
                            when (section) {
                                FeedSection.FOR_YOU -> R.string.feed_for_you
                                FeedSection.FOLLOWING -> R.string.feed_following
                                FeedSection.WALLS -> R.string.feed_walls
                            },
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) scheme.onSurface else scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedSeenBoundary() {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = BonchIcons.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.feed_seen_boundary),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
        FeedHairline()
    }
}

@Composable
private fun FeedImpressionEffect(
    owner: String,
    listState: LazyListState,
    onVisible: (String, Map<Long, Int>) -> Unit,
    onEndSession: (String) -> Unit,
) {
    LaunchedEffect(owner, listState) {
        snapshotFlow { visibleFeedPosts(listState.layoutInfo) }
            .distinctUntilChanged()
            .collect { onVisible(owner, it) }
    }
    DisposableEffect(owner) {
        onDispose { onEndSession(owner) }
    }
}

internal fun sharePost(context: android.content.Context, body: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, body)
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.feed_action_share)))
}
