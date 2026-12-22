package org.bonchhub.community.feature.users.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSearchField
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.ErrorState
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.SearchQueryEffect
import org.bonchhub.community.core.designsystem.component.SectionSkeleton
import org.bonchhub.community.core.designsystem.component.StatusEmojiIcon
import org.bonchhub.community.core.designsystem.component.bonchListSection
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.feature.presence.domain.UserPresence
import org.bonchhub.community.feature.presence.ui.PresenceAvatar
import org.bonchhub.community.feature.username.domain.Username
import org.bonchhub.community.feature.users.ui.components.OnlineShelf
import org.bonchhub.community.feature.users.domain.DirectoryMatch
import org.bonchhub.community.feature.users.domain.PublicUser
import org.bonchhub.community.feature.users.domain.directorySearchMatch

private const val PREFETCH_DISTANCE = 5

private val ListGutter = 12.dp

@Composable
fun PublicUsersRoute(
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    @StringRes titleRes: Int = R.string.menu_public_users,
    onNewGroup: (() -> Unit)? = null,
    viewModel: PublicUsersViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    PublicUsersScreen(
        uiState = uiState,
        onBack = onBack,
        onOpenProfile = onOpenProfile,
        titleRes = titleRes,
        onQueryChanged = viewModel::onQueryChanged,
        onLoadMore = viewModel::onLoadMore,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
        onUserShown = viewModel::onUserShown,
        onUserHidden = viewModel::onUserHidden,
        onNewGroup = onNewGroup,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PublicUsersScreen(
    uiState: PublicUsersUiState,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onQueryChanged: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onUserShown: (String) -> Unit = {},
    onUserHidden: (String) -> Unit = {},
    @StringRes titleRes: Int = R.string.menu_public_users,
    onNewGroup: (() -> Unit)? = null,
) {
    val listState = rememberLazyListState()
    val searchState = rememberTextFieldState()
    SearchQueryEffect(searchState, onQueryChanged)

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - PREFETCH_DISTANCE
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { shouldLoadMore }.collect { if (it) onLoadMore() }
    }

    DetailScaffold(title = stringResource(titleRes), onBack = onBack) { padding ->
        ScrollToTopHandler(listState)

        CenteredContent(modifier = Modifier.padding(padding)) {
            Column(modifier = Modifier.fillMaxSize()) {
                BonchSearchField(
                    state = searchState,
                    placeholder = stringResource(R.string.users_search),
                )

                PullToRefreshBox(
                    isRefreshing = uiState.isRefreshing,
                    onRefresh = onRefresh,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
                        contentPadding = PaddingValues(start = ListGutter, end = ListGutter, bottom = 32.dp),
                    ) {
                        if (onNewGroup != null && uiState.query.isBlank()) {
                            item(key = "new-group") {
                                NewGroupRow(onClick = onNewGroup)
                            }
                        }

                        item(key = "online") {
                            OnlineShelfSlot(uiState = uiState, onOpenProfile = onOpenProfile)
                        }

                        when {
                            uiState.users.isNotEmpty() -> {
                                bonchListSection(
                                    items = uiState.users,
                                    sectionKey = "users",
                                    key = { it.userId },
                                ) { user, shape ->
                                    UserRow(
                                        user = user,
                                        query = uiState.query,
                                        presence = uiState.presence[user.userId],
                                        shape = shape,
                                        onClick = { onOpenProfile(user.userId) },
                                    )
                                    DisposableEffect(user.userId) {
                                        onUserShown(user.userId)
                                        onDispose { onUserHidden(user.userId) }
                                    }
                                }
                                if (uiState.isLoadingMore) {
                                    item(key = "more") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 16.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.width(24.dp),
                                                strokeWidth = 2.dp,
                                            )
                                        }
                                    }
                                }
                            }

                            uiState.isLoading -> item(key = "skeleton") { SectionSkeleton(rows = 5) }

                            uiState.error != null -> item(key = "error") {
                                ErrorState(
                                    error = uiState.error,
                                    onRetry = onRetry,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                                )
                            }

                            uiState.hasLoadedOnce -> item(key = "empty") {
                                MessageState(
                                    icon = BonchIcons.People,
                                    title = stringResource(
                                        if (uiState.query.isNotBlank()) {
                                            R.string.users_nothing_found
                                        } else {
                                            R.string.users_empty_title
                                        },
                                    ),
                                    body = stringResource(
                                        if (uiState.query.isNotBlank()) {
                                            R.string.users_nothing_found_body
                                        } else {
                                            R.string.users_empty_body
                                        },
                                    ),
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineShelfSlot(uiState: PublicUsersUiState, onOpenProfile: (String) -> Unit) {
    AnimatedVisibility(
        visible = uiState.online.isNotEmpty() && uiState.query.isBlank(),
        enter = fadeIn(BonchMotion.Effects) + expandVertically(BonchMotion.Expand),
        exit = fadeOut(BonchMotion.Effects) + shrinkVertically(BonchMotion.Expand),
    ) {
        OnlineShelf(
            users = uiState.online,
            labels = uiState.onlineLabels,
            presence = uiState.presence,
            gutter = ListGutter,
            onOpenProfile = onOpenProfile,
        )
    }
}

@Composable
private fun UserRow(
    user: PublicUser,
    query: String,
    presence: UserPresence?,
    shape: Shape,
    onClick: () -> Unit,
) {
    val subtitle = when (user.directorySearchMatch(query)) {
        DirectoryMatch.USERNAME -> user.username?.let(Username::display)
        DirectoryMatch.NAME, null -> user.status
    }

    BonchListRow(shape = shape, onClick = onClick) {
        PresenceAvatar(
            name = user.displayName,
            photoUrl = user.avatarUrl,
            size = 44.dp,
            presence = presence,
            ringColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = user.displayName,
            subtitle = subtitle,
            titleMaxLines = 1,
            titleTrailing = user.emoji?.let { { StatusEmojiIcon(it) } },
        )
    }
}

@Composable
private fun NewGroupRow(onClick: () -> Unit) {
    org.bonchhub.community.core.designsystem.component.BonchListRow(
        shape = org.bonchhub.community.core.designsystem.component.BonchListDefaults.RowShape,
        onClick = onClick,
        modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
    ) {
        org.bonchhub.community.core.designsystem.component.BonchRowIcon(
            icon = BonchIcons.GroupAdd,
            container = androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer,
            tint = androidx.compose.material3.MaterialTheme.colorScheme.onPrimaryContainer,
        )
        androidx.compose.foundation.layout.Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = stringResource(R.string.group_new),
            subtitle = stringResource(R.string.group_new_subtitle),
        )
    }
}
