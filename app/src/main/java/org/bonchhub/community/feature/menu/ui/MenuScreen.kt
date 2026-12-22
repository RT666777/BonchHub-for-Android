package org.bonchhub.community.feature.menu.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.saveable.rememberSaveable
import org.bonchhub.community.core.designsystem.component.SearchQueryEffect
import org.bonchhub.community.core.winter.WinterMood
import org.bonchhub.community.core.winter.WinterScaffold
import org.bonchhub.community.core.winter.winterBarColors
import org.bonchhub.community.feature.search.domain.SearchItem
import org.bonchhub.community.feature.search.domain.SearchSection
import org.bonchhub.community.feature.search.ui.MenuSearchFieldRow
import org.bonchhub.community.feature.search.ui.MenuSearchPage
import org.bonchhub.community.feature.search.ui.MenuSearchUiState
import org.bonchhub.community.feature.search.ui.MenuSearchViewModel
import org.bonchhub.community.feature.search.ui.MenuWithSearch
import org.bonchhub.community.feature.search.ui.SearchResultActions
import org.bonchhub.community.feature.search.ui.SearchTarget
import org.bonchhub.community.feature.search.ui.searchTargetOf
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.IconButton
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.semantics.stateDescription
import org.bonchhub.community.navigation.NotificationFeedDestination
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchBadge
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LocalCollapsingAppBar
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.ui.openUrl
import org.bonchhub.community.feature.groupboard.domain.GroupMenuBadge
import org.bonchhub.community.feature.menu.ui.components.AccountSheet
import org.bonchhub.community.feature.menu.ui.components.LinkAccountSheet
import org.bonchhub.community.feature.tasks.domain.MenuTaskBadge
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

private val AccountAvatarSize = 48.dp

@Composable
fun MenuRoute(
    onOpenSection: (Any) -> Unit,
    onSignIn: () -> Unit,
    onOpenSearchResult: (SearchTarget) -> Unit,
    onShowAllResults: (query: String, section: SearchSection) -> Unit,
    onSuggest: () -> Unit,
    viewModel: MenuViewModel = hiltViewModel(),
    searchViewModel: MenuSearchViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val searchState by searchViewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.onResumed()
        onPauseOrDispose { }
    }
    val searchField = rememberSaveable(saver = TextFieldState.Saver) { TextFieldState() }
    SearchQueryEffect(searchField, searchViewModel::onQueryChanged)

    MenuScreen(
        uiState = uiState,
        onOpenSection = onOpenSection,
        onSignIn = onSignIn,
        onSignOut = viewModel::onSignOut,
        search = MenuSearch(
            state = searchState,
            field = searchField,
            onActivate = searchViewModel::activate,
            onClose = {
                searchField.clearText()
                searchViewModel.deactivate()
            },
            consumeFocusRequest = searchViewModel::consumeFocusRequest,
            onOpened = searchViewModel::onOpened,
            onOpenResult = onOpenSearchResult,
            onShowAll = { section -> onShowAllResults(searchState.shownQuery, section) },
            onRetry = searchViewModel::retry,
            onSuggest = onSuggest,
            onExample = { example -> searchField.setTextAndPlaceCursorAtEnd(example) },
            onRemoveRecent = searchViewModel::removeRecent,
            onClearRecents = searchViewModel::clearRecents,
        ),
    )
}

class MenuSearch(
    val state: MenuSearchUiState,
    val field: TextFieldState,
    val onActivate: () -> Unit,
    val onClose: () -> Unit,
    val consumeFocusRequest: () -> Boolean,
    val onOpened: (SearchItem) -> Unit,
    val onOpenResult: (SearchTarget) -> Unit,
    val onShowAll: (SearchSection) -> Unit,
    val onRetry: () -> Unit,
    val onSuggest: () -> Unit,
    val onExample: (String) -> Unit,
    val onRemoveRecent: (SearchItem) -> Unit,
    val onClearRecents: () -> Unit,
)

private sealed interface MenuSheet {
    data class Locked(val entry: MenuEntry) : MenuSheet
    data object Account : MenuSheet

    data object LockedNotifications : MenuSheet

    data class LockedResult(val title: String) : MenuSheet
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuScreen(
    uiState: MenuUiState,
    onOpenSection: (Any) -> Unit,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    search: MenuSearch,
) {
    var sheet by remember { mutableStateOf<MenuSheet?>(null) }
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val listState = rememberLazyListState()
    val resultsState = rememberLazyListState()

    BackHandler(enabled = search.state.isActive, onBack = search.onClose)

    val openResult: (SearchItem) -> Unit = { item ->
        when (val target = searchTargetOf(item, search.state.isSignedIn)) {
            null -> Unit
            SearchTarget.NeedsAccount -> sheet = MenuSheet.LockedResult(item.title)
            SearchTarget.MenuRoot -> {
                search.onOpened(item)
                search.onClose()
            }
            else -> {
                search.onOpened(item)
                search.onOpenResult(target)
            }
        }
    }
    val resultActions = remember(search) {
        SearchResultActions(
            onOpen = openResult,
            onShowAll = search.onShowAll,
            onRetry = search.onRetry,
            onSuggest = search.onSuggest,
            onExample = search.onExample,
            onRemoveRecent = search.onRemoveRecent,
            onClearRecents = search.onClearRecents,
        )
    }

    MenuWithSearch(
        isSearchActive = search.state.isActive,
        search = { scope ->
            MenuSearchPage(
                animatedVisibilityScope = scope,
                state = search.state,
                field = search.field,
                listState = resultsState,
                consumeFocusRequest = search.consumeFocusRequest,
                onClose = search.onClose,
                actions = resultActions,
            )
        },
    ) { scope ->
        val barColors = winterBarColors()
        WinterScaffold(
            mood = WinterMood.BACKDROP,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.nav_menu)) },
                    actions = {
                        NotificationsBell(
                            unread = uiState.notificationsUnread,
                            onClick = {
                                if (uiState.isAccountLinked) {
                                    onOpenSection(NotificationFeedDestination)
                                } else {
                                    sheet = MenuSheet.LockedNotifications
                                }
                            },
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = barColors.resting,
                        scrolledContainerColor = barColors.scrolled,
                    ),
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { innerPadding ->
            CompositionLocalProvider(LocalCollapsingAppBar provides scrollBehavior) {
                ScrollToTopHandler(listState)

                CenteredContent(modifier = Modifier.padding(innerPadding)) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                    ) {
                        item(key = "search") {
                            MenuSearchFieldRow(animatedVisibilityScope = scope, onClick = search.onActivate)
                        }

                        item(key = "account") {
                            AccountCard(
                                accountName = uiState.accountName,
                                groupName = uiState.groupName,
                                onClick = { sheet = MenuSheet.Account },
                            )
                        }

                        MenuSection.entries.forEach { section ->
                            item(key = section.name) {
                                BonchListSection(
                                    items = section.entries,
                                    header = stringResource(section.titleRes),
                                    footer = section.lockedFooterRes
                                        ?.takeIf { section.entries.any(uiState::isLocked) }
                                        ?.let { stringResource(it) },
                                ) { entry, shape ->
                                    MenuRow(
                                        entry = entry,
                                        shape = shape,
                                        isLocked = uiState.isLocked(entry),
                                        count = if (entry == MenuEntry.TASKS) uiState.tasks else null,
                                        groupBadge = if (entry == MenuEntry.GROUP_BOARD) uiState.groupBoard else null,
                                        datingLikes = if (entry == MenuEntry.DATING) uiState.datingLikes else 0,
                                        onClick = {
                                            if (uiState.isLocked(entry)) {
                                                sheet = MenuSheet.Locked(entry)
                                            } else if (entry.url != null) {
                                                context.openUrl(entry.url)
                                            } else if (entry.route != null) {
                                                onOpenSection(entry.route)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    when (val current = sheet) {
        MenuSheet.LockedNotifications -> LinkAccountSheet(
            title = stringResource(
                R.string.menu_link_sheet_title,
                stringResource(R.string.notification_feed_title),
            ),
            onLink = {
                onSignIn()
                sheet = null
            },
            onDismiss = { sheet = null },
        )

        is MenuSheet.LockedResult -> LinkAccountSheet(
            title = stringResource(R.string.menu_link_sheet_title, current.title),
            onLink = {
                onSignIn()
                sheet = null
            },
            onDismiss = { sheet = null },
        )

        is MenuSheet.Locked -> LinkAccountSheet(
            title = stringResource(
                R.string.menu_link_sheet_title,
                stringResource(current.entry.titleRes),
            ),
            onLink = {
                onSignIn()
                sheet = null
            },
            onDismiss = { sheet = null },
        )

        MenuSheet.Account -> if (uiState.accountName != null) {
            AccountSheet(
                name = uiState.accountName,
                groupName = uiState.groupName,
                onUnlink = {
                    onSignOut()
                    sheet = null
                },
                onDismiss = { sheet = null },
            )
        } else {
            LinkAccountSheet(
                title = stringResource(R.string.menu_account_not_linked),
                onLink = {
                    onSignIn()
                    sheet = null
                },
                onDismiss = { sheet = null },
            )
        }

        null -> Unit
    }
}

@Composable
private fun NotificationsBell(unread: Int, onClick: () -> Unit) {
    val label = stringResource(R.string.notification_feed_bell)
    val state = if (unread > 0) {
        pluralStringResource(R.plurals.notification_feed_bell_unread, unread, unread)
    } else {
        stringResource(R.string.notification_feed_bell_all_read)
    }
    IconButton(
        onClick = onClick,
        modifier = Modifier.semantics {
            contentDescription = label
            stateDescription = state
        },
    ) {
        BadgedBox(
            badge = {
                AnimatedVisibility(visible = unread > 0, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                    Badge()
                }
            },
        ) {
            Icon(
                imageVector = if (unread > 0) Icons.Filled.Notifications else Icons.Outlined.Notifications,
                contentDescription = null,
            )
        }
    }
}

@Composable
private fun AccountCard(
    accountName: String?,
    groupName: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLinked = accountName != null

    BonchListRow(
        shape = BonchListDefaults.RowShape,
        modifier = modifier.padding(top = 8.dp, bottom = 4.dp),
        onClick = onClick,
        containerColor = if (isLinked) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    ) {
        val contentColor = if (isLinked) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        }

        if (accountName != null) {
            BonchAvatar(name = accountName, size = AccountAvatarSize)
        } else {
            Icon(
                imageVector = Icons.Outlined.AccountCircle,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(AccountAvatarSize),
            )
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = accountName ?: stringResource(R.string.menu_account_not_linked),
                style = MaterialTheme.typography.titleMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = groupName
                    ?: stringResource(
                        if (isLinked) R.string.account_no_group else R.string.menu_account_link_hint,
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = if (isLinked) MaterialTheme.colorScheme.onSurfaceVariant else contentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = if (isLinked) MaterialTheme.colorScheme.onSurfaceVariant else contentColor,
        )
    }
}

@Composable
private fun MenuRow(
    entry: MenuEntry,
    shape: androidx.compose.ui.graphics.Shape,
    isLocked: Boolean,
    onClick: () -> Unit,
    count: MenuTaskBadge? = null,
    groupBadge: GroupMenuBadge? = null,
    datingLikes: Int = 0,
) {
    val accent = entry.accent()

    BonchListRow(shape = shape, onClick = onClick) {
        BonchRowIcon(
            icon = entry.icon(),
            container = accent.container,
            tint = accent.onContainer,
            enabled = !isLocked,
        )
        Spacer(Modifier.width(14.dp))
        val groupSummary = groupBadge?.takeIf { !isLocked && it.total > 0 }?.let { groupBadgeSummary(it) }
        BonchRowText(
            title = stringResource(entry.titleRes),
            subtitle = groupSummary ?: stringResource(entry.subtitleRes),
            titleColor = if (isLocked) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            titleMaxLines = 1,
        )
        Spacer(Modifier.width(8.dp))
        if (!isLocked && count != null && count.total > 0) {
            TaskCount(count)
            Spacer(Modifier.width(8.dp))
        }
        if (!isLocked && datingLikes > 0) {
            DatingLikesCount(datingLikes)
            Spacer(Modifier.width(8.dp))
        }
        if (groupSummary != null && groupBadge != null) {
            Text(
                text = groupBadge.total.toString(),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clearAndSetSemantics {},
            )
            Spacer(Modifier.width(8.dp))
        }
        when {
            isLocked -> Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = stringResource(R.string.menu_locked),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )

            entry.url != null -> Icon(
                imageVector = BonchIcons.OpenInNew,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )

            entry.isComingSoon -> BonchBadge(
                text = stringResource(R.string.label_coming_soon),
                container = MaterialTheme.colorScheme.surfaceContainerHighest,
                content = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            else -> Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun groupBadgeSummary(badge: GroupMenuBadge): String = buildList {
    if (badge.unread > 0) add(pluralStringResource(R.plurals.menu_group_board_unread, badge.unread, badge.unread))
    if (badge.proposals > 0) add(pluralStringResource(R.plurals.menu_group_board_proposals, badge.proposals, badge.proposals))
}.joinToString(" · ")

@Composable
private fun TaskCount(count: MenuTaskBadge) {
    val spoken = buildList {
        if (count.overdue > 0) add(stringResource(R.string.menu_tasks_overdue_spoken, count.overdue))
        if (count.dueToday > 0) add(stringResource(R.string.menu_tasks_due_spoken, count.dueToday))
    }.joinToString(", ")
    val modifier = Modifier.semantics { contentDescription = spoken }
    if (count.overdue > 0) {
        BonchBadge(
            text = count.total.toString(),
            container = MaterialTheme.colorScheme.error,
            content = MaterialTheme.colorScheme.onError,
            modifier = modifier,
        )
    } else {
        Text(
            text = count.total.toString(),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
    }
}

@Composable
private fun DatingLikesCount(count: Int) {
    val spoken = pluralStringResource(R.plurals.menu_dating_likes_spoken, count, count)
    BonchBadge(
        text = count.toString(),
        container = MaterialTheme.colorScheme.error,
        content = MaterialTheme.colorScheme.onError,
        modifier = Modifier.semantics { contentDescription = spoken },
    )
}

@Composable
internal fun MenuEntry.accent(): AccentColors = with(LocalAccentPalette.current) {
    when (this@accent) {
        MenuEntry.TASKS -> blue
        MenuEntry.GROUP_BOARD -> indigo
        MenuEntry.DIARY -> purple
        MenuEntry.ATTESTATION -> pink
        MenuEntry.RECORD_BOOK -> red
        MenuEntry.STUDY_PLAN -> orange
        MenuEntry.SEMESTER_PROGRESS -> green
        MenuEntry.NAVIGATOR -> cyan
        MenuEntry.AUTO_ATTENDANCE -> teal
        MenuEntry.TEACHERS -> green
        MenuEntry.FEED -> pink
        MenuEntry.DATING -> red
        MenuEntry.PUBLIC_USERS -> orange
        MenuEntry.APP_STATUS -> blue
        MenuEntry.ELECTIVES -> indigo
        MenuEntry.TEACHER_SURVEY -> orange
        MenuEntry.CERTIFICATES -> blue
        MenuEntry.SERVICE_ACCESS -> cyan
        MenuEntry.LIBRARY -> purple
    }
}

@Composable
internal fun MenuEntry.icon(): ImageVector = when (this) {
    MenuEntry.FEED -> BonchIcons.Forum
    MenuEntry.DATING -> Icons.Filled.Favorite
    MenuEntry.TASKS -> BonchIcons.Checklist
    MenuEntry.GROUP_BOARD -> BonchIcons.Group
    MenuEntry.DIARY -> BonchIcons.MenuBook
    MenuEntry.ATTESTATION -> BonchIcons.FactCheck
    MenuEntry.RECORD_BOOK -> BonchIcons.Description
    MenuEntry.STUDY_PLAN -> BonchIcons.School
    MenuEntry.SEMESTER_PROGRESS -> BonchIcons.FormatListNumbered
    MenuEntry.AUTO_ATTENDANCE -> BonchIcons.EventAvailable
    MenuEntry.TEACHERS -> BonchIcons.People
    MenuEntry.PUBLIC_USERS -> Icons.Default.AccountCircle
    MenuEntry.NAVIGATOR -> Icons.Default.Place
    MenuEntry.APP_STATUS -> BonchIcons.BarChart
    MenuEntry.ELECTIVES -> BonchIcons.TouchApp
    MenuEntry.TEACHER_SURVEY -> BonchIcons.HowToReg
    MenuEntry.CERTIFICATES -> BonchIcons.Description
    MenuEntry.SERVICE_ACCESS -> BonchIcons.Wifi
    MenuEntry.LIBRARY -> BonchIcons.LocalLibrary
}
