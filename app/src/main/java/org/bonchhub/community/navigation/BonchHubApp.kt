package org.bonchhub.community.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.WindowAdaptiveInfo
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.material3.adaptive.navigationsuite.rememberNavigationSuiteScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ratelimit.RateLimitGate
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.LocalScrollToTop
import org.bonchhub.community.core.ui.ScrollToTopRegistry
import org.bonchhub.community.feature.academicinfo.ui.AcademicInfoRoute
import org.bonchhub.community.feature.appstatus.ui.AppStatusRoute
import org.bonchhub.community.feature.attestation.ui.AttestationRoute
import org.bonchhub.community.feature.cabinet.ui.CertificatesRoute
import org.bonchhub.community.feature.cabinet.ui.ElectivesRoute
import org.bonchhub.community.feature.cabinet.ui.ServiceAccessRoute
import org.bonchhub.community.feature.cabinet.ui.TeacherSurveyRoute
import org.bonchhub.community.feature.auth.ui.SignInRoute
import org.bonchhub.community.feature.diary.ui.DiaryRoute
import org.bonchhub.community.feature.diary.ui.DiarySubjectRoute
import org.bonchhub.community.feature.diary.ui.LeaderboardRoute
import org.bonchhub.community.feature.feedback.ui.MySuggestionsRoute
import org.bonchhub.community.feature.feedback.ui.SuggestionDetailRoute
import org.bonchhub.community.feature.feedback.ui.SuggestionRoute
import org.bonchhub.community.feature.feed.ui.FeedComposerRoute
import org.bonchhub.community.feature.feed.ui.FeedMutedAuthorsRoute
import org.bonchhub.community.feature.feed.ui.FeedPostRoute
import org.bonchhub.community.feature.feed.ui.FeedRoute
import org.bonchhub.community.feature.identitylink.ui.IdentityLinkGate
import org.bonchhub.community.feature.username.domain.Username
import org.bonchhub.community.feature.username.ui.LocalOpenUsername
import org.bonchhub.community.feature.wall.ui.components.ReactionBurstHost
import org.bonchhub.community.feature.roadmap.ui.RoadmapRoute
import org.bonchhub.community.feature.spotlight.ui.SpotlightHost
import org.bonchhub.community.feature.onboarding.ui.OnboardingGate
import org.bonchhub.community.feature.onboarding.ui.OnboardingHost
import org.bonchhub.community.feature.onboarding.ui.OnboardingTab
import org.bonchhub.community.feature.onboarding.ui.OnboardingViewModel
import org.bonchhub.community.feature.spotlight.ui.spotlightPresentation
import org.bonchhub.community.feature.username.ui.UsernameRoute
import org.bonchhub.community.feature.menu.ui.MenuRoute
import org.bonchhub.community.feature.search.ui.SearchSectionRoute
import org.bonchhub.community.feature.search.ui.SearchTarget
import org.bonchhub.community.feature.navigator.ui.NavigatorRoute
import org.bonchhub.community.feature.messages.ui.MessagesRoute
import org.bonchhub.community.feature.messages.ui.MessagesSection
import org.bonchhub.community.feature.messenger.ui.chat.ChatRoute
import org.bonchhub.community.feature.messenger.ui.groups.GroupAddMembersRoute
import org.bonchhub.community.feature.messenger.ui.groups.GroupCreateRoute
import org.bonchhub.community.feature.messenger.ui.groups.GroupEditRoute
import org.bonchhub.community.feature.messenger.ui.groups.GroupInfoRoute
import org.bonchhub.community.feature.teacherchats.ui.GroupFilesRoute
import org.bonchhub.community.feature.teacherchats.ui.TeacherComposeRoute
import org.bonchhub.community.feature.teacherchats.ui.TeacherThreadRoute
import org.bonchhub.community.feature.notifications.ui.NotificationsRoute
import org.bonchhub.community.feature.calendarsync.ui.CalendarSyncRoute
import org.bonchhub.community.feature.privacy.ui.PrivacyRoute
import org.bonchhub.community.feature.profile.ui.ProfileEntry
import org.bonchhub.community.feature.profile.ui.ProfilePendingRoute
import org.bonchhub.community.feature.profile.ui.edit.EditProfileRoute
import org.bonchhub.community.feature.profile.ui.ProfileRoute
import org.bonchhub.community.feature.cardstickers.ui.CardStickersRoute
import org.bonchhub.community.feature.recordbook.ui.RecordBookRoute
import org.bonchhub.community.feature.schedule.ui.ChooseGroupRoute
import org.bonchhub.community.feature.schedule.ui.ScheduleChangesRoute
import org.bonchhub.community.feature.schedule.ui.ScheduleRoute
import org.bonchhub.community.feature.settings.ui.AboutRoute
import org.bonchhub.community.feature.social.ui.FriendsNavigation
import org.bonchhub.community.feature.social.ui.FriendsRoute
import org.bonchhub.community.feature.settings.ui.AppSettingsRoute
import org.bonchhub.community.feature.settings.ui.TermsRoute
import org.bonchhub.community.feature.studyplan.ui.StudyPlanRoute
import org.bonchhub.community.feature.groupboard.domain.GroupPostKind
import org.bonchhub.community.feature.groupboard.ui.GroupAssistantsRoute
import org.bonchhub.community.feature.groupboard.ui.GroupBoardRoute
import org.bonchhub.community.feature.dating.ui.DatingBlockedRoute
import org.bonchhub.community.feature.dating.ui.DatingEditorRoute
import org.bonchhub.community.feature.dating.ui.DatingLikeRoute
import org.bonchhub.community.feature.dating.ui.DatingProfileRoute
import org.bonchhub.community.feature.dating.ui.DatingRootNavigation
import org.bonchhub.community.feature.dating.ui.DatingRoute
import org.bonchhub.community.feature.dating.ui.DatingSentLikesRoute
import org.bonchhub.community.feature.dating.ui.DatingSettingsRoute
import org.bonchhub.community.feature.dating.ui.DatingWizardRoute
import org.bonchhub.community.feature.groupboard.ui.GROUP_BOARD_NOTICE
import org.bonchhub.community.feature.groupboard.ui.GroupComposerRoute
import org.bonchhub.community.feature.notificationfeed.ui.NotificationFeedRoute
import org.bonchhub.community.feature.tasks.ui.TaskEditorRoute
import org.bonchhub.community.feature.tasks.ui.TasksRoute
import org.bonchhub.community.feature.teachers.ui.TeacherDetailRoute
import org.bonchhub.community.feature.teachers.ui.TeachersRoute
import org.bonchhub.community.feature.semester.ui.SemesterProgressRoute
import org.bonchhub.community.feature.semester.ui.SubjectCourseRoute
import org.bonchhub.community.feature.university.ui.AutoAttendanceRoute
import org.bonchhub.community.feature.users.ui.PublicProfileRoute
import org.bonchhub.community.feature.wall.ui.thread.WallThreadRoute
import org.bonchhub.community.feature.users.ui.PublicUsersRoute
import kotlinx.coroutines.launch
import java.time.LocalDate

private val BottomBarItemHeight = 76.dp

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun BonchHubApp(
    pushLink: AppLink? = null,
    onPushLinkHandled: () -> Unit = {},
    identityLinkCode: String? = null,
    onIdentityLinkHandled: () -> Unit = {},
    usernameLink: String? = null,
    onUsernameLinkHandled: () -> Unit = {},
    tabOrder: List<String> = emptyList(),
    onTabOrderChanged: (List<String>) -> Unit = {},
    feedTabEnabled: Boolean = false,
    gateViewModel: AppGateViewModel = hiltViewModel(),
    onboardingViewModel: OnboardingViewModel = hiltViewModel(),
) {
    val gate by gateViewModel.gate.collectAsStateWithLifecycle()
    val onboarding by onboardingViewModel.gate.collectAsStateWithLifecycle()
    val onboardingShown = onboarding is OnboardingGate.Shown
    val coveredByOnboarding = (onboarding as? OnboardingGate.Shown)?.presentation?.isLeaving == false

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = if (coveredByOnboarding) 0f else 1f }
            .then(if (onboardingShown) Modifier.clearAndSetSemantics {} else Modifier),
        propagateMinConstraints = true,
    ) {
        when (gate) {
            AppGate.UNDECIDED -> Unit
            AppGate.NEEDS_GROUP -> ChooseGroupRoute()
            AppGate.READY -> BonchHubShell(
                pushLink = pushLink,
                onPushLinkHandled = onPushLinkHandled,
                usernameLink = usernameLink,
                onUsernameLinkHandled = onUsernameLinkHandled,
                tabOrder = tabOrder,
                onTabOrderChanged = onTabOrderChanged,
                feedTabEnabled = feedTabEnabled,
                obstructed = onboardingShown,
            )
        }
    }

    OnboardingHost(tabs = onboardingTabs(tabOrder), viewModel = onboardingViewModel)

    IdentityLinkGate(code = identityLinkCode, onCodeHandled = onIdentityLinkHandled)

    RateLimitGate()
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
private fun BonchHubShell(
    pushLink: AppLink?,
    onPushLinkHandled: () -> Unit,
    usernameLink: String? = null,
    onUsernameLinkHandled: () -> Unit = {},
    tabOrder: List<String>,
    onTabOrderChanged: (List<String>) -> Unit,
    feedTabEnabled: Boolean,
    obstructed: Boolean = false,
    unreadViewModel: MessagesBadgeViewModel = hiltViewModel(),
    requestsViewModel: FriendRequestsBadgeViewModel = hiltViewModel(),
    linkViewModel: AppLinkViewModel = hiltViewModel(),
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val scrollToTop = remember { ScrollToTopRegistry() }
    val scope = rememberCoroutineScope()
    val unreadCount by unreadViewModel.unread.collectAsStateWithLifecycle()
    val unreadDescription = stringResource(R.string.messages_unread_badge)
    val requestCount by requestsViewModel.unseen.collectAsStateWithLifecycle()
    val requestsDescription = stringResource(R.string.profile_requests_badge)

    val windowSuiteType = bonchNavigationSuiteType(currentWindowAdaptiveInfo())
    val itemModifier =
        if (windowSuiteType.isBottomBar) Modifier.height(BottomBarItemHeight) else Modifier

    val signedIn by linkViewModel.isSignedIn.collectAsStateWithLifecycle()
    LaunchedEffect(pushLink, signedIn) {
        val link = pushLink ?: return@LaunchedEffect
        val isSignedIn = signedIn ?: return@LaunchedEffect
        navController.followAppLink(link, isSignedIn, linkViewModel, feedTabEnabled)
        onPushLinkHandled()
    }

    val followLink: (AppLink) -> Unit = { link ->
        navController.followAppLink(link, signedIn == true, linkViewModel, feedTabEnabled)
    }

    val awaitingSignIn = linkViewModel.awaitingSignIn
    LaunchedEffect(awaitingSignIn, signedIn, currentDestination) {
        val link = awaitingSignIn ?: return@LaunchedEffect
        if (navController.currentDestination?.hasRoute<SignInDestination>() == true) return@LaunchedEffect
        linkViewModel.awaitingSignIn = null
        if (signedIn == true) navController.openAppLink(link, feedTabEnabled)
    }

    LaunchedEffect(usernameLink) {
        val username = usernameLink ?: return@LaunchedEffect
        navController.openUsername(username)
        onUsernameLinkHandled()
    }

    val hidesNavigation = currentDestination?.isFullWindowTask == true

    LaunchedEffect(feedTabEnabled) {
        if (feedTabEnabled || currentDestination?.hierarchy?.any { it.hasRoute<FeedGraph>() } != true) {
            return@LaunchedEffect
        }
        val page: Any? = when {
            currentDestination?.hasRoute<FeedPostDestination>() == true ->
                backStackEntry?.toRoute<FeedPostDestination>()
            currentDestination?.hasRoute<FeedComposerDestination>() == true ->
                backStackEntry?.toRoute<FeedComposerDestination>()
            currentDestination?.hasRoute<FeedMutedAuthorsDestination>() == true -> FeedMutedAuthorsDestination
            else -> null
        }
        navController.openAppLink(
            AppLink.InTab(AppLinkTab.MENU, listOf(FeedDestination) + listOfNotNull(page)),
        )
    }

    val navigationSuiteState = rememberNavigationSuiteScaffoldState()
    LaunchedEffect(hidesNavigation) {
        if (hidesNavigation) navigationSuiteState.hide() else navigationSuiteState.show()
    }

    val availableTabs = remember(tabOrder, feedTabEnabled) {
        orderTabs(tabOrder).filter { it != TopLevelDestination.FEED || feedTabEnabled }
    }
    val reorder = rememberTabReorderState(availableTabs)
    val currentOnTabOrderChanged by rememberUpdatedState(onTabOrderChanged)
    val storeOrder: (List<TopLevelDestination>) -> Unit = { order ->
        currentOnTabOrderChanged(order.map(TopLevelDestination::name))
    }
    val haptics = LocalHaptics.current
    val vertical = !windowSuiteType.isBottomBar
    val moveBackward = stringResource(if (vertical) R.string.nav_tab_move_up else R.string.nav_tab_move_left)
    val moveForward = stringResource(if (vertical) R.string.nav_tab_move_down else R.string.nav_tab_move_right)

    val spotlight by spotlightPresentation()

    ShellScaffold(
        navigationSuiteType = windowSuiteType,
        state = navigationSuiteState,
        modifier = if (spotlight != null) Modifier.clearAndSetSemantics {} else Modifier,
        navigationItems = {
            reorder.order.forEach { destination ->
                key(destination) {
                    val selected = currentDestination?.hierarchy
                        ?.any { it.hasRoute(destination.route::class) } == true
                    val unread = when (destination) {
                        TopLevelDestination.MESSAGES -> unreadCount
                        TopLevelDestination.PROFILE -> requestCount
                        else -> 0
                    }
                    val slot = animateTabSlot(reorder, destination)
                    val scale = animateTabScale(reorder, destination)
                    NavigationSuiteItem(
                        navigationSuiteType = windowSuiteType,
                        modifier = itemModifier.reorderableTab(
                            state = reorder,
                            tab = destination,
                            slot = slot,
                            scale = scale,
                            vertical = vertical,
                            haptics = haptics,
                            moveBackwardLabel = moveBackward,
                            moveForwardLabel = moveForward,
                            onOrderChanged = storeOrder,
                        ),
                        selected = selected,
                        onClick = {
                            if (selected) {
                                scope.launch { reselect(navController, scrollToTop, destination) }
                            } else {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (selected) destination.selectedIcon else destination.icon,
                                contentDescription = null,
                            )
                        },
                        badge = if (unread > 0) {
                            {
                                Badge(
                                    modifier = Modifier.semantics {
                                        contentDescription = if (destination == TopLevelDestination.PROFILE) {
                                            requestsDescription
                                        } else {
                                            unreadDescription
                                        }
                                    },
                                ) {
                                    Text(unread.coerceAtMost(MaxUnreadBadge).toString())
                                }
                            }
                        } else {
                            null
                        },
                        label = { Text(stringResource(destination.labelRes)) },
                    )
                }
            }
        },
    ) {
        CompositionLocalProvider(
            LocalScrollToTop provides scrollToTop,
            LocalOpenUsername provides { username ->
                if (navController.isSettled) navController.openUsername(username)
            },
        ) {
            ReactionBurstHost {
                BonchNavHost(navController, followLink)
            }
        }
    }

    val currentTab = TopLevelDestination.entries.firstOrNull { tab ->
        currentDestination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true
    }
    SpotlightHost(
        tabSlug = currentTab?.spotlightSlug,
        obstructed = hidesNavigation || obstructed,
        onOpenAppLink = followLink,
    )
}

@Composable
private fun onboardingTabs(tabOrder: List<String>): List<OnboardingTab> =
    orderTabs(tabOrder).map { tab ->
        OnboardingTab(
            name = tab.name,
            label = stringResource(tab.labelRes),
            icon = tab.icon,
            selectedIcon = tab.selectedIcon,
            isFeed = tab == TopLevelDestination.FEED,
            isProfile = tab == TopLevelDestination.PROFILE,
        )
    }

private val TopLevelDestination.spotlightSlug: String
    get() = when (this) {
        TopLevelDestination.MENU -> "menu"
        TopLevelDestination.MESSAGES -> "messages"
        TopLevelDestination.SCHEDULE -> "schedule"
        TopLevelDestination.PROFILE -> "profile"
        TopLevelDestination.FEED -> "feed"
    }

@Composable
private fun BonchNavHost(navController: NavHostController, followLink: (AppLink) -> Unit) {
    NavHost(
        navController = navController,
        startDestination = ScheduleGraph,
        enterTransition = {
            when {
                targetState.destination.isSlideOverTask -> slideOverIn()
                isContextChange -> fadeThroughIn()
                else -> sharedAxisIn(forward = true)
            }
        },
        exitTransition = {
            when {
                targetState.destination.isSlideOverTask -> ExitTransition.None
                isContextChange -> fadeThroughOut()
                else -> sharedAxisOut(forward = true)
            }
        },
        popEnterTransition = {
            when {
                initialState.destination.isSlideOverTask -> EnterTransition.None
                isContextChange -> fadeThroughIn()
                else -> sharedAxisIn(forward = false)
            }
        },
        popExitTransition = {
            when {
                initialState.destination.isSlideOverTask -> slideOverOut()
                isContextChange -> fadeThroughOut()
                else -> sharedAxisOut(forward = false)
            }
        },
    ) {
        navigation<ScheduleGraph>(startDestination = ScheduleDestination) {
            val onBack: () -> Unit = { navController.backFromTap() }

            composable<ScheduleDestination> { entry ->
                val requestedDate by entry.savedStateHandle
                    .getStateFlow<String?>(SCHEDULE_DATE_REQUEST, null)
                    .collectAsStateWithLifecycle()
                ScheduleRoute(
                    requestedDate = requestedDate?.let(LocalDate::parse),
                    onDateRequestHandled = { entry.savedStateHandle[SCHEDULE_DATE_REQUEST] = null },
                    onOpenChanges = { navController.openFromTap(ScheduleChangesDestination) },
                    onOpenTeacher = { navController.openFromTap(TeacherDetailDestination(it)) },
                    onOpenCourse = { navController.openFromTap(SubjectCourseDestination(it)) },
                    onOpenMap = { navController.openFromTap(NavigatorDestination(placeId = it)) },
                    onSignIn = { navController.openFromTap(SignInDestination) },
                    onOpenTask = { navController.openFromTap(TaskEditorDestination(reference = it)) },
                    onNewTask = { lessonId -> navController.openFromTap(TaskEditorDestination(lessonId = lessonId)) },
                    onOpenAppLink = followLink,
                    onEditGroupPost = { postId -> navController.openFromTap(GroupComposerDestination(postId = postId)) },
                )
            }
            composable<ScheduleChangesDestination> {
                ScheduleChangesRoute(onBack = onBack)
            }
            teacherPages(navController)
            composable<NavigatorDestination> { NavigatorRoute(onBack = onBack) }
            composable<SubjectCourseDestination> { SubjectCourseRoute(onBack = onBack) }
            composable<TaskEditorDestination> {
                TaskEditorRoute(
                    onClose = onBack,
                    onEditPost = { postId -> navController.openFromTap(GroupComposerDestination(postId = postId)) },
                    onShareWithGroup = { clientId ->
                        navController.openFromTap(GroupComposerDestination(kind = GroupPostKind.HOMEWORK.wireName, sourceTask = clientId))
                    },
                )
            }
            composable<GroupComposerDestination> {
                GroupComposerRoute(
                    onClose = onBack,
                    onDone = { notice ->
                        navController.previousBackStackEntry?.savedStateHandle?.set(GROUP_BOARD_NOTICE, notice)
                        onBack()
                    },
                )
            }
        }

        composable<SignInDestination> {
            SignInRoute(
                onBack = { navController.backFromTap() },
                onSignedIn = { navController.popBackStack() },
            )
        }

        menuGraph(navController, followLink)

        feedGraph(navController)

        messagesGraph(navController)

        profileGraph(navController, followLink)
    }
}

private fun androidx.navigation.NavGraphBuilder.chatPages(navController: NavHostController) {
    val onBack: () -> Unit = { navController.backFromTap() }

    composable<ChatDestination> {
        ChatRoute(
            onBack = onBack,
            onOpenProfile = { userId -> navController.openFromTap(PublicProfileDestination(userId)) },
            onOpenGroupInfo = { chatId -> navController.openFromTap(GroupInfoDestination(chatId)) },
        )
    }

    composable<GroupInfoDestination> {
        GroupInfoRoute(
            onBack = onBack,
            onLeft = {
                if (!navController.popBackStack<ChatDestination>(inclusive = true)) navController.popBackStack()
            },
            onOpenProfile = { userId -> navController.openFromTap(PublicProfileDestination(userId)) },
            onEdit = { chatId -> navController.openFromTap(GroupEditDestination(chatId)) },
            onAddMembers = { chatId -> navController.openFromTap(GroupAddMembersDestination(chatId)) },
        )
    }

    composable<GroupEditDestination> { GroupEditRoute(onBack = onBack) }

    composable<GroupAddMembersDestination> { GroupAddMembersRoute(onBack = onBack) }
}

private fun androidx.navigation.NavGraphBuilder.teacherPages(navController: NavHostController) {
    val onBack: () -> Unit = { navController.backFromTap() }

    composable<TeacherDetailDestination> {
        TeacherDetailRoute(
            onBack = onBack,
            onOpenMap = { navController.openFromTap(NavigatorDestination(placeId = it)) },
            onSignIn = { navController.openFromTap(SignInDestination) },
            onOpenThread = { threadId -> navController.openFromTap(TeacherThreadDestination(threadId)) },
            onComposeLetter = { recipientId -> navController.openFromTap(TeacherComposeDestination(recipientId)) },
            onOpenGroupFiles = { name -> navController.openFromTap(GroupFilesDestination(senderName = name)) },
        )
    }

    composable<TeacherThreadDestination> {
        TeacherThreadRoute(
            onBack = onBack,
            onOpenTeacher = { teacherId -> navController.openTeacher(teacherId) },
            onReply = { recipientId ->
                navController.openFromTap(TeacherComposeDestination(recipientId))
            },
        )
    }

    composable<TeacherComposeDestination> { TeacherComposeRoute(onBack = onBack) }

    composable<GroupFilesDestination> { GroupFilesRoute(onBack = onBack) }
}

private fun androidx.navigation.NavGraphBuilder.wallPostPage(navController: NavHostController) {
    composable<WallPostDestination> {
        WallThreadRoute(
            onBack = { navController.backFromTap() },
            onOpenProfile = { userId -> navController.openFromTap(PublicProfileDestination(userId)) },
            onSignIn = { navController.openFromTap(SignInDestination) },
        )
    }
}

private fun NavHostController.openTeacher(teacherId: Int) {
    if (!isSettled) return
    val previous = previousBackStackEntry
    val isUnderneath = previous?.destination?.hasRoute<TeacherDetailDestination>() == true &&
        previous.toRoute<TeacherDetailDestination>().teacherId == teacherId
    if (isUnderneath) popBackStack() else navigate(TeacherDetailDestination(teacherId))
}

private fun androidx.navigation.NavGraphBuilder.messagesGraph(navController: NavHostController) {
    val onBack: () -> Unit = { navController.backFromTap() }

    navigation<MessagesGraph>(startDestination = MessagesDestination) {
        composable<MessagesDestination> { entry ->
            val requestedSection by entry.savedStateHandle
                .getStateFlow<String?>(MESSAGES_SECTION_REQUEST, null)
                .collectAsStateWithLifecycle()
            MessagesRoute(
                requestedSection = MessagesSection.entries.firstOrNull { it.name == requestedSection },
                onSectionRequestHandled = { entry.savedStateHandle[MESSAGES_SECTION_REQUEST] = null },
                onOpenChat = { chatId -> navController.openFromTap(ChatDestination(chatId = chatId)) },
                onNewChat = { navController.openFromTap(NewChatDestination) },
                onOpenTeacherThread = { threadId ->
                    navController.openFromTap(TeacherThreadDestination(threadId))
                },
                onOpenGroupFiles = { navController.openFromTap(GroupFilesDestination()) },
                onComposeLetter = { navController.openFromTap(TeacherComposeDestination()) },
                onSignIn = { navController.openFromTap(SignInDestination) },
            )
        }

        chatPages(navController)

        composable<GroupCreateDestination> {
            GroupCreateRoute(
                onBack = onBack,
                onCreated = { chatId ->
                    navController.navigate(ChatDestination(chatId = chatId)) {
                        popUpTo(GroupCreateDestination) { inclusive = true }
                    }
                },
            )
        }

        composable<NewChatDestination> {
            PublicUsersRoute(
                onBack = onBack,
                onNewGroup = {
                    navController.openFromTap(GroupCreateDestination) {
                        popUpTo(NewChatDestination) { inclusive = true }
                    }
                },
                titleRes = org.bonchhub.community.R.string.messages_new_chat_title,
                onOpenProfile = { userId ->
                    navController.openFromTap(ChatDestination(peerUserId = userId)) {
                        popUpTo(NewChatDestination) { inclusive = true }
                    }
                },
            )
        }

        teacherPages(navController)

        composable<NavigatorDestination> { NavigatorRoute(onBack = onBack) }

        composable<PublicProfileDestination> {
            PublicProfileRoute(
                onBack = onBack,
                onWriteMessage = { userId ->
                    navController.openFromTap(ChatDestination(peerUserId = userId))
                },
                onOpenProfile = { userId -> navController.openFromTap(PublicProfileDestination(userId)) },
                onOpenWallPost = { postId -> navController.openFromTap(WallPostDestination(postId)) },
            )
        }
        wallPostPage(navController)
    }
}

private fun androidx.navigation.NavGraphBuilder.profileGraph(
    navController: NavHostController,
    followLink: (AppLink) -> Unit,
) {
    val onBack: () -> Unit = { navController.backFromTap() }

    navigation<ProfileGraph>(startDestination = ProfileDestination) {
        composable<ProfileDestination> {
            ProfileRoute(
                onOpenPage = { route -> navController.openFromTap(route) },
                onSignIn = { navController.openFromTap(SignInDestination) },
            )
        }

        composable<ProfileAppDestination> {
            AppSettingsRoute(
                onBack = onBack,
                onOpenPage = { route -> navController.openFromTap(route) },
            )
        }
        composable<ProfileSuggestionDestination> {
            SuggestionRoute(
                onBack = onBack,
                onOpenMine = {
                    navController.openFromTap(ProfileMySuggestionsDestination) {
                        popUpTo(ProfileSuggestionDestination) { inclusive = true }
                    }
                },
            )
        }
        composable<ProfileMySuggestionsDestination> {
            MySuggestionsRoute(
                onBack = onBack,
                onOpenSuggestion = { id ->
                    navController.openFromTap(ProfileSuggestionDetailDestination(id))
                },
            )
        }
        composable<ProfileSuggestionDetailDestination> { SuggestionDetailRoute(onBack = onBack) }
        composable<ProfileRoadmapDestination> {
            RoadmapRoute(onBack = onBack, onOpenAppLink = followLink)
        }
        composable<ProfileTermsDestination> { TermsRoute(onBack = onBack) }
        composable<ProfileAboutDestination> {
            AboutRoute(
                onBack = onBack,
                onOpenTerms = { navController.openFromTap(ProfileTermsDestination) },
            )
        }

        composable<PublicProfileDestination> {
            PublicProfileRoute(
                onBack = onBack,
                onWriteMessage = { userId ->
                    navController.openFromTap(ChatDestination(peerUserId = userId))
                },
                onOpenProfile = { userId -> navController.openFromTap(PublicProfileDestination(userId)) },
                onOpenWallPost = { postId -> navController.openFromTap(WallPostDestination(postId)) },
            )
        }
        wallPostPage(navController)
        chatPages(navController)

        composable<ProfileEditDestination> {
            EditProfileRoute(
                onBack = onBack,
                onOpenUsername = { navController.openFromTap(ProfileUsernameDestination) },
            )
        }
        composable<ProfileUsernameDestination> { UsernameRoute(onBack = onBack) }
        composable<CardStickersDestination> { CardStickersRoute(onBack = onBack) }
        composable<ProfileFriendsDestination> {
            FriendsRoute(
                navigation = FriendsNavigation(
                    onBack = onBack,
                    onOpenProfile = { userId -> navController.openFromTap(PublicProfileDestination(userId)) },
                    onWriteMessage = { userId -> navController.openFromTap(ChatDestination(peerUserId = userId)) },
                    onFindPeople = { followLink(AppLink.InTab(AppLinkTab.MENU, listOf(PublicUsersDestination))) },
                ),
            )
        }
        composable<ProfileNotificationsDestination> { NotificationsRoute(onBack = onBack) }
        composable<ProfileCalendarDestination> { CalendarSyncRoute(onBack = onBack) }
        composable<ProfilePrivacyDestination> {
            PrivacyRoute(
                onBack = onBack,
                onOpenAcademicInfo = { navController.openFromTap(ProfileAcademicInfoDestination) },
            )
        }
        composable<ProfileAcademicInfoDestination> { AcademicInfoRoute(onBack = onBack) }
        composable<ProfileSessionsDestination> { ProfilePendingRoute(ProfileEntry.SESSIONS, onBack) }
        composable<ProfileDeleteAccountDestination> {
            ProfilePendingRoute(ProfileEntry.DELETE_ACCOUNT, onBack)
        }
    }
}

private suspend fun reselect(
    navController: NavHostController,
    scrollToTop: ScrollToTopRegistry,
    destination: TopLevelDestination,
) {
    if (scrollToTop.scrollToTop()) return
    navController.popBackStack(destination.startRoute, inclusive = false)
}

private val AnimatedContentTransitionScope<NavBackStackEntry>.isContextChange: Boolean
    get() = initialState.destination.parent?.id != targetState.destination.parent?.id ||
        (
            (initialState.destination.isFullWindowTask || targetState.destination.isFullWindowTask) &&
                !(initialState.destination.isDatingPage && targetState.destination.isDatingPage)
            )

private val NavDestination.isDatingPage: Boolean
    get() = hasRoute(DatingDestination::class) ||
        hasRoute(DatingWizardDestination::class) ||
        hasRoute(DatingEditorDestination::class) ||
        hasRoute(DatingSettingsDestination::class) ||
        hasRoute(DatingBlockedDestination::class) ||
        hasRoute(DatingSentLikesDestination::class) ||
        hasRoute(DatingLikeDestination::class) ||
        hasRoute(DatingProfileDestination::class)

private val NavDestination.isFullWindowTask: Boolean
    get() = hasRoute(SignInDestination::class) ||
        hasRoute(ChatDestination::class) ||
        hasRoute(TeacherThreadDestination::class) ||
        hasRoute(TeacherComposeDestination::class) ||
        hasRoute(WallPostDestination::class) ||
        hasRoute(FeedPostDestination::class) ||
        hasRoute(FeedComposerDestination::class) ||
        hasRoute(NavigatorDestination::class) ||
        hasRoute(TaskEditorDestination::class) ||
        hasRoute(CardStickersDestination::class) ||
        hasRoute(GroupComposerDestination::class) ||
        hasRoute(GroupCreateDestination::class) ||
        hasRoute(GroupEditDestination::class) ||
        hasRoute(GroupAddMembersDestination::class) ||
        isDatingPage

private val NavDestination?.isSlideOverTask: Boolean
    get() = this != null && (
        hasRoute(ChatDestination::class) ||
            hasRoute(TeacherThreadDestination::class) ||
            hasRoute(WallPostDestination::class) ||
            hasRoute(FeedPostDestination::class)
        )

private fun AnimatedContentTransitionScope<NavBackStackEntry>.sharedAxisIn(
    forward: Boolean,
): EnterTransition = slideIntoContainer(
    towards = if (forward) SlideDirection.Start else SlideDirection.End,
    animationSpec = BonchMotion.Nav,
    initialOffset = { it / SHARED_AXIS_FRACTION },
) + fadeIn(BonchMotion.Effects)

private fun AnimatedContentTransitionScope<NavBackStackEntry>.sharedAxisOut(
    forward: Boolean,
): ExitTransition = slideOutOfContainer(
    towards = if (forward) SlideDirection.Start else SlideDirection.End,
    animationSpec = BonchMotion.Nav,
    targetOffset = { it / SHARED_AXIS_FRACTION },
) + fadeOut(BonchMotion.Effects)

private fun fadeThroughIn(): EnterTransition =
    fadeIn(BonchMotion.FadeThroughIn) +
        scaleIn(BonchMotion.FadeThroughIn, initialScale = BonchMotion.FadeThroughScale)

private fun fadeThroughOut(): ExitTransition = fadeOut(BonchMotion.FadeThroughOut)

private fun AnimatedContentTransitionScope<NavBackStackEntry>.slideOverIn(): EnterTransition =
    slideIntoContainer(towards = SlideDirection.Start, animationSpec = BonchMotion.Nav)

private fun AnimatedContentTransitionScope<NavBackStackEntry>.slideOverOut(): ExitTransition =
    slideOutOfContainer(towards = SlideDirection.End, animationSpec = BonchMotion.Nav)

private const val SHARED_AXIS_FRACTION = 5

private const val MaxUnreadBadge = 99

private fun androidx.navigation.NavGraphBuilder.feedGraph(navController: NavHostController) {
    navigation<FeedGraph>(startDestination = FeedDestination) {
        feedPages(navController)
        composable<PublicProfileDestination> {
            PublicProfileRoute(
                onBack = { navController.backFromTap() },
                onWriteMessage = { userId -> navController.openFromTap(ChatDestination(peerUserId = userId)) },
                onOpenProfile = { userId -> navController.openFromTap(PublicProfileDestination(userId)) },
                onOpenWallPost = { postId -> navController.openFromTap(WallPostDestination(postId)) },
            )
        }
        wallPostPage(navController)
        chatPages(navController)
    }
}

private fun androidx.navigation.NavGraphBuilder.feedPages(navController: NavHostController) {
    val onBack: () -> Unit = { navController.backFromTap() }
    composable<FeedDestination> {
        FeedRoute(
            onBack = onBack,
            onOpenPost = { postId, startReply -> navController.openFromTap(FeedPostDestination(postId, startReply)) },
            onOpenWallPost = { postId -> navController.openFromTap(WallPostDestination(postId)) },
            onOpenProfile = { userId -> navController.openFromTap(PublicProfileDestination(userId)) },
            onCompose = { postId -> navController.openFromTap(FeedComposerDestination(postId ?: 0L)) },
            onMutedAuthors = { navController.openFromTap(FeedMutedAuthorsDestination) },
            onSignIn = { navController.openFromTap(SignInDestination) },
        )
    }
    composable<FeedPostDestination> {
        FeedPostRoute(
            onBack = onBack,
            onOpenProfile = { userId -> navController.openFromTap(PublicProfileDestination(userId)) },
            onCompose = { postId -> navController.openFromTap(FeedComposerDestination(postId)) },
            onSignIn = { navController.openFromTap(SignInDestination) },
        )
    }
    composable<FeedComposerDestination> {
        FeedComposerRoute(onBack = onBack, onSignIn = { navController.openFromTap(SignInDestination) })
    }
    composable<FeedMutedAuthorsDestination> { FeedMutedAuthorsRoute(onBack = onBack) }
}

private fun androidx.navigation.NavGraphBuilder.menuGraph(navController: NavHostController, followLink: (AppLink) -> Unit) {
    val onBack: () -> Unit = { navController.backFromTap() }

    navigation<MenuGraph>(startDestination = MenuDestination) {
        val openSearchResult: (SearchTarget) -> Unit = { target ->
            when (target) {
                is SearchTarget.InMenu -> if (navController.isSettled) target.pages.forEach { page -> navController.navigate(page) }
                is SearchTarget.Elsewhere -> followLink(target.link)
                SearchTarget.MenuRoot, SearchTarget.NeedsAccount -> Unit
            }
        }
        composable<MenuDestination> {
            MenuRoute(
                onOpenSection = { route -> navController.openFromTap(route) },
                onSignIn = { navController.openFromTap(SignInDestination) },
                onOpenSearchResult = openSearchResult,
                onShowAllResults = { query, section ->
                    navController.openFromTap(SearchSectionDestination(query, section.id.wire, section.title))
                },
                onSuggest = { followLink(AppLink.InTab(AppLinkTab.PROFILE, listOf(ProfileSuggestionDestination))) },
            )
        }
        composable<SearchSectionDestination> {
            SearchSectionRoute(
                onBack = onBack,
                onOpenResult = openSearchResult,
                onSignIn = { navController.openFromTap(SignInDestination) },
            )
        }
        feedPages(navController)

        composable<DiaryDestination> {
            DiaryRoute(
                onBack = onBack,
                onOpenSubject = { subject ->
                    navController.openFromTap(DiarySubjectDestination(subject))
                },
                onOpenLeaderboard = { navController.openFromTap(LeaderboardDestination) },
            )
        }
        composable<DiarySubjectDestination> { entry ->
            DiarySubjectRoute(
                subject = entry.toRoute<DiarySubjectDestination>().subject,
                onBack = onBack,
            )
        }
        composable<LeaderboardDestination> {
            LeaderboardRoute(
                onBack = onBack,
                onOpenProfile = { userId ->
                    navController.openFromTap(PublicProfileDestination(userId))
                },
            )
        }

        composable<NotificationFeedDestination> {
            NotificationFeedRoute(
                onBack = onBack,
                onOpenLink = { link ->
                    val inMenu = link as? AppLink.InTab
                    if (inMenu != null && inMenu.tab == AppLinkTab.MENU && inMenu.pages.isNotEmpty() &&
                        inMenu.pages.first() != FeedDestination
                    ) {
                        if (navController.isSettled) inMenu.pages.forEach { page -> navController.navigate(page) }
                    } else {
                        followLink(link)
                    }
                },
                onOpenSettings = {
                    followLink(AppLink.InTab(AppLinkTab.PROFILE, listOf(ProfileNotificationsDestination)))
                },
                onSignIn = { navController.openFromTap(SignInDestination) },
            )
        }
        composable<TasksDestination> {
            TasksRoute(
                onBack = onBack,
                onOpenTask = { reference -> navController.openFromTap(TaskEditorDestination(reference = reference)) },
                onNewTask = { navController.openFromTap(TaskEditorDestination()) },
                onSignIn = { navController.openFromTap(SignInDestination) },
                onEditPost = { postId -> navController.openFromTap(GroupComposerDestination(postId = postId)) },
                onOpenDay = { day -> followLink(AppLink.InTab(AppLinkTab.SCHEDULE, scheduleDate = day)) },
            )
        }
        composable<TaskEditorDestination> {
            TaskEditorRoute(
                onClose = onBack,
                onEditPost = { postId -> navController.openFromTap(GroupComposerDestination(postId = postId)) },
                onShareWithGroup = { clientId ->
                    navController.openFromTap(GroupComposerDestination(kind = GroupPostKind.HOMEWORK.wireName, sourceTask = clientId))
                },
                onOpenDay = { day -> followLink(AppLink.InTab(AppLinkTab.SCHEDULE, scheduleDate = day)) },
            )
        }
        composable<GroupBoardDestination> { entry ->
            val notice by entry.savedStateHandle.getStateFlow(GROUP_BOARD_NOTICE, 0).collectAsStateWithLifecycle()
            GroupBoardRoute(
                notice = notice,
                onNoticeShown = { entry.savedStateHandle[GROUP_BOARD_NOTICE] = 0 },
                onBack = onBack,
                onCompose = { kind -> navController.openFromTap(GroupComposerDestination(kind = kind.wireName)) },
                onEditPost = { post -> navController.openFromTap(GroupComposerDestination(postId = post.id)) },
                onResolvePost = { post -> navController.openFromTap(GroupComposerDestination(postId = post.id, resolve = true)) },
                onOpenAssistants = { navController.openFromTap(GroupAssistantsDestination) },
                onOpenDay = { day -> followLink(AppLink.InTab(AppLinkTab.SCHEDULE, scheduleDate = day)) },
            )
        }
        composable<GroupComposerDestination> {
            GroupComposerRoute(
                onClose = onBack,
                onDone = { notice ->
                    navController.previousBackStackEntry?.savedStateHandle?.set(GROUP_BOARD_NOTICE, notice)
                    onBack()
                },
            )
        }
        composable<GroupAssistantsDestination> { GroupAssistantsRoute(onBack = onBack) }

        datingPages(navController)

        composable<AttestationDestination> { AttestationRoute(onBack = onBack) }
        composable<ElectivesDestination> { ElectivesRoute(onBack = onBack) }
        composable<TeacherSurveyDestination> { TeacherSurveyRoute(onBack = onBack) }
        composable<CertificatesDestination> { CertificatesRoute(onBack = onBack) }
        composable<ServiceAccessDestination> { ServiceAccessRoute(onBack = onBack) }
        composable<StudyPlanDestination> { StudyPlanRoute(onBack = onBack) }
        composable<SemesterProgressDestination> {
            SemesterProgressRoute(
                onBack = onBack,
                onOpenCourse = { key -> navController.openFromTap(SubjectCourseDestination(key)) },
            )
        }
        composable<SubjectCourseDestination> { SubjectCourseRoute(onBack = onBack) }
        composable<AutoAttendanceDestination> { AutoAttendanceRoute(onBack = onBack) }

        composable<RecordBookDestination> {
            RecordBookRoute(
                onBack = onBack,
                onOpenTeacher = { teacherId ->
                    navController.openFromTap(TeacherDetailDestination(teacherId))
                },
            )
        }

        composable<TeachersDestination> {
            TeachersRoute(
                onBack = onBack,
                onOpenTeacher = { teacherId ->
                    navController.openFromTap(TeacherDetailDestination(teacherId))
                },
            )
        }
        teacherPages(navController)

        composable<PublicUsersDestination> {
            PublicUsersRoute(
                onBack = onBack,
                onOpenProfile = { userId ->
                    navController.openFromTap(PublicProfileDestination(userId))
                },
            )
        }
        composable<PublicProfileDestination> {
            PublicProfileRoute(
                onBack = onBack,
                onWriteMessage = { userId ->
                    navController.openFromTap(ChatDestination(peerUserId = userId))
                },
                onOpenProfile = { userId -> navController.openFromTap(PublicProfileDestination(userId)) },
                onOpenWallPost = { postId -> navController.openFromTap(WallPostDestination(postId)) },
            )
        }
        wallPostPage(navController)
        chatPages(navController)

        composable<AppStatusDestination> { AppStatusRoute(onBack = onBack) }

        composable<NavigatorDestination> { NavigatorRoute(onBack = onBack) }
    }
}

private fun androidx.navigation.NavGraphBuilder.datingPages(navController: NavHostController) {
    val onBack: () -> Unit = { navController.backFromTap() }
    val openChat: (String) -> Unit = { peer -> navController.openFromTap(ChatDestination(peerUserId = peer)) }

    composable<DatingDestination> { entry ->
        val notice by entry.savedStateHandle.getStateFlow(DATING_NOTICE, 0).collectAsStateWithLifecycle()
        DatingRoute(
            navigation = DatingRootNavigation(
                onBack = onBack,
                onOpenWizard = { navController.openFromTap(DatingWizardDestination) },
                onOpenSettings = { navController.openFromTap(DatingSettingsDestination) },
                onOpenLike = { id -> navController.openFromTap(DatingLikeDestination(id)) },
                onOpenProfile = { id -> navController.openFromTap(DatingProfileDestination(id)) },
                onOpenSentLikes = { navController.openFromTap(DatingSentLikesDestination) },
                onOpenChat = openChat,
                onSignIn = { navController.openFromTap(SignInDestination) },
            ),
            notice = notice,
            onNoticeShown = { entry.savedStateHandle[DATING_NOTICE] = 0 },
        )
    }
    composable<DatingWizardDestination> {
        DatingWizardRoute(
            onClose = { keptDraft ->
                if (keptDraft) {
                    navController.previousBackStackEntry?.savedStateHandle?.set(DATING_NOTICE, org.bonchhub.community.R.string.dating_draft_saved)
                }
                onBack()
            },
            onPublished = { navController.popBackStack() },
        )
    }
    composable<DatingEditorDestination> { DatingEditorRoute(onClose = { navController.popBackStack() }) }
    composable<DatingSettingsDestination> {
        DatingSettingsRoute(
            onBack = onBack,
            onEdit = { navController.openFromTap(DatingEditorDestination) },
            onOpenBlocked = { navController.openFromTap(DatingBlockedDestination) },
        )
    }
    composable<DatingBlockedDestination> { DatingBlockedRoute(onBack = onBack) }
    composable<DatingSentLikesDestination> {
        DatingSentLikesRoute(onBack = onBack, onOpenProfile = { id -> navController.openFromTap(DatingProfileDestination(id)) })
    }
    composable<DatingLikeDestination> { entry ->
        DatingLikeRoute(likeId = entry.toRoute<DatingLikeDestination>().likeId, onBack = { navController.popBackStack() })
    }
    composable<DatingProfileDestination> { entry ->
        DatingProfileRoute(
            userId = entry.toRoute<DatingProfileDestination>().userId,
            onBack = { navController.popBackStack() },
            onOpenChat = openChat,
        )
    }
}

private const val DATING_NOTICE = "dating_notice"

internal fun bonchNavigationSuiteType(adaptiveInfo: WindowAdaptiveInfo): NavigationSuiteType {
    val standard = NavigationSuiteScaffoldDefaults.navigationSuiteType(adaptiveInfo)
    return if (standard == NavigationSuiteType.ShortNavigationBarMedium && !adaptiveInfo.windowPosture.isTabletop) {
        NavigationSuiteType.WideNavigationRailCollapsed
    } else {
        standard
    }
}

private val NavigationSuiteType.isBottomBar: Boolean
    get() = this == NavigationSuiteType.ShortNavigationBarCompact ||
        this == NavigationSuiteType.ShortNavigationBarMedium ||
        this == NavigationSuiteType.NavigationBar

private fun NavHostController.followAppLink(
    link: AppLink,
    isSignedIn: Boolean,
    linkViewModel: AppLinkViewModel,
    feedTabEnabled: Boolean,
) {
    if (link is AppLink.InTab && link.requiresAccount && !isSignedIn) {
        openAppLink(link.withoutAccountPages(), feedTabEnabled)
        navigate(SignInDestination)
        linkViewModel.awaitingSignIn = link
    } else {
        openAppLink(link, feedTabEnabled)
    }
}

private fun NavHostController.openAppLink(link: AppLink, feedTabEnabled: Boolean = false) {
    val effective = if (
        feedTabEnabled && link is AppLink.InTab && link.pages.firstOrNull() == FeedDestination
    ) {
        link.copy(tab = AppLinkTab.FEED)
    } else {
        link
    }
    when (effective) {
        is AppLink.User -> openUsername(effective.username)
        is AppLink.InTab -> {
            navigate(effective.tab.graph) {
                popUpTo(graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
            popBackStack(effective.tab.root, inclusive = false)
            effective.messagesSection?.let { section ->
                getBackStackEntry(MessagesDestination).savedStateHandle[MESSAGES_SECTION_REQUEST] = section.name
            }
            effective.scheduleDate?.let { date ->
                getBackStackEntry(ScheduleDestination).savedStateHandle[SCHEDULE_DATE_REQUEST] = date.toString()
            }
            effective.pages.forEach { page -> navigate(page) }
        }
    }
}

private const val MESSAGES_SECTION_REQUEST = "messages.requestedSection"

private const val SCHEDULE_DATE_REQUEST = "schedule.requestedDate"

private val NavHostController.isSettled: Boolean
    get() = currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true

private fun <T : Any> NavHostController.openFromTap(route: T, builder: NavOptionsBuilder.() -> Unit = {}) {
    if (isSettled) navigate(route, builder)
}

private fun NavHostController.backFromTap() {
    if (isSettled) popBackStack()
}

private fun NavHostController.openUsername(username: String) {
    val top = currentBackStackEntry
    val alreadyOnTop = top?.destination?.hasRoute<PublicProfileDestination>() == true &&
        Username.normalize(top.toRoute<PublicProfileDestination>().username) ==
        Username.normalize(username)
    if (!alreadyOnTop) navigate(PublicProfileDestination(username = username))
}
