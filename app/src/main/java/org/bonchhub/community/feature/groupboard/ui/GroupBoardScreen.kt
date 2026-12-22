package org.bonchhub.community.feature.groupboard.ui

import android.content.res.Resources
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.TabRowDefaults
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.lerp
import org.bonchhub.community.core.winter.winterBarColors
import kotlin.math.ceil
import kotlin.math.floor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import org.bonchhub.community.core.designsystem.component.BonchConfirmation
import org.bonchhub.community.core.designsystem.component.StrikethroughText
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchBadge
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchHeaderAction
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.SectionSkeleton
import org.bonchhub.community.core.designsystem.component.rememberSettled
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.rememberLastNonNull
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.ui.formatDayHeading
import org.bonchhub.community.feature.feed.ui.feedRelativeText
import org.bonchhub.community.feature.groupboard.domain.GroupPost
import org.bonchhub.community.feature.groupboard.domain.GroupPostKind
import org.bonchhub.community.feature.groupboard.domain.GroupPostStatus
import org.bonchhub.community.feature.tasks.domain.TaskItem
import org.bonchhub.community.feature.schedule.ui.components.colors
import org.bonchhub.community.feature.tasks.domain.lessonTypeOfWire
import org.bonchhub.community.feature.tasks.ui.SharedTaskSheet
import org.bonchhub.community.feature.tasks.ui.TaskText
import org.bonchhub.community.feature.tasks.ui.components.TaskCheck
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.launch

@Composable
fun GroupBoardRoute(
    onBack: () -> Unit,
    onCompose: (kind: GroupPostKind) -> Unit,
    onEditPost: (GroupPost) -> Unit,
    onResolvePost: (GroupPost) -> Unit,
    onOpenAssistants: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    notice: Int = 0,
    onNoticeShown: () -> Unit = {},
    viewModel: GroupBoardViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val sheetPostId by viewModel.sheetPostId.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalContext.current.resources
    var openTask by rememberSaveable { mutableStateOf<String?>(null) }

    val noticeScope = rememberCoroutineScope()
    LaunchedEffect(notice) {
        if (notice != 0) {
            val text = resources.getString(notice)
            noticeScope.launch { snackbarHostState.showSnackbar(text) }
            onNoticeShown()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                is GroupBoardEvent.Message ->
                    snackbarHostState.showSnackbar(resources.getString(event.text, *event.args.toTypedArray()))
                is GroupBoardEvent.ServerMessage -> snackbarHostState.showSnackbar(event.text)
                is GroupBoardEvent.OpenTask -> openTask = event.clientId
            }
        }
    }

    GroupBoardScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        viewModel = viewModel,
        onBack = onBack,
        onCompose = onCompose,
        onResolvePost = onResolvePost,
        onOpenTask = { openTask = it },
        onOpenAssistants = onOpenAssistants,
    )

    openTask?.let { reference ->
        val scope = rememberCoroutineScope()
        SharedTaskSheet(
            reference = reference,
            onDismiss = { openTask = null },
            onEditPost = { postId -> uiState.board.posts[postId]?.let(onEditPost) },
            onMessage = { text -> scope.launch { snackbarHostState.showSnackbar(text) } },
            onOpenDay = onOpenDay,
        )
    }

    sheetPostId?.let { id ->
        val scope = rememberCoroutineScope()
        GroupPostSheet(
            postId = id,
            seed = uiState.board.posts[id],
            onDismiss = viewModel::closePost,
            onEdit = onEditPost,
            onMessage = { text -> scope.launch { snackbarHostState.showSnackbar(text) } },
            onOpenDay = onOpenDay,
        )
    }
}

private sealed interface BoardSheet {
    data object Info : BoardSheet
    data class Reject(val post: GroupPost) : BoardSheet
    data class ProposalActions(val post: GroupPost) : BoardSheet
    data class MyProposal(val post: GroupPost) : BoardSheet
}

@Composable
private fun rejectQuestion(post: GroupPost) = BonchConfirmation(
    title = stringResource(R.string.group_board_reject_confirm),
    body = post.proposedBy?.name?.let { stringResource(R.string.group_board_reject_body, it) }
        ?: stringResource(R.string.group_board_reject_body_anonymous),
    confirmLabel = stringResource(R.string.group_board_reject),
)

private fun composeKind(uiState: GroupBoardUiState, tab: GroupBoardTab): GroupPostKind? = when {
    uiState.isStaff -> if (tab == GroupBoardTab.ANNOUNCEMENTS) GroupPostKind.ANNOUNCEMENT else GroupPostKind.HOMEWORK
    tab == GroupBoardTab.HOMEWORK -> GroupPostKind.HOMEWORK
    else -> null
}

@Composable
private fun GroupBoardScreen(
    uiState: GroupBoardUiState,
    snackbarHostState: SnackbarHostState,
    viewModel: GroupBoardViewModel,
    onBack: () -> Unit,
    onCompose: (GroupPostKind) -> Unit,
    onResolvePost: (GroupPost) -> Unit,
    onOpenTask: (String) -> Unit,
    onOpenAssistants: () -> Unit,
) {
    var sheet by remember { mutableStateOf<BoardSheet?>(null) }
    val pendingSubgroup by viewModel.pendingSubgroup.collectAsStateWithLifecycle()
    val board = uiState.board
    val scope = rememberCoroutineScope()
    val haptics = LocalHaptics.current

    val pagerState = rememberPagerState(initialPage = uiState.tab.ordinal) { GroupBoardTab.entries.size }
    val listStates = GroupBoardTab.entries.associateWith { rememberLazyListState() }
    val shownTab = GroupBoardTab.entries[pagerState.currentPage]
    val listState = listStates.getValue(shownTab)
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page -> viewModel.onTab(GroupBoardTab.entries[page]) }
    }
    LaunchedEffect(uiState.tab) {
        if (!pagerState.isScrollInProgress && pagerState.settledPage != uiState.tab.ordinal) {
            pagerState.animateScrollToPage(uiState.tab.ordinal)
        }
    }

    val fabExpanded by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 24 } }
    val composeKind = if (board.isAvailable) composeKind(uiState, shownTab) else null

    DetailScaffold(
        title = board.overview?.group?.name?.let { stringResource(R.string.group_board_title_named, it) }
            ?: stringResource(R.string.group_board_title),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        actions = {
            if (board.isAvailable) {
                IconButton(onClick = { sheet = BoardSheet.Info }) {
                    Icon(Icons.Outlined.Info, contentDescription = stringResource(R.string.group_board_info))
                }
            }
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = composeKind != null,
                enter = fadeIn(BonchMotion.Effects) + scaleIn(initialScale = 0.8f),
                exit = fadeOut(BonchMotion.Effects) + scaleOut(targetScale = 0.8f),
            ) {
                val kind = remember(composeKind) { composeKind } ?: GroupPostKind.HOMEWORK
                ExtendedFloatingActionButton(
                    onClick = { composeKind?.let(onCompose) },
                    expanded = fabExpanded,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = {
                        Text(
                            stringResource(
                                when {
                                    !uiState.isStaff -> R.string.group_board_fab_propose
                                    kind == GroupPostKind.ANNOUNCEMENT -> R.string.group_board_fab_announcement
                                    else -> R.string.group_board_fab_homework
                                },
                            ),
                        )
                    },
                )
            }
        },
    ) { padding ->
        ScrollToTopHandler(listState)
        CenteredContent(modifier = Modifier.padding(padding)) {
            Column(Modifier.fillMaxSize()) {
                if (board.isAvailable) {
                    BoardTabs(
                        uiState = uiState,
                        pagerState = pagerState,
                        selected = shownTab,
                        onSelect = { tab ->
                            if (tab != shownTab) haptics.tick()
                            scope.launch { pagerState.animateScrollToPage(tab.ordinal) }
                        },
                    )
                }
                PullToRefreshBox(
                    isRefreshing = uiState.isRefreshing,
                    onRefresh = viewModel::onRefresh,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    BoardBody(
                        uiState = uiState,
                        pagerState = pagerState,
                        listStates = listStates,
                        viewModel = viewModel,
                        onOpenTask = onOpenTask,
                        onSheet = { sheet = it },
                        onResolvePost = onResolvePost,
                    )
                }
            }
        }
    }

    when (val current = sheet) {
        BoardSheet.Info -> GroupInfoSheet(
            overview = board.overview,
            pendingSubgroup = pendingSubgroup,
            onSubgroup = viewModel::onSubgroup,
            onOpenAssistants = onOpenAssistants,
            onDismiss = { sheet = null },
        )

        is BoardSheet.ProposalActions -> BonchActionSheet(
            actions = listOf(
                BonchAction(Icons.Default.Check, stringResource(R.string.group_board_approve)) {
                    sheet = null
                    viewModel.onResolve(current.post, approve = true)
                },
                BonchAction(Icons.Default.Edit, stringResource(R.string.group_board_approve_edit)) {
                    sheet = null
                    onResolvePost(current.post)
                },
                BonchAction(
                    icon = Icons.Default.Close,
                    label = stringResource(R.string.group_board_reject),
                    isDestructive = true,
                    confirm = rejectQuestion(current.post),
                ) {
                    haptics.confirm()
                    sheet = null
                    viewModel.onResolve(current.post, approve = false)
                },
            ),
            onDismiss = { sheet = null },
            title = current.post.title,
        )

        is BoardSheet.MyProposal -> {
            val rejected = current.post.status == GroupPostStatus.REJECTED
            BonchActionSheet(
                actions = listOf(
                    if (rejected) {
                        BonchAction(Icons.Default.Delete, stringResource(R.string.group_board_rejected_remove)) {
                            sheet = null
                            viewModel.onWithdraw(current.post)
                        }
                    } else {
                        BonchAction(
                            icon = Icons.Default.Close,
                            label = stringResource(R.string.group_board_withdraw),
                            isDestructive = true,
                            confirm = BonchConfirmation(
                                title = stringResource(R.string.group_board_withdraw_confirm),
                                body = stringResource(R.string.group_board_withdraw_body),
                                confirmLabel = stringResource(R.string.group_board_withdraw),
                            ),
                        ) {
                            sheet = null
                            viewModel.onWithdraw(current.post)
                        }
                    },
                ),
                onDismiss = { sheet = null },
                title = current.post.title,
                subtitle = stringResource(if (rejected) R.string.group_board_rejected_explained else R.string.group_board_waiting_explained),
            )
        }

        is BoardSheet.Reject -> BonchConfirmSheet(
            icon = Icons.Default.Close,
            title = rejectQuestion(current.post).title,
            body = rejectQuestion(current.post).body,
            confirmLabel = stringResource(R.string.group_board_reject),
            isDestructive = true,
            onConfirm = {
                haptics.confirm()
                sheet = null
                viewModel.onResolve(current.post, approve = false)
            },
            onDismiss = { sheet = null },
        )

        null -> Unit
    }
}

@Composable
private fun BoardTabs(
    uiState: GroupBoardUiState,
    pagerState: PagerState,
    selected: GroupBoardTab,
    onSelect: (GroupBoardTab) -> Unit,
) {
    val unread = uiState.announcements.count { !it.isRead && !it.isMine }
    val waiting = if (uiState.isStaff) uiState.proposals.size else 0
    PrimaryTabRow(
        selectedTabIndex = selected.ordinal,
        containerColor = winterBarColors().resting,
        indicator = {
            TabRowDefaults.PrimaryIndicator(
                modifier = Modifier.tabIndicatorLayout { measurable, constraints, positions ->
                    val position = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                        .coerceIn(0f, (positions.size - 1).toFloat())
                    val from = positions[floor(position).toInt()]
                    val to = positions[ceil(position).toInt()]
                    val t = position - floor(position)
                    val width = lerp(from.contentWidth, to.contentWidth, t).roundToPx()
                    val centre = lerp(from.left + from.width / 2, to.left + to.width / 2, t).roundToPx()
                    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                    layout(constraints.maxWidth, placeable.height) { placeable.place(centre - width / 2, 0) }
                },
                width = Dp.Unspecified,
            )
        },
    ) {
        GroupBoardTab.entries.forEach { tab ->
            val count = if (tab == GroupBoardTab.ANNOUNCEMENTS) unread else waiting
            Tab(
                selected = selected == tab,
                onClick = { onSelect(tab) },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(
                                if (tab == GroupBoardTab.ANNOUNCEMENTS) R.string.group_board_tab_announcements else R.string.group_board_tab_homework,
                            ),
                        )
                        TabCount(count)
                    }
                },
            )
        }
    }
}

@Composable
private fun TabCount(count: Int) {
    val shown = rememberLastNonNull(count.takeIf { it > 0 }) ?: count
    AnimatedVisibility(
        visible = count > 0,
        enter = fadeIn(BonchMotion.Effects) + scaleIn(initialScale = 0.4f) + expandHorizontally(BonchMotion.Expand, expandFrom = Alignment.Start),
        exit = fadeOut(BonchMotion.Effects) + scaleOut(targetScale = 0.4f) + shrinkHorizontally(BonchMotion.Expand, shrinkTowards = Alignment.Start),
    ) {
        Row {
            Spacer(Modifier.width(6.dp))
            Badge(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                AnimatedContent(
                    targetState = shown,
                    transitionSpec = {
                        val up = targetState > initialState
                        (slideInVertically(BonchMotion.Nav) { if (up) it else -it } + fadeIn(BonchMotion.Effects)) togetherWith
                            (slideOutVertically(BonchMotion.Nav) { if (up) -it else it } + fadeOut(BonchMotion.Effects)) using
                            SizeTransform(clip = true) { _, _ -> BonchMotion.Expand }
                    },
                    label = "tab-count",
                ) { value -> Text(value.toString()) }
            }
        }
    }
}

private enum class BoardPhase { LOADING, FAILED, NO_GROUP, BOARD }

@Composable
private fun BoardBody(
    uiState: GroupBoardUiState,
    pagerState: PagerState,
    listStates: Map<GroupBoardTab, LazyListState>,
    viewModel: GroupBoardViewModel,
    onOpenTask: (String) -> Unit,
    onSheet: (BoardSheet) -> Unit,
    onResolvePost: (GroupPost) -> Unit,
) {
    val board = uiState.board
    val settled = rememberSettled()
    val phase = when {
        !board.isLoaded -> BoardPhase.LOADING
        !board.isAvailable && uiState.failed -> BoardPhase.FAILED
        !board.isAvailable -> BoardPhase.NO_GROUP
        else -> BoardPhase.BOARD
    }
    AnimatedContent(
        targetState = phase,
        transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
        label = "group-board-phase",
    ) { shown ->
        when (shown) {
            BoardPhase.LOADING -> if (settled) SectionSkeleton(rows = 5) else Box(Modifier.fillMaxSize())

            BoardPhase.FAILED -> FullPage {
                MessageState(
                    icon = BonchIcons.Group,
                    title = stringResource(R.string.group_board_failed_title),
                    body = stringResource(R.string.group_board_failed_body),
                    action = { Button(onClick = viewModel::onRetry) { Text(stringResource(R.string.group_board_retry)) } },
                )
            }

            BoardPhase.NO_GROUP -> FullPage {
                MessageState(
                    icon = BonchIcons.Group,
                    title = stringResource(R.string.group_board_no_group_title),
                    body = stringResource(R.string.group_board_no_group_body),
                )
            }

            BoardPhase.BOARD -> HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
                key = { GroupBoardTab.entries[it] },
            ) { page ->
                val tab = GroupBoardTab.entries[page]
                LazyColumn(
                    state = listStates.getValue(tab),
                    modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
                ) {
                    when (tab) {
                        GroupBoardTab.ANNOUNCEMENTS -> announcements(uiState, viewModel)
                        GroupBoardTab.HOMEWORK -> homework(uiState, viewModel, onOpenTask, onSheet, onResolvePost)
                    }
                }
            }
        }
    }
}

private fun LazyListScope.emptyState(uiState: GroupBoardUiState, tab: GroupBoardTab) {
    item(key = "empty-$tab") {
        val body = when {
            uiState.isStaff && tab == GroupBoardTab.ANNOUNCEMENTS -> R.string.group_board_empty_announcements_staff
            uiState.isStaff -> R.string.group_board_empty_homework_staff
            uiState.overview?.starosta == null -> R.string.group_board_empty_no_starosta
            tab == GroupBoardTab.ANNOUNCEMENTS -> R.string.group_board_empty_announcements_member
            else -> R.string.group_board_empty_homework_member
        }
        MessageState(
            icon = if (tab == GroupBoardTab.HOMEWORK) BonchIcons.MenuBook else BonchIcons.Campaign,
            title = stringResource(if (tab == GroupBoardTab.HOMEWORK) R.string.group_board_empty_homework else R.string.group_board_empty_announcements),
            body = stringResource(body),
            modifier = Modifier.animateItem().fillMaxWidth().padding(top = 72.dp, bottom = 24.dp),
        )
    }
}

private fun LazyListScope.announcements(uiState: GroupBoardUiState, viewModel: GroupBoardViewModel) {
    val items = uiState.announcements
    if (items.isEmpty()) {
        emptyState(uiState, GroupBoardTab.ANNOUNCEMENTS)
        return
    }
    item(key = "announcements-gap") { Spacer(Modifier.height(8.dp)) }
    items.forEachIndexed { index, post ->
        item(key = "announcement-${post.id}", contentType = "announcement") {
            AnnouncementRow(
                post = post,
                now = uiState.now,
                shape = BonchListDefaults.animatedRowShape(index, items.size),
                onClick = { viewModel.openPost(post.id) },
                modifier = Modifier
                    .animateItem()
                    .padding(bottom = rowGap(index, items.size)),
            )
        }
    }
}

@Composable
private fun AnnouncementRow(
    post: GroupPost,
    now: Instant,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalContext.current.resources
    val accent = post.accent()
    val unread = !post.isRead && !post.isMine
    BonchListRow(shape = shape, onClick = onClick, modifier = modifier) {
        Box(Modifier.align(Alignment.Top)) {
            BonchRowIcon(icon = post.glyph(), container = accent.container, tint = accent.onContainer)
            androidx.compose.animation.AnimatedVisibility(
                visible = unread,
                enter = fadeIn(BonchMotion.Effects) + scaleIn(initialScale = 0f),
                exit = fadeOut(BonchMotion.Effects) + scaleOut(targetScale = 0f),
                modifier = Modifier.align(Alignment.TopEnd),
            ) {
                val label = stringResource(R.string.group_board_unread)
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .semantics { contentDescription = label },
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = post.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (unread) FontWeight.SemiBold else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            post.body?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val separator = resources.getString(R.string.group_board_meta_separator)
                val meta = buildList {
                    add(postAuthorShort(resources, post))
                    add(feedRelativeText(post.createdAt, now))
                    post.subgroup?.let { add(resources.getString(R.string.group_board_subgroup_short, it)) }
                    addAll(GroupBoardText.attachmentWords(resources, post.attachments))
                }.joinToString(separator)
                val important = stringResource(R.string.group_board_important)
                val warm = LocalAccentPalette.current.orange.accent
                Text(
                    text = buildAnnotatedString {
                        if (post.isImportant) {
                            withStyle(SpanStyle(color = warm, fontWeight = FontWeight.SemiBold)) { append(important) }
                            append(separator)
                        }
                        append(meta)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                val read = post.readCount
                val audience = post.audienceCount
                if (read != null && audience != null) {
                    val spoken = pluralStringResource(R.plurals.group_board_read_progress, audience, read, audience)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 8.dp).clearAndSetSemantics { contentDescription = spoken },
                    ) {
                        Icon(BonchIcons.Visibility, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(
                            stringResource(R.string.group_board_read_short, read, audience),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun postAuthorShort(resources: Resources, post: GroupPost): String = when {
    post.isMine -> resources.getString(R.string.group_board_me)
    else -> post.author?.firstName ?: GroupBoardText.role(resources, post.author?.role)
}

private fun LazyListScope.homework(
    uiState: GroupBoardUiState,
    viewModel: GroupBoardViewModel,
    onOpenTask: (String) -> Unit,
    onSheet: (BoardSheet) -> Unit,
    onResolvePost: (GroupPost) -> Unit,
) {
    val layout = uiState.homework
    if (uiState.isStaff && uiState.proposals.isNotEmpty()) {
        item(key = "proposals-header") {
            BonchSectionHeader(
                modifier = Modifier.animateItem(),
                text = stringResource(R.string.group_board_proposals),
                trailing = uiState.proposals.size.toString(),
            )
        }
        uiState.proposals.forEachIndexed { index, post ->
            item(key = "proposal-${post.id}", contentType = "proposal") {
                ProposalRow(
                    post = post,
                    isBusy = uiState.busyPostId == post.id,
                    shape = BonchListDefaults.animatedRowShape(index, uiState.proposals.size),
                    onOpen = { onResolvePost(post) },
                    onLongPress = { onSheet(BoardSheet.ProposalActions(post)) },
                    onApprove = { viewModel.onResolve(post, approve = true) },
                    onReject = { onSheet(BoardSheet.Reject(post)) },
                    modifier = Modifier.animateItem().padding(bottom = rowGap(index, uiState.proposals.size)),
                )
            }
        }
    }
    val mine = if (uiState.isStaff) emptyList() else uiState.proposals + uiState.rejected
    if (mine.isNotEmpty()) {
        item(key = "mine-header") { BonchSectionHeader(stringResource(R.string.group_board_my_proposals), Modifier.animateItem()) }
        mine.forEachIndexed { index, post ->
            item(key = "mine-${post.id}", contentType = "proposal") {
                MyProposalRow(
                    post = post,
                    isBusy = uiState.busyPostId == post.id,
                    shape = BonchListDefaults.animatedRowShape(index, mine.size),
                    onOpen = { onSheet(BoardSheet.MyProposal(post)) },
                    modifier = Modifier.animateItem().padding(bottom = rowGap(index, mine.size)),
                )
            }
        }
    }

    val waiting = if (uiState.isStaff) uiState.proposals else mine
    if (layout.days.isEmpty() && layout.past.isEmpty() && waiting.isEmpty()) {
        emptyState(uiState, GroupBoardTab.HOMEWORK)
    }

    layout.days.forEach { day ->
        item(key = "day-${day.day}") {
            BonchSectionHeader(dayTitle(LocalContext.current.resources, day.day, uiState.today), Modifier.animateItem())
        }
        day.posts.forEachIndexed { index, post ->
            item(key = "homework-${post.id}", contentType = "homework") {
                HomeworkRow(
                    post = post,
                    copy = uiState.copies[post.id],
                    showsDay = false,
                    shape = BonchListDefaults.animatedRowShape(index, day.posts.size),
                    onToggle = viewModel::onToggleCopy,
                    onOpen = { copy -> if (copy != null) onOpenTask(copy.clientId) else viewModel.openPost(post.id) },
                    modifier = Modifier.animateItem().padding(bottom = rowGap(index, day.posts.size)),
                )
            }
        }
    }

    if (layout.past.isNotEmpty()) {
        item(key = "past-header") { BonchSectionHeader(stringResource(R.string.group_board_past), Modifier.animateItem()) }
        layout.past.forEachIndexed { index, post ->
            item(key = "homework-${post.id}", contentType = "homework") {
                HomeworkRow(
                    post = post,
                    copy = uiState.copies[post.id],
                    showsDay = true,
                    shape = BonchListDefaults.animatedRowShape(index, layout.past.size),
                    onToggle = viewModel::onToggleCopy,
                    onOpen = { copy -> if (copy != null) onOpenTask(copy.clientId) else viewModel.openPost(post.id) },
                    modifier = Modifier.animateItem().padding(bottom = rowGap(index, layout.past.size)),
                )
            }
        }
    }

    if (layout.hidden.isNotEmpty()) {
        item(key = "hidden-header") {
            BonchSectionHeader(
                modifier = Modifier.animateItem(),
                text = stringResource(R.string.group_board_hidden),
                trailing = layout.hidden.size.toString(),
                action = BonchHeaderAction(
                    label = stringResource(if (uiState.hiddenExpanded) R.string.tasks_completed_hide else R.string.tasks_completed_show),
                    onClick = { viewModel.onHiddenExpanded(!uiState.hiddenExpanded) },
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (uiState.hiddenExpanded) {
            layout.hidden.forEachIndexed { index, post ->
                item(key = "hidden-${post.id}", contentType = "hidden") {
                    HiddenRow(
                        post = post,
                        isBusy = uiState.busyPostId == post.id,
                        shape = BonchListDefaults.animatedRowShape(index, layout.hidden.size),
                        onOpen = { viewModel.openPost(post.id) },
                        onRestore = { viewModel.onRestore(post) },
                        modifier = Modifier.animateItem().padding(bottom = rowGap(index, layout.hidden.size)),
                    )
                }
            }
        }
    }
}

private fun rowGap(index: Int, count: Int) = if (index == count - 1) 0.dp else BonchListDefaults.RowSpacing

private fun dayTitle(resources: Resources, day: LocalDate, today: LocalDate): String = when (day) {
    today -> resources.getString(R.string.tasks_day_today)
    today.plusDays(1) -> resources.getString(R.string.tasks_day_tomorrow)
    else -> formatDayHeading(day)
}

@Composable
private fun PostLessonLine(lesson: TaskLessonLink, showsDay: Boolean, isMuted: Boolean = false) {
    val resources = LocalContext.current.resources
    val separator = resources.getString(R.string.group_board_meta_separator)
    val time = if (showsDay) {
        resources.getString(R.string.tasks_lesson_day_time, TaskText.date(lesson.day), lesson.timeStart)
    } else {
        lesson.timeStart
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Default.DateRange,
            contentDescription = null,
            tint = if (isMuted) muted else lessonTypeOfWire(lesson.type).colors().accent,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            time + separator + lesson.subject,
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HomeworkRow(
    post: GroupPost,
    copy: TaskItem?,
    showsDay: Boolean,
    shape: Shape,
    onToggle: (TaskItem) -> Unit,
    onOpen: (TaskItem?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalContext.current.resources
    val completed = copy?.isCompleted == true
    BonchListRow(
        shape = shape,
        onClick = { onOpen(copy) },
        modifier = modifier,
        contentPadding = PaddingValues(start = 4.dp, end = 16.dp),
    ) {
        if (copy != null) {
            TaskCheck(
                checked = completed,
                title = post.title,
                onToggle = { onToggle(copy) },
                modifier = Modifier.align(Alignment.Top),
            )
        } else {
            Box(Modifier.align(Alignment.Top).size(48.dp), contentAlignment = Alignment.Center) {
                Icon(BonchIcons.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            }
        }
        Column(
            modifier = Modifier.weight(1f).padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            StrikethroughText(
                text = post.title,
                struck = completed,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                struckColor = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )
            post.body?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            post.lesson?.let { PostLessonLine(it, showsDay, isMuted = completed) }
            val meta = buildList {
                add(postAuthorShort(resources, post))
                post.subgroup?.let { add(resources.getString(R.string.group_board_subgroup_short, it)) }
                addAll(GroupBoardText.attachmentWords(resources, post.attachments))
            }.joinToString(resources.getString(R.string.group_board_meta_separator))
            Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ProposalRow(
    post: GroupPost,
    isBusy: Boolean,
    shape: Shape,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHaptics.current
    BonchListRow(
        shape = shape,
        onClick = onOpen,
        onLongClick = onLongPress,
        onLongClickLabel = stringResource(R.string.group_board_row_actions),
        modifier = modifier,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val name = post.proposedBy?.name
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                BonchAvatar(name = name ?: "?", size = 24.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    name?.let { stringResource(R.string.group_board_proposed_by, it) } ?: stringResource(R.string.group_board_proposed_by_anonymous),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(post.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            post.body?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            post.lesson?.let { PostLessonLine(it, showsDay = true) }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BusySwap(isBusy = isBusy, spinnerPadding = 8.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                haptics.tick()
                                onReject()
                            },
                        ) { Text(stringResource(R.string.group_board_reject), color = MaterialTheme.colorScheme.error) }
                        Button(
                            onClick = {
                                haptics.confirm()
                                onApprove()
                            },
                        ) { Text(stringResource(R.string.group_board_approve)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun MyProposalRow(post: GroupPost, isBusy: Boolean, shape: Shape, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val rejected = post.status == GroupPostStatus.REJECTED
    val accent = with(LocalAccentPalette.current) { if (rejected) red else orange }
    BonchListRow(
        shape = shape,
        onClick = onOpen,
        onLongClick = onOpen,
        onLongClickLabel = stringResource(R.string.group_board_row_actions),
        modifier = modifier,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                post.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (rejected) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            post.lesson?.let { PostLessonLine(it, showsDay = true, isMuted = rejected) }
        }
        Spacer(Modifier.width(8.dp))
        BusySwap(isBusy = isBusy) {
            BonchBadge(
                text = stringResource(if (rejected) R.string.group_board_status_rejected else R.string.group_board_status_waiting),
                container = accent.container,
                content = accent.onContainer,
            )
        }
    }
}

@Composable
private fun HiddenRow(
    post: GroupPost,
    isBusy: Boolean,
    shape: Shape,
    onOpen: () -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BonchListRow(shape = shape, onClick = onOpen, modifier = modifier) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(post.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            post.lesson?.let { PostLessonLine(it, showsDay = true, isMuted = true) }
        }
        Spacer(Modifier.width(8.dp))
        BusySwap(isBusy = isBusy) {
            TextButton(onClick = onRestore) { Text(stringResource(R.string.group_board_restore)) }
        }
    }
}

@Composable
private fun BusySwap(isBusy: Boolean, spinnerPadding: Dp = 0.dp, content: @Composable () -> Unit) {
    AnimatedContent(
        targetState = isBusy,
        transitionSpec = {
            (fadeIn(BonchMotion.Effects) + scaleIn(initialScale = 0.85f)) togetherWith
                (fadeOut(BonchMotion.Effects) + scaleOut(targetScale = 0.85f)) using
                SizeTransform(clip = false) { _, _ -> BonchMotion.Expand }
        },
        contentAlignment = Alignment.CenterEnd,
        label = "row-busy",
    ) { busy ->
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.padding(spinnerPadding).size(24.dp), strokeWidth = 2.5.dp)
        } else {
            content()
        }
    }
}

@Composable
private fun FullPage(content: @Composable () -> Unit) {
    LazyColumn(Modifier.collapsingAppBarScroll().fillMaxSize()) {
        item {
            Box(Modifier.fillParentMaxSize().padding(bottom = 48.dp), contentAlignment = Alignment.Center) { content() }
        }
    }
}
