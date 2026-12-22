package org.bonchhub.community.feature.social.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchConfirmation
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchSearchField
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.SearchQueryEffect
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LocalCollapsingAppBar
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.winter.winterBarColors
import org.bonchhub.community.feature.feed.domain.FeedRelativeTime
import org.bonchhub.community.feature.feed.domain.feedRelativeTime
import org.bonchhub.community.feature.feed.ui.countText
import org.bonchhub.community.feature.presence.domain.PresenceLabel
import org.bonchhub.community.feature.presence.ui.presenceLabelText
import org.bonchhub.community.feature.social.domain.SocialAction
import org.bonchhub.community.feature.social.domain.SocialPerson
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant

class FriendsNavigation(
    val onBack: () -> Unit,
    val onOpenProfile: (userId: String) -> Unit,
    val onWriteMessage: (userId: String) -> Unit,
    val onFindPeople: () -> Unit,
)

@Composable
fun FriendsRoute(
    navigation: FriendsNavigation,
    viewModel: FriendsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = LocalHaptics.current
    val signInMessage = stringResource(R.string.friends_action_sign_in)
    val failedMessage = stringResource(R.string.friends_action_failed)

    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                is FriendsEvent.ActionFailed -> {
                    haptics.reject()
                    snackbarHostState.showSnackbar(socialFailureText(event.error, signInMessage, failedMessage))
                }
            }
        }
    }

    FriendsScreen(
        uiState = uiState,
        initialSection = viewModel.initialSection,
        snackbarHostState = snackbarHostState,
        navigation = navigation,
        actions = viewModel,
    )
}

@Composable
private fun FriendsScreen(
    uiState: FriendsUiState,
    initialSection: FriendsSection,
    snackbarHostState: SnackbarHostState,
    navigation: FriendsNavigation,
    actions: FriendsViewModel,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHaptics.current
    val pagerState = rememberPagerState(initialPage = initialSection.ordinal) { FriendsSection.entries.size }
    val searchState = rememberTextFieldState()
    SearchQueryEffect(searchState, actions::onQueryChanged)

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            actions.onSectionShown(FriendsSection.entries[page])
        }
    }

    var menuUser by rememberSaveable { mutableStateOf<String?>(null) }
    var menuSection by rememberSaveable { mutableStateOf(FriendsSection.FRIENDS) }
    val openMenu: (FriendsSection, SocialPerson) -> Unit = { section, person ->
        menuSection = section
        menuUser = person.userId
    }
    val perform: (SocialAction, SocialPerson, FriendsSection) -> Unit = { action, person, section ->
        haptics.tick()
        actions.perform(action, person, section)
    }

    DetailScaffold(
        title = stringResource(R.string.friends_title),
        onBack = navigation.onBack,
        snackbarHostState = snackbarHostState,
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            Column(modifier = Modifier.fillMaxSize()) {
                BonchSearchField(state = searchState, placeholder = stringResource(R.string.friends_search))
                FriendsTabs(
                    pagerState = pagerState,
                    incomingRequests = uiState.incomingRequests,
                    onSelect = { section ->
                        if (section.ordinal != pagerState.currentPage) haptics.tick()
                        scope.launch { pagerState.animateScrollToPage(section.ordinal) }
                    },
                )
                var readsAhead by remember { mutableStateOf(false) }
                val opened = uiState.listsOf(initialSection).none { it.phase == PeoplePhase.IDLE || it.phase == PeoplePhase.LOADING }
                LaunchedEffect(opened) {
                    if (opened && !readsAhead) {
                        delay(READ_AHEAD_DELAY_MILLIS)
                        readsAhead = true
                    }
                }
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    beyondViewportPageCount = if (readsAhead) 1 else 0,
                    key = { FriendsSection.entries[it].name },
                ) { page ->
                    val section = FriendsSection.entries[page]
                    LaunchedEffect(section) { actions.onSectionComposed(section) }
                    FriendsPage(
                        section = section,
                        uiState = uiState,
                        navigation = navigation,
                        actions = actions,
                        onPerform = perform,
                        onOpenMenu = openMenu,
                    )
                }
            }
        }
    }

    val menuPerson = menuUser?.let { id -> uiState.peopleOf(menuSection).firstOrNull { it.userId == id } }
    if (menuPerson != null) {
        BonchActionSheet(
            onDismiss = { menuUser = null },
            title = menuPerson.name,
            actions = friendsMenu(
                section = menuSection,
                person = menuPerson,
                isAnswered = menuPerson.userId in uiState.outcomes,
                onOpenProfile = { navigation.onOpenProfile(menuPerson.userId) },
                onWrite = { navigation.onWriteMessage(menuPerson.userId) },
                onPerform = { action -> perform(action, menuPerson, menuSection) },
            ),
        )
    }
}

private fun FriendsUiState.listsOf(section: FriendsSection): Array<PeopleListState> = when (section) {
    FriendsSection.FRIENDS -> arrayOf(friends)
    FriendsSection.REQUESTS -> arrayOf(incoming, outgoing)
    FriendsSection.FOLLOWERS -> arrayOf(followers)
    FriendsSection.FOLLOWING -> arrayOf(following)
}

private fun FriendsUiState.peopleOf(section: FriendsSection): List<SocialPerson> = when (section) {
    FriendsSection.FRIENDS -> friends.people
    FriendsSection.REQUESTS -> incoming.people + outgoing.people
    FriendsSection.FOLLOWERS -> followers.people
    FriendsSection.FOLLOWING -> following.people
}

@Composable
private fun friendsMenu(
    section: FriendsSection,
    person: SocialPerson,
    isAnswered: Boolean,
    onOpenProfile: () -> Unit,
    onWrite: () -> Unit,
    onPerform: (SocialAction) -> Unit,
): List<BonchAction> = buildList {
    val firstName = person.firstName
    add(BonchAction(icon = Icons.Default.Person, label = stringResource(R.string.friends_action_open_profile), onClick = onOpenProfile))
    when (section) {
        FriendsSection.FRIENDS -> {
            add(BonchAction(icon = BonchIcons.Chat, label = stringResource(R.string.friends_action_write), onClick = onWrite))
            add(
                BonchAction(
                    icon = BonchIcons.PersonRemove,
                    label = stringResource(R.string.friends_action_remove_friend),
                    isDestructive = true,
                    confirm = BonchConfirmation(
                        title = stringResource(R.string.friends_remove_friend_title, person.name),
                        confirmLabel = stringResource(R.string.friends_action_remove_friend),
                        body = stringResource(R.string.friends_remove_friend_body, firstName),
                    ),
                    onClick = { onPerform(SocialAction.UNFOLLOW) },
                ),
            )
        }
        FriendsSection.REQUESTS -> when {
            isAnswered -> Unit
            person.relation?.following == true -> add(
                BonchAction(
                    icon = Icons.Default.Close,
                    label = stringResource(R.string.friends_action_revoke_long),
                    onClick = { onPerform(SocialAction.UNFOLLOW) },
                ),
            )
            else -> {
                add(
                    BonchAction(
                        icon = BonchIcons.PersonAdd,
                        label = stringResource(R.string.friends_action_accept),
                        onClick = { onPerform(SocialAction.FOLLOW) },
                    ),
                )
                add(
                    BonchAction(
                        icon = BonchIcons.HowToReg,
                        label = stringResource(R.string.friends_action_keep_long),
                        onClick = { onPerform(SocialAction.DISMISS_REQUEST) },
                    ),
                )
            }
        }
        FriendsSection.FOLLOWERS -> {
            add(
                BonchAction(
                    icon = BonchIcons.PersonAdd,
                    label = stringResource(R.string.friends_action_add_long),
                    onClick = { onPerform(SocialAction.FOLLOW) },
                ),
            )
            add(
                BonchAction(
                    icon = BonchIcons.PersonRemove,
                    label = stringResource(R.string.friends_action_remove_follower),
                    isDestructive = true,
                    confirm = BonchConfirmation(
                        title = stringResource(R.string.friends_remove_follower_title, person.name),
                        confirmLabel = stringResource(R.string.friends_action_remove_follower),
                        body = stringResource(R.string.friends_remove_follower_body, firstName),
                    ),
                    onClick = { onPerform(SocialAction.REMOVE_FOLLOWER) },
                ),
            )
        }
        FriendsSection.FOLLOWING -> add(
            BonchAction(
                icon = BonchIcons.PersonRemove,
                label = stringResource(R.string.friends_action_unfollow),
                onClick = { onPerform(SocialAction.UNFOLLOW) },
            ),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FriendsTabs(pagerState: PagerState, incomingRequests: Int, onSelect: (FriendsSection) -> Unit) {
    val collapse = LocalCollapsingAppBar.current?.state?.collapsedFraction ?: 0f
    val barColors = winterBarColors()
    val container = lerp(
        barColors.resting,
        barColors.scrolled,
        FastOutLinearInEasing.transform(collapse),
    )
    val description = stringResource(R.string.friends_tabs_description)
    val tabs: @Composable () -> Unit = {
        FriendsSection.entries.forEach { section ->
            Tab(
                selected = pagerState.currentPage == section.ordinal,
                onClick = { onSelect(section) },
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                text = {
                    val word = stringResource(section.titleRes())
                    Text(
                        text = if (section == FriendsSection.REQUESTS && incomingRequests > 0) {
                            stringResource(R.string.people_lists_tab_count, word, countText(incomingRequests))
                        } else {
                            word
                        },
                        maxLines = 1,
                    )
                },
            )
        }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().semantics { contentDescription = description }) {
        if (maxWidth < FixedTabsMinWidth) {
            PrimaryScrollableTabRow(
                selectedTabIndex = pagerState.currentPage,
                containerColor = container,
                edgePadding = 4.dp,
                tabs = tabs,
            )
        } else {
            PrimaryTabRow(selectedTabIndex = pagerState.currentPage, containerColor = container, tabs = tabs)
        }
    }
}

private fun FriendsSection.titleRes(): Int = when (this) {
    FriendsSection.FRIENDS -> R.string.friends_tab_friends
    FriendsSection.REQUESTS -> R.string.friends_tab_requests
    FriendsSection.FOLLOWERS -> R.string.friends_tab_followers
    FriendsSection.FOLLOWING -> R.string.friends_tab_following
}

@Composable
private fun FriendsPage(
    section: FriendsSection,
    uiState: FriendsUiState,
    navigation: FriendsNavigation,
    actions: FriendsViewModel,
    onPerform: (SocialAction, SocialPerson, FriendsSection) -> Unit,
    onOpenMenu: (FriendsSection, SocialPerson) -> Unit,
) {
    val listState = rememberLazyListState()
    val lists = uiState.listsOf(section)
    val open: (SocialPerson) -> Unit = { navigation.onOpenProfile(it.userId) }
    val onlineHeader = stringResource(R.string.friends_header_online, uiState.friendsOnline.size)
    val othersHeader = stringResource(R.string.friends_header_others)
    val newHeader = stringResource(R.string.friends_header_requests_new)
    val sentHeader = stringResource(R.string.friends_header_requests_sent)
    val followersHeader = stringResource(R.string.friends_header_followers)
    val followingHeader = stringResource(R.string.friends_header_following)

    PeoplePage(
        phase = peoplePagePhase(lists.any { it.people.isNotEmpty() }, *lists),
        error = lists.firstNotNullOfOrNull { it.error },
        listState = listState,
        onRetry = { actions.onRetry(section) },
        onLoadMore = { actions.onLoadMore(section) },
        topKey = when (section) {
            FriendsSection.FRIENDS -> (uiState.friendsOnline.firstOrNull() ?: uiState.friendsOthers.firstOrNull())?.userId
            else -> lists.firstNotNullOfOrNull { it.people.firstOrNull() }?.userId
        },
        isRefreshing = uiState.isRefreshing,
        onRefresh = actions::onRefresh,
        empty = { FriendsEmpty(section, isSearching = uiState.isSearching, onFindPeople = navigation.onFindPeople) },
    ) {
        when (section) {
            FriendsSection.FRIENDS -> {
                val row: @Composable (SocialPerson, Shape) -> Unit = { person, shape ->
                    SocialPersonRow(
                        person = person,
                        subtitle = friendSubtitle(person, uiState.presenceLabels[person.userId]),
                        presence = uiState.presence[person.userId],
                        shape = shape,
                        onOpen = { open(person) },
                        onLongClick = { onOpenMenu(section, person) },
                    ) {
                        SocialRowIconButton(
                            icon = BonchIcons.Chat,
                            description = stringResource(R.string.friends_action_write),
                            onClick = { navigation.onWriteMessage(person.userId) },
                        )
                    }
                }
                peopleSection(
                    people = uiState.friendsOnline,
                    sectionKey = "online",
                    header = onlineHeader,
                    row = row,
                )
                peopleSection(
                    people = uiState.friendsOthers,
                    sectionKey = "others",
                    header = othersHeader.takeIf { uiState.friendsOnline.isNotEmpty() },
                    row = row,
                )
            }

            FriendsSection.REQUESTS -> {
                peopleSection(
                    people = uiState.incoming.people,
                    sectionKey = "incoming",
                    header = newHeader,
                ) { person, shape ->
                    val outcome = uiState.outcomes[person.userId]
                    SocialPersonRow(
                        person = person,
                        subtitle = incomingSubtitle(person),
                        presence = uiState.presence[person.userId],
                        shape = shape,
                        onOpen = { open(person) },
                        onLongClick = { onOpenMenu(section, person) },
                        isNew = person.isNew && outcome == null,
                        below = {
                            RequestAnswer(
                                outcome = outcome,
                                isBusy = person.userId in uiState.busy,
                                onAccept = { onPerform(SocialAction.FOLLOW, person, section) },
                                onKeep = { onPerform(SocialAction.DISMISS_REQUEST, person, section) },
                            )
                        },
                    )
                    PresenceInterest(person.userId, actions::onUserShown, actions::onUserHidden)
                }
                peopleSection(
                    people = uiState.outgoing.people,
                    sectionKey = "outgoing",
                    header = sentHeader,
                ) { person, shape ->
                    SocialPersonRow(
                        person = person,
                        subtitle = person.since?.let { sinceText(it, uiState.now) } ?: person.defaultSubtitle(),
                        presence = uiState.presence[person.userId],
                        shape = shape,
                        onOpen = { open(person) },
                        onLongClick = { onOpenMenu(section, person) },
                    ) {
                        SocialRowButton(
                            label = stringResource(R.string.friends_action_revoke),
                            kind = SocialButtonKind.NEUTRAL,
                            isBusy = person.userId in uiState.busy,
                            description = stringResource(R.string.friends_action_revoke_long),
                            onClick = { onPerform(SocialAction.UNFOLLOW, person, section) },
                        )
                    }
                    PresenceInterest(person.userId, actions::onUserShown, actions::onUserHidden)
                }
            }

            FriendsSection.FOLLOWERS -> peopleSection(
                people = uiState.followers.people,
                sectionKey = "followers",
                header = followersHeader,
            ) { person, shape ->
                SocialPersonRow(
                    person = person,
                    subtitle = if (person.relation?.requestDismissed == true) {
                        stringResource(R.string.friends_subtitle_kept)
                    } else {
                        person.defaultSubtitle()
                    },
                    presence = uiState.presence[person.userId],
                    shape = shape,
                    onOpen = { open(person) },
                    onLongClick = { onOpenMenu(section, person) },
                ) {
                    SocialRowIconButton(
                        icon = BonchIcons.PersonAdd,
                        description = stringResource(R.string.friends_action_add_long),
                        isBusy = person.userId in uiState.busy,
                        onClick = { onPerform(SocialAction.FOLLOW, person, section) },
                    )
                    IconButton(onClick = { onOpenMenu(section, person) }) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.users_more_actions),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                PresenceInterest(person.userId, actions::onUserShown, actions::onUserHidden)
            }

            FriendsSection.FOLLOWING -> peopleSection(
                people = uiState.following.people,
                sectionKey = "following",
                header = followingHeader,
            ) { person, shape ->
                val relation = person.relation
                SocialPersonRow(
                    person = person,
                    subtitle = if (relation != null && relation.following && !relation.followedBy) {
                        stringResource(R.string.friends_subtitle_waiting)
                    } else {
                        person.defaultSubtitle()
                    },
                    presence = uiState.presence[person.userId],
                    shape = shape,
                    onOpen = { open(person) },
                    onLongClick = { onOpenMenu(section, person) },
                ) {
                    SocialRowButton(
                        label = stringResource(R.string.friends_action_unfollow),
                        kind = SocialButtonKind.NEUTRAL,
                        isBusy = person.userId in uiState.busy,
                        onClick = { onPerform(SocialAction.UNFOLLOW, person, section) },
                    )
                }
                PresenceInterest(person.userId, actions::onUserShown, actions::onUserHidden)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RequestAnswer(outcome: RequestOutcome?, isBusy: Boolean, onAccept: () -> Unit, onKeep: () -> Unit) {
    AnimatedContent(
        targetState = outcome,
        transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
        contentAlignment = Alignment.CenterStart,
        label = "request-answer",
        modifier = Modifier.padding(top = 4.dp).heightIn(min = 48.dp),
    ) { shown ->
        when (shown) {
            RequestOutcome.ACCEPTED -> OutcomeLine(
                text = stringResource(R.string.friends_outcome_accepted),
                color = LocalAccentPalette.current.green.accent,
                icon = Icons.Default.Check,
            )
            RequestOutcome.KEPT_AS_FOLLOWER -> OutcomeLine(
                text = stringResource(R.string.friends_outcome_kept),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            null -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SocialRowButton(
                    label = stringResource(R.string.friends_action_accept),
                    kind = SocialButtonKind.FILLED,
                    isBusy = isBusy,
                    onClick = onAccept,
                )
                SocialRowButton(
                    label = stringResource(R.string.friends_action_keep),
                    kind = SocialButtonKind.NEUTRAL,
                    enabled = !isBusy,
                    description = stringResource(R.string.friends_action_keep_long),
                    onClick = onKeep,
                )
            }
        }
    }
}

@Composable
private fun OutcomeLine(text: String, color: Color, icon: ImageVector? = null) {
    Row(modifier = Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

@Composable
private fun friendSubtitle(person: SocialPerson, label: PresenceLabel?): String? = when {
    person.group != null -> person.group
    label == PresenceLabel.Online -> presenceLabelText(label)
    label != null -> stringResource(R.string.friends_last_seen, presenceLabelText(label))
    else -> person.defaultSubtitle()
}

@Composable
private fun incomingSubtitle(person: SocialPerson): String? {
    val mutual = person.mutualFriends?.let { pluralStringResource(R.plurals.friends_mutual, it, it) }
    return listOfNotNull(person.defaultSubtitle(), mutual).joinToString(" · ").ifEmpty { null }
}

@Composable
private fun sinceText(at: Instant, now: Instant): String = when (val time = feedRelativeTime(at, now)) {
    FeedRelativeTime.Now -> stringResource(R.string.presence_just_now)
    is FeedRelativeTime.Minutes -> pluralStringResource(R.plurals.presence_minutes_ago, time.n, time.n)
    is FeedRelativeTime.Hours -> pluralStringResource(R.plurals.friends_hours_ago, time.n, time.n)
    is FeedRelativeTime.Days -> pluralStringResource(R.plurals.friends_days_ago, time.n, time.n)
}

@Composable
private fun FriendsEmpty(section: FriendsSection, isSearching: Boolean, onFindPeople: () -> Unit) {
    val modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp)
    if (isSearching) {
        MessageState(
            icon = BonchIcons.People,
            title = stringResource(R.string.users_nothing_found),
            body = stringResource(R.string.users_nothing_found_body),
            modifier = modifier,
        )
        return
    }
    val findPeople: @Composable () -> Unit = {
        Button(onClick = onFindPeople) { Text(stringResource(R.string.friends_find_people)) }
    }
    when (section) {
        FriendsSection.FRIENDS -> MessageState(
            icon = BonchIcons.Group,
            title = stringResource(R.string.friends_empty_title),
            body = stringResource(R.string.friends_empty_body),
            action = findPeople,
            modifier = modifier,
        )
        FriendsSection.REQUESTS -> MessageState(
            icon = BonchIcons.PersonAdd,
            title = stringResource(R.string.friends_requests_empty_title),
            action = findPeople,
            modifier = modifier,
        )
        FriendsSection.FOLLOWERS -> MessageState(
            icon = BonchIcons.Groups,
            title = stringResource(R.string.friends_followers_empty_title),
            body = stringResource(R.string.friends_followers_empty_body),
            modifier = modifier,
        )
        FriendsSection.FOLLOWING -> MessageState(
            icon = BonchIcons.HowToReg,
            title = stringResource(R.string.friends_following_empty_title),
            body = stringResource(R.string.friends_following_empty_body),
            action = findPeople,
            modifier = modifier,
        )
    }
}

private const val READ_AHEAD_DELAY_MILLIS = 350L

private val FixedTabsMinWidth = 480.dp
