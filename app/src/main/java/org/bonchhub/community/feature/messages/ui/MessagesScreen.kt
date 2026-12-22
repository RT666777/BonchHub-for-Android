package org.bonchhub.community.feature.messages.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Create
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalCollapsingAppBar
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.winter.WinterMood
import org.bonchhub.community.core.winter.WinterScaffold
import org.bonchhub.community.core.winter.winterBarColors
import org.bonchhub.community.feature.messenger.ui.chats.ChatListSection
import org.bonchhub.community.feature.messenger.ui.chats.ChatListUiState
import org.bonchhub.community.feature.messenger.ui.chats.ChatListViewModel
import org.bonchhub.community.feature.messenger.domain.ChatSummary
import org.bonchhub.community.feature.messenger.ui.groups.GroupFailure
import org.bonchhub.community.feature.messenger.ui.groups.GroupFailureSheet
import org.bonchhub.community.feature.teacherchats.ui.TeacherThreadsSection
import org.bonchhub.community.feature.teacherchats.ui.TeacherThreadsUiState
import org.bonchhub.community.feature.teacherchats.ui.TeacherThreadsViewModel
import kotlinx.coroutines.launch

enum class MessagesSection(val titleRes: Int) {
    USERS(R.string.messages_section_users),
    TEACHERS(R.string.messages_section_teachers),
}

private val SectionContentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 20.dp, bottom = 16.dp)

@Composable
fun MessagesRoute(
    requestedSection: MessagesSection?,
    onSectionRequestHandled: () -> Unit,
    onOpenChat: (Long) -> Unit,
    onNewChat: () -> Unit,
    onOpenTeacherThread: (String) -> Unit,
    onOpenGroupFiles: () -> Unit,
    onComposeLetter: () -> Unit,
    onSignIn: () -> Unit,
    chatsViewModel: ChatListViewModel = hiltViewModel(),
    teachersViewModel: TeacherThreadsViewModel = hiltViewModel(),
) {
    val chatsState by chatsViewModel.uiState.collectAsStateWithLifecycle()
    val teachersState by teachersViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        chatsViewModel.onOpened()
        teachersViewModel.onOpened()
    }

    var groupFailure by remember { mutableStateOf<GroupFailure?>(null) }
    LaunchedEffect(chatsViewModel) {
        chatsViewModel.events.collect { groupFailure = it }
    }
    groupFailure?.let { failure ->
        GroupFailureSheet(failure = failure, onDismiss = { groupFailure = null })
    }

    MessagesScreen(
        requestedSection = requestedSection,
        onSectionRequestHandled = onSectionRequestHandled,
        chatsState = chatsState,
        teachersState = teachersState,
        snackbarHostState = snackbarHostState,
        onOpenChat = onOpenChat,
        onNewChat = onNewChat,
        onRefreshChats = chatsViewModel::onRefresh,
        onRetryChats = chatsViewModel::onRetry,
        onMuteChat = chatsViewModel::onToggleMuted,
        onDeleteChat = chatsViewModel::onDeleteChat,
        onLeaveGroup = chatsViewModel::onLeaveGroup,
        onOpenTeacherThread = onOpenTeacherThread,
        onRefreshTeachers = teachersViewModel::onRefresh,
        onRetryTeachers = teachersViewModel::onRetry,
        onOpenGroupFiles = onOpenGroupFiles,
        onComposeLetter = onComposeLetter,
        onSignIn = onSignIn,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessagesScreen(
    requestedSection: MessagesSection?,
    onSectionRequestHandled: () -> Unit,
    chatsState: ChatListUiState,
    teachersState: TeacherThreadsUiState,
    snackbarHostState: SnackbarHostState,
    onOpenChat: (Long) -> Unit,
    onNewChat: () -> Unit,
    onRefreshChats: () -> Unit,
    onRetryChats: () -> Unit,
    onMuteChat: (ChatSummary, Boolean) -> Unit,
    onDeleteChat: (Long) -> Unit,
    onLeaveGroup: (Long) -> Unit,
    onOpenTeacherThread: (String) -> Unit,
    onRefreshTeachers: () -> Unit,
    onRetryTeachers: () -> Unit,
    onOpenGroupFiles: () -> Unit,
    onComposeLetter: () -> Unit,
    onSignIn: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val pagerState = rememberPagerState(pageCount = { MessagesSection.entries.size })
    val scope = rememberCoroutineScope()

    LaunchedEffect(requestedSection) {
        val requested = requestedSection ?: return@LaunchedEffect
        pagerState.scrollToPage(requested.ordinal)
        onSectionRequestHandled()
    }

    val chatsListState = rememberLazyListState()
    val teachersListState = rememberLazyListState()
    val section = MessagesSection.entries[pagerState.currentPage]
    ScrollToTopHandler(if (section == MessagesSection.USERS) chatsListState else teachersListState)

    val isSignedIn = when (section) {
        MessagesSection.USERS -> chatsState.isSignedIn
        MessagesSection.TEACHERS -> teachersState.isSignedIn
    }

    WinterScaffold(
        mood = WinterMood.CHAT,
        topBar = {
            MessagesHeader(
                scrollBehavior = scrollBehavior,
                selectedPage = pagerState.currentPage,
                onSelectPage = { page -> scope.launch { pagerState.animateScrollToPage(page) } },
                actions = {
                    AnimatedVisibility(
                        visible = section == MessagesSection.TEACHERS && teachersState.isSignedIn,
                        enter = fadeIn(BonchMotion.Effects),
                        exit = fadeOut(BonchMotion.Effects),
                    ) {
                        IconButton(onClick = onOpenGroupFiles) {
                            Icon(
                                imageVector = BonchIcons.Folder,
                                contentDescription = stringResource(R.string.teacher_chats_group_files),
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = isSignedIn,
                        enter = fadeIn(BonchMotion.Effects),
                        exit = fadeOut(BonchMotion.Effects),
                    ) {
                        IconButton(
                            onClick = {
                                if (section == MessagesSection.USERS) onNewChat() else onComposeLetter()
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Default.Create,
                                contentDescription = stringResource(
                                    when (section) {
                                        MessagesSection.USERS -> R.string.messages_new_chat
                                        MessagesSection.TEACHERS -> R.string.teacher_chats_compose
                                    },
                                ),
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        CompositionLocalProvider(LocalCollapsingAppBar provides scrollBehavior) {
            CenteredContent(modifier = Modifier.padding(padding)) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 0,
                ) { page ->
                    when (MessagesSection.entries[page]) {
                        MessagesSection.USERS -> ChatListSection(
                            uiState = chatsState,
                            listState = chatsListState,
                            contentPadding = SectionContentPadding,
                            onOpenChat = onOpenChat,
                            onRefresh = onRefreshChats,
                            onRetry = onRetryChats,
                            onMute = onMuteChat,
                            onDelete = onDeleteChat,
                            onLeaveGroup = onLeaveGroup,
                            onSignIn = onSignIn,
                        )

                        MessagesSection.TEACHERS -> TeacherThreadsSection(
                            uiState = teachersState,
                            listState = teachersListState,
                            contentPadding = SectionContentPadding,
                            onOpenThread = onOpenTeacherThread,
                            onRefresh = onRefreshTeachers,
                            onRetry = onRetryTeachers,
                            onSignIn = onSignIn,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessagesHeader(
    scrollBehavior: androidx.compose.material3.TopAppBarScrollBehavior,
    selectedPage: Int,
    onSelectPage: (Int) -> Unit,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val scrolled by remember {
        derivedStateOf { scrollBehavior.state.overlappedFraction > ScrolledThreshold }
    }
    val barColors = winterBarColors()
    val container by animateColorAsState(
        targetValue = if (scrolled) barColors.scrolled else barColors.resting,
        animationSpec = BonchMotion.EffectsColor,
        label = "header-container",
    )

    Column(modifier = Modifier.background(container)) {
        TopAppBar(
            title = { Text(stringResource(R.string.nav_messages)) },
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            ),
            scrollBehavior = scrollBehavior,
        )
        CenteredContent(fillHeight = false) {
            PrimaryTabRow(
                selectedTabIndex = selectedPage,
                containerColor = Color.Transparent,
                divider = {},
            ) {
                MessagesSection.entries.forEachIndexed { index, entry ->
                    val selected = selectedPage == index
                    Tab(
                        selected = selected,
                        onClick = { onSelectPage(index) },
                        text = {
                            Text(
                                text = stringResource(entry.titleRes),
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        },
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private const val ScrolledThreshold = 0.01f
