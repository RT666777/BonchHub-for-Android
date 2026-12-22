package org.bonchhub.community.feature.notificationfeed.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchConfirmation
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.ErrorState
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.SectionSkeleton
import org.bonchhub.community.core.designsystem.component.rememberSettled
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LocalCollapsingAppBar
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import androidx.compose.animation.core.animate
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.ui.formatChatTime
import org.bonchhub.community.core.ui.formatDayMonth
import org.bonchhub.community.core.ui.formatFullDate
import org.bonchhub.community.core.ui.openUrl
import org.bonchhub.community.feature.announcements.ui.AnnouncementLinkTarget
import org.bonchhub.community.feature.announcements.ui.AnnouncementSheet
import org.bonchhub.community.feature.announcements.ui.announcementLinkTarget
import org.bonchhub.community.feature.messenger.domain.ChatSummary
import org.bonchhub.community.feature.messenger.domain.serviceMessageText
import org.bonchhub.community.feature.messenger.domain.shortNameOf
import org.bonchhub.community.feature.messenger.ui.components.GroupAvatar
import org.bonchhub.community.feature.messenger.ui.components.rememberServiceStrings
import org.bonchhub.community.feature.notificationfeed.domain.NotificationDay
import org.bonchhub.community.feature.notificationfeed.domain.NotificationDayLabel
import org.bonchhub.community.feature.notificationfeed.domain.NotificationRow
import org.bonchhub.community.feature.notificationfeed.domain.NotificationSource
import org.bonchhub.community.feature.notificationfeed.domain.notificationDayLabel
import org.bonchhub.community.navigation.AppLink
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

private val LeadingSize = 40.dp

@Composable
fun NotificationFeedRoute(
    onBack: () -> Unit,
    onOpenLink: (AppLink) -> Unit,
    onOpenSettings: () -> Unit,
    onSignIn: () -> Unit,
    viewModel: NotificationFeedViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.onResumed()
        onPauseOrDispose { }
    }
    NotificationFeedScreen(
        uiState = uiState,
        viewModel = viewModel,
        onBack = onBack,
        onOpenLink = onOpenLink,
        onOpenSettings = onOpenSettings,
        onSignIn = onSignIn,
    )
}

private sealed interface FeedSheet {
    data object Menu : FeedSheet
    data class Row(val key: String) : FeedSheet
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationFeedScreen(
    uiState: NotificationFeedUiState,
    viewModel: NotificationFeedViewModel,
    onBack: () -> Unit,
    onOpenLink: (AppLink) -> Unit,
    onOpenSettings: () -> Unit,
    onSignIn: () -> Unit,
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    var sheet by remember { mutableStateOf<FeedSheet?>(null) }
    var openAnnouncement by rememberSaveable { mutableStateOf<Int?>(null) }

    val refreshFailed = stringResource(R.string.notification_feed_refresh_failed)
    LaunchedEffect(uiState.status.error, uiState.hasVisibleRows) {
        if (uiState.status.error != null && uiState.hasVisibleRows) {
            snackbarHostState.showSnackbar(refreshFailed)
            viewModel.clearLoadError()
        }
    }

    val activate: (NotificationRow) -> Unit = { row ->
        viewModel.onOpened(row)
        when (val source = row.source) {
            is NotificationSource.Event -> feedEventLink(source.event)?.let(onOpenLink)
            is NotificationSource.Chat -> onOpenLink(feedChatLink(source.chat))
            is NotificationSource.Notice -> {
                val announcement = source.announcement
                if (announcement.hasDetails) {
                    openAnnouncement = announcement.id
                } else {
                    when (val target = announcementLinkTarget(announcement.link)) {
                        is AnnouncementLinkTarget.InApp -> onOpenLink(target.link)
                        is AnnouncementLinkTarget.Web -> context.openUrl(target.url)
                        null -> Unit
                    }
                }
            }
        }
    }

    DetailScaffold(
        title = stringResource(R.string.notification_feed_title),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        actions = {
            if (uiState.isSignedIn == true) {
                IconButton(onClick = { sheet = FeedSheet.Menu }) {
                    Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.notification_feed_more))
                }
            }
        },
    ) { padding ->
        ScrollToTopHandler(listState)
        val appBar = LocalCollapsingAppBar.current?.state
        var shownFilter by rememberSaveable { mutableStateOf<String?>(null) }
        LaunchedEffect(uiState.isSignedIn, uiState.filter) {
            if (uiState.isSignedIn != true) return@LaunchedEffect
            val name = uiState.filter?.name.orEmpty()
            val changed = shownFilter != null && shownFilter != name
            shownFilter = name
            if (!changed) return@LaunchedEffect
            listState.scrollToItem(0)
            if (appBar != null && appBar.heightOffset != 0f) {
                animate(appBar.heightOffset, 0f, animationSpec = BonchMotion.NavScroll) { value, _ ->
                    appBar.heightOffset = value
                }
                appBar.contentOffset = 0f
            }
        }
        CenteredContent(modifier = Modifier.padding(padding)) {
            Column(Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = uiState.categories.size > 1,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    NotificationFilterBar(
                        categories = uiState.categories,
                        selection = uiState.filter,
                        unreadByCategory = uiState.unreadByCategory,
                        onSelect = { category ->
                            viewModel.onFilterSelected(category)
                        },
                    )
                }

                PullToRefreshBox(
                    isRefreshing = uiState.status.isRefreshing,
                    onRefresh = viewModel::onRefresh,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    FeedBody(
                        uiState = uiState,
                        listState = listState,
                        viewModel = viewModel,
                        onActivate = activate,
                        onLongPress = { row -> sheet = FeedSheet.Row(row.key) },
                        onSignIn = onSignIn,
                    )
                }
            }
        }
    }

    when (val current = sheet) {
        FeedSheet.Menu -> BonchActionSheet(
            actions = listOf(
                BonchAction(
                    icon = BonchIcons.DoneAll,
                    label = stringResource(R.string.notification_feed_mark_all_read),
                    enabled = uiState.canMarkAllRead,
                    onClick = viewModel::markAllRead,
                ),
                BonchAction(
                    icon = Icons.Default.Delete,
                    label = stringResource(R.string.notification_feed_clear),
                    isDestructive = true,
                    enabled = uiState.canClear,
                    confirm = BonchConfirmation(
                        title = stringResource(R.string.notification_feed_clear_title),
                        confirmLabel = stringResource(R.string.notification_feed_clear),
                        body = stringResource(R.string.notification_feed_clear_body),
                    ),
                    onClick = viewModel::clear,
                ),
                BonchAction(
                    icon = Icons.Default.Settings,
                    label = stringResource(R.string.notification_feed_settings),
                    onClick = onOpenSettings,
                ),
            ),
            onDismiss = { sheet = null },
        )

        is FeedSheet.Row -> {
            val row = uiState.allRows.firstOrNull { it.key == current.key }
            if (row == null) {
                LaunchedEffect(current) { sheet = null }
            } else {
                BonchActionSheet(
                    title = rowTitle(row),
                    actions = rowActions(row, viewModel, activate),
                    onDismiss = { sheet = null },
                )
            }
        }

        null -> Unit
    }

    val announcement = openAnnouncement?.let { id ->
        uiState.allRows.firstNotNullOfOrNull { row ->
            (row.source as? NotificationSource.Notice)?.announcement?.takeIf { it.id == id }
        }
    }
    if (announcement != null) {
        AnnouncementSheet(
            announcement = announcement,
            onFollow = { target ->
                when (target) {
                    is AnnouncementLinkTarget.InApp -> onOpenLink(target.link)
                    is AnnouncementLinkTarget.Web -> context.openUrl(target.url)
                }
            },
            onDone = null,
            onClose = { openAnnouncement = null },
        )
    }
}

@Composable
private fun rowActions(
    row: NotificationRow,
    viewModel: NotificationFeedViewModel,
    activate: (NotificationRow) -> Unit,
): List<BonchAction> = buildList {
    if (row.leadsSomewhere) {
        add(
            BonchAction(
                icon = BonchIcons.OpenInNew,
                label = stringResource(R.string.notification_feed_open),
                onClick = { activate(row) },
            ),
        )
    }
    if (row.isUnread) {
        add(
            BonchAction(
                icon = BonchIcons.Drafts,
                label = stringResource(R.string.notification_feed_mark_read),
                onClick = { viewModel.markRead(row) },
            ),
        )
    }
    if (row.isDeletable) {
        add(
            BonchAction(
                icon = Icons.Default.Delete,
                label = stringResource(R.string.notification_feed_delete),
                isDestructive = true,
                onClick = { viewModel.delete(row) },
            ),
        )
    }
}

@Composable
private fun FeedBody(
    uiState: NotificationFeedUiState,
    listState: LazyListState,
    viewModel: NotificationFeedViewModel,
    onActivate: (NotificationRow) -> Unit,
    onLongPress: (NotificationRow) -> Unit,
    onSignIn: () -> Unit,
) {
    val settled = rememberSettled()
    val error = uiState.status.error
    when {
        uiState.isSignedIn == null -> Box(Modifier.fillMaxSize())

        uiState.isSignedIn == false -> FullPage {
            MessageState(
                icon = BonchIcons.Notifications,
                title = stringResource(R.string.notification_feed_signed_out_title),
                body = stringResource(R.string.notification_feed_signed_out_body),
                action = { Button(onClick = onSignIn) { Text(stringResource(R.string.notification_feed_sign_in)) } },
            )
        }

        uiState.hasVisibleRows -> FeedList(
            uiState = uiState,
            listState = listState,
            viewModel = viewModel,
            onActivate = onActivate,
            onLongPress = onLongPress,
        )

        uiState.filter != null -> FullPage {
            MessageState(
                icon = BonchIcons.FilterList,
                title = stringResource(R.string.notification_feed_filter_empty_title),
                body = stringResource(R.string.notification_feed_filter_empty_body),
            )
        }

        !uiState.isFeedLoaded && error != null -> FullPage {
            ErrorState(error = error, onRetry = viewModel::onRefresh)
        }

        !uiState.isFeedLoaded -> if (settled) SectionSkeleton(rows = 6) else Box(Modifier.fillMaxSize())

        else -> FullPage {
            MessageState(
                icon = BonchIcons.NotificationsOff,
                title = stringResource(R.string.notification_feed_empty_title),
                body = stringResource(R.string.notification_feed_empty_body),
            )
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

@Composable
private fun FeedList(
    uiState: NotificationFeedUiState,
    listState: LazyListState,
    viewModel: NotificationFeedViewModel,
    onActivate: (NotificationRow) -> Unit,
    onLongPress: (NotificationRow) -> Unit,
) {
    val onReachedEnd by rememberUpdatedState(viewModel::onReachedEnd)
    LaunchedEffect(listState) {
        snapshotFlow {
            val layout = listState.layoutInfo
            val last = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            (last >= layout.totalItemsCount - 3) to layout.totalItemsCount
        }
            .distinctUntilChanged()
            .filter { (atEnd, _) -> atEnd }
            .collect { onReachedEnd() }
    }

    val currentUserId = uiState.currentUserId
    LazyColumn(
        state = listState,
        modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
    ) {
        uiState.days.forEach { day ->
            daySection(
                day = day,
                uiState = uiState,
                currentUserId = currentUserId,
                viewModel = viewModel,
                onActivate = onActivate,
                onLongPress = onLongPress,
            )
        }
        if (uiState.hasMore) {
            item(key = "footer", contentType = "footer") {
                Box(
                    Modifier.fillMaxWidth().padding(vertical = 16.dp).animateItem(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (uiState.loadMoreFailed) {
                        TextButton(onClick = viewModel::onRetryLoadMore) {
                            Text(
                                stringResource(R.string.notification_feed_load_more_failed) + " · " +
                                    stringResource(R.string.action_retry),
                            )
                        }
                    } else {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
                    }
                }
            }
        }
    }
}

private fun LazyListScope.daySection(
    day: NotificationDay,
    uiState: NotificationFeedUiState,
    currentUserId: String?,
    viewModel: NotificationFeedViewModel,
    onActivate: (NotificationRow) -> Unit,
    onLongPress: (NotificationRow) -> Unit,
) {
    item(key = "day-${day.date}", contentType = "day") {
        BonchSectionHeader(text = dayTitle(notificationDayLabel(day.date, uiState.today)), modifier = Modifier.animateItem())
    }
    val count = day.rows.size
    day.rows.forEachIndexed { index, row ->
        item(key = row.key, contentType = "row") {
            SwipeableNotificationRow(
                row = row,
                currentUserId = currentUserId,
                shape = BonchListDefaults.animatedRowShape(index, count),
                onOpen = { onActivate(row) },
                onLongPress = { onLongPress(row) }.takeIf { row.source !is NotificationSource.Chat },
                onMarkRead = { viewModel.markRead(row) },
                onDelete = { viewModel.delete(row) },
                modifier = Modifier
                    .animateItem()
                    .padding(bottom = if (index == count - 1) 0.dp else BonchListDefaults.RowSpacing),
            )
        }
    }
}

@Composable
private fun dayTitle(label: NotificationDayLabel): String = when (label) {
    NotificationDayLabel.Today -> stringResource(R.string.notification_feed_today)
    NotificationDayLabel.Yesterday -> stringResource(R.string.notification_feed_yesterday)
    is NotificationDayLabel.Date -> if (label.withYear) formatFullDate(label.date) else formatDayMonth(label.date)
}

@Composable
private fun SwipeableNotificationRow(
    row: NotificationRow,
    currentUserId: String?,
    shape: Shape,
    onOpen: () -> Unit,
    onLongPress: (() -> Unit)?,
    onMarkRead: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val canRead = row.isUnread
    val canDelete = row.isDeletable
    if (!canRead && !canDelete) {
        NotificationRowTile(row, currentUserId, shape, onOpen, onLongPress, modifier)
        return
    }
    val scope = rememberCoroutineScope()
    val state = rememberSwipeToDismissBoxState(positionalThreshold = { width -> width * 0.35f })
    SwipeToDismissBox(
        state = state,
        modifier = modifier.clip(shape),
        enableDismissFromStartToEnd = canRead,
        enableDismissFromEndToStart = canDelete,
        backgroundContent = { SwipeBackground(state.dismissDirection) },
        onDismiss = { direction ->
            when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    onMarkRead()
                    scope.launch { state.reset() }
                }
                SwipeToDismissBoxValue.EndToStart -> onDelete()
                SwipeToDismissBoxValue.Settled -> Unit
            }
        },
    ) {
        NotificationRowTile(row, currentUserId, shape, onOpen, onLongPress)
    }
}

@Composable
private fun SwipeBackground(direction: SwipeToDismissBoxValue) {
    val accents = LocalAccentPalette.current
    val (container, content, alignment) = when (direction) {
        SwipeToDismissBoxValue.StartToEnd -> Triple(accents.blue.container, accents.blue.onContainer, Alignment.CenterStart)
        SwipeToDismissBoxValue.EndToStart -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Alignment.CenterEnd,
        )
        SwipeToDismissBoxValue.Settled -> return
    }
    Box(
        modifier = Modifier.fillMaxSize().background(container).padding(horizontal = 24.dp),
        contentAlignment = alignment,
    ) {
        Icon(
            imageVector = if (direction == SwipeToDismissBoxValue.StartToEnd) BonchIcons.Drafts else Icons.Default.Delete,
            contentDescription = null,
            tint = content,
        )
    }
}

@Composable
private fun NotificationRowTile(
    row: NotificationRow,
    currentUserId: String?,
    shape: Shape,
    onOpen: () -> Unit,
    onLongPress: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val readState = stringResource(
        if (row.isRead) R.string.notification_feed_spoken_read else R.string.notification_feed_spoken_unread,
    )
    val stated = row.isUnread || row.isRead
    BonchListRow(
        shape = shape,
        modifier = modifier.semantics { if (stated) stateDescription = readState },
        onClick = onOpen,
        onLongClick = onLongPress,
        onLongClickLabel = stringResource(R.string.notification_feed_row_actions),
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.Top) {
            Leading(row)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = rowTitle(row),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (row.isRead) null else FontWeight.Medium,
                            color = if (row.isRead) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        row.repeatCount?.let { repeats ->
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.notification_feed_repeats, repeats),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(percent = 50))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatChatTime(row.date),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TrailingMark(row)
                }
                val body = rowBody(row, currentUserId)
                if (body.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun Leading(row: NotificationRow) {
    when (val source = row.source) {
        is NotificationSource.Chat -> {
            val chat = source.chat
            val group = chat.group
            if (group != null) {
                GroupAvatar(title = group.title, photo = group.photo, size = LeadingSize)
            } else {
                BonchAvatar(name = chat.peer.displayName, size = LeadingSize, photoUrl = chat.peer.avatarUrl)
            }
        }
        is NotificationSource.Notice -> Glyph(
            icon = BonchIcons.Campaign,
            accent = categoryAccent(null),
            isRead = row.isRead,
        )
        is NotificationSource.Event -> {
            val look = notificationLook(source.event.kind)
            Glyph(
                icon = look.icon,
                accent = look.accent ?: AccentColors(
                    accent = MaterialTheme.colorScheme.onSurfaceVariant,
                    container = MaterialTheme.colorScheme.surfaceContainerHighest,
                    onContainer = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                isRead = row.isRead,
            )
        }
    }
}

@Composable
private fun Glyph(
    icon: ImageVector,
    accent: AccentColors,
    isRead: Boolean,
) {
    Box(
        modifier = Modifier
            .size(LeadingSize)
            .clip(CircleShape)
            .background(if (isRead) MaterialTheme.colorScheme.surfaceContainerHighest else accent.container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isRead) accent.accent else accent.onContainer,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun TrailingMark(row: NotificationRow) {
    val count = row.chatUnreadCount
    when {
        count != null -> {
            val chat = (row.source as? NotificationSource.Chat)?.chat
            val spoken = pluralStringResource(R.plurals.notification_feed_chat_unread_spoken, count, count)
            Spacer(Modifier.width(8.dp))
            Badge(
                containerColor = if (chat?.isMuted == true) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else {
                    MaterialTheme.colorScheme.primary
                },
                contentColor = if (chat?.isMuted == true) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onPrimary
                },
                modifier = Modifier.semantics { stateDescription = spoken },
            ) {
                Text(count.coerceAtMost(MAX_BADGE_COUNT).toString())
            }
        }
        row.isUnread -> {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

private const val MAX_BADGE_COUNT = 999

private val NotificationRow.leadsSomewhere: Boolean
    get() = when (val source = source) {
        is NotificationSource.Event -> feedEventLink(source.event) != null
        is NotificationSource.Notice -> source.announcement.hasDetails || announcementLinkTarget(source.announcement.link) != null
        is NotificationSource.Chat -> true
    }

@Composable
private fun rowTitle(row: NotificationRow): String = when (val source = row.source) {
    is NotificationSource.Event -> source.event.title
    is NotificationSource.Notice -> source.announcement.title
    is NotificationSource.Chat -> source.chat.peer.displayName
}

@Composable
private fun rowBody(row: NotificationRow, currentUserId: String?): String = when (val source = row.source) {
    is NotificationSource.Event -> source.event.body
    is NotificationSource.Notice -> source.announcement.description
    is NotificationSource.Chat -> chatPreview(source.chat, currentUserId)
}

@Composable
private fun chatPreview(chat: ChatSummary, currentUserId: String?): String {
    val preview = chat.preview ?: return stringResource(R.string.notification_feed_new_message)
    val serviceStrings = rememberServiceStrings()
    val service = preview.service
    val text = when {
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
    }.replace('\n', ' ')
    val author = if (chat.isGroup && service == null && !preview.isOwn && !preview.isDeleted) {
        chat.memberNames[preview.senderUserId]?.let(::shortNameOf)
    } else {
        null
    }
    return if (author != null) stringResource(R.string.group_preview_author, author) + text else text
}
