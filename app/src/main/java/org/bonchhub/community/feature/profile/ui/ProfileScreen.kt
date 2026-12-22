package org.bonchhub.community.feature.profile.ui

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchBadge
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.designsystem.component.UserBadgeSheet
import org.bonchhub.community.core.media.UserBadge
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.LocalCollapsingAppBar
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.winter.WinterMood
import org.bonchhub.community.core.winter.WinterScaffold
import org.bonchhub.community.core.winter.winterBarColors
import org.bonchhub.community.feature.awards.domain.AwardsError
import org.bonchhub.community.feature.awards.ui.AwardsSheets
import org.bonchhub.community.feature.awards.ui.AwardsUiState
import org.bonchhub.community.feature.awards.ui.OwnAwardsViewModel
import org.bonchhub.community.feature.awards.ui.awardsSection
import org.bonchhub.community.feature.awards.ui.rememberAwardsSheetsState
import org.bonchhub.community.feature.awards.ui.rememberCardStickers
import org.bonchhub.community.feature.cardmetal.ui.CardSticker
import org.bonchhub.community.core.ui.copyPlainText
import org.bonchhub.community.feature.academicinfo.domain.AcademicField
import org.bonchhub.community.feature.profile.ui.components.PhotoChooser
import org.bonchhub.community.feature.profile.ui.components.SignOutSheet
import org.bonchhub.community.feature.social.ui.FriendRequests
import org.bonchhub.community.feature.social.ui.FriendRequestsBannerSlot
import org.bonchhub.community.feature.users.ui.components.AboutActionSheet
import org.bonchhub.community.feature.users.ui.components.CardFriendsBand
import org.bonchhub.community.feature.users.ui.components.AcademicInfoActionSheet
import org.bonchhub.community.feature.users.ui.components.ProfileInfoSection
import org.bonchhub.community.feature.users.ui.components.StatusBadgeSheet
import org.bonchhub.community.feature.users.ui.components.UniversityCard
import org.bonchhub.community.feature.username.ui.UsernameActionSheet
import org.bonchhub.community.feature.username.ui.UsernameCodeSheet
import org.bonchhub.community.navigation.ProfileAcademicInfoDestination
import org.bonchhub.community.navigation.ProfileFriendsDestination
import org.bonchhub.community.navigation.ProfileUsernameDestination
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import org.bonchhub.community.feature.wall.ui.OwnWallViewModel
import org.bonchhub.community.feature.wall.ui.WallSheets
import org.bonchhub.community.feature.wall.ui.rememberWallSheetsState
import org.bonchhub.community.feature.wall.ui.wallSection
import org.bonchhub.community.navigation.CardStickersDestination
import org.bonchhub.community.navigation.PublicProfileDestination
import org.bonchhub.community.navigation.WallPostDestination
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

@Composable
fun ProfileRoute(
    onOpenPage: (Any) -> Unit,
    onSignIn: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
    awardsViewModel: OwnAwardsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val awards by awardsViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    LifecycleStartEffect(awardsViewModel) {
        awardsViewModel.onVisible()
        onStopOrDispose {}
    }

    val networkMessage = stringResource(R.string.profile_edit_error_network)
    val photoMessage = stringResource(R.string.profile_edit_error_avatar)
    val photoDeleteMessage = stringResource(R.string.profile_edit_error_avatar_delete)
    val unreadableMessage = stringResource(R.string.profile_edit_error_unreadable)
    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            snackbarHostState.showSnackbar(
                when (event) {
                    is ProfileEvent.PhotoFailed ->
                        if (event.error == LoadError.NETWORK) networkMessage else photoMessage
                    is ProfileEvent.PhotoDeleteFailed ->
                        if (event.error == LoadError.NETWORK) networkMessage else photoDeleteMessage
                    ProfileEvent.PhotoUnreadable -> unreadableMessage
                },
            )
        }
    }

    var section by rememberSaveable { mutableStateOf(OwnProfileSection.PROFILE) }
    var wallOpened by rememberSaveable { mutableStateOf(false) }
    val wallViewModel: OwnWallViewModel? = if (wallOpened) hiltViewModel() else null
    val wallSheets = rememberWallSheetsState()
    val wall = wallViewModel?.uiState?.collectAsStateWithLifecycle()?.value
    val wallComposer = wallViewModel?.composer?.collectAsStateWithLifecycle()?.value
    val wallEditor = wallViewModel?.editor?.collectAsStateWithLifecycle()?.value

    ProfileScreen(
        uiState = uiState,
        onOpenPage = onOpenPage,
        onSignIn = onSignIn,
        onSignOut = viewModel::onSignOut,
        snackbarHostState = snackbarHostState,
        onPhotoPicked = viewModel::onPhotoPicked,
        onDeletePhoto = viewModel::onDeletePhoto,
        awards = awards,
        awardEvents = awardsViewModel.events,
        onSetAwardPinned = awardsViewModel::setPinned,
        onSetAwardHidden = awardsViewModel::setHidden,
        section = section,
        onSectionChange = {
            section = it
            if (it == OwnProfileSection.WALL) wallOpened = true
        },
        wall = if (wallViewModel != null && wall != null) {
            {
                wallSection(
                    state = wall,
                    composer = wallComposer,
                    editor = wallEditor,
                    sheets = wallSheets,
                    actions = wallViewModel,
                    showsHeader = false,
                    onOpenAuthor = { userId -> onOpenPage(PublicProfileDestination(userId)) },
                    onOpenPost = { postId -> onOpenPage(WallPostDestination(postId)) },
                )
            }
        } else {
            null
        },
    )

    if (wallViewModel != null && wall != null) {
        val vm = wallViewModel
        WallSheets(
            state = wall,
            sheets = wallSheets,
            actions = vm,
            events = vm.uiEvents,
            reactionFailures = vm.reactionFailures,
            snackbarHostState = snackbarHostState,
        )
    }
}

enum class OwnProfileSection { PROFILE, WALL }

@Composable
private fun OwnProfileSectionSwitch(
    selected: OwnProfileSection,
    onSelect: (OwnProfileSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.wall_tabs_description)
    SingleChoiceSegmentedButtonRow(
        modifier = modifier.fillMaxWidth().semantics { contentDescription = description },
    ) {
        OwnProfileSection.entries.forEachIndexed { index, section ->
            SegmentedButton(
                selected = selected == section,
                onClick = { onSelect(section) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = OwnProfileSection.entries.size),
                label = {
                    Text(
                        stringResource(
                            when (section) {
                                OwnProfileSection.PROFILE -> R.string.wall_tab_profile
                                OwnProfileSection.WALL -> R.string.wall_tab_wall
                            },
                        ),
                    )
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    uiState: ProfileUiState,
    onOpenPage: (Any) -> Unit,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onPhotoPicked: (Uri) -> Unit = {},
    onDeletePhoto: () -> Unit = {},
    awards: AwardsUiState = AwardsUiState(),
    awardEvents: Flow<AwardsError> = emptyFlow(),
    onSetAwardPinned: (userAwardId: Int, pinned: Boolean) -> Unit = { _, _ -> },
    onSetAwardHidden: (userAwardId: Int, hidden: Boolean) -> Unit = { _, _ -> },
    section: OwnProfileSection = OwnProfileSection.PROFILE,
    onSectionChange: (OwnProfileSection) -> Unit = {},
    wall: (LazyListScope.() -> Unit)? = null,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val listState = rememberLazyListState()
    var confirmingSignOut by rememberSaveable { mutableStateOf(false) }
    var usernameActions by rememberSaveable { mutableStateOf(false) }
    var showingCode by rememberSaveable { mutableStateOf(false) }
    var aboutActions by rememberSaveable { mutableStateOf(false) }
    var academicActions by rememberSaveable { mutableStateOf<AcademicField?>(null) }
    var explainingBadge by rememberSaveable { mutableStateOf(false) }
    var explainingAchievement by rememberSaveable { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val copiedMessage = stringResource(R.string.users_copied)
    val awardSheets = rememberAwardsSheetsState()
    val cardStickers = rememberCardStickers(awards.awards)
    val copy: (String) -> Unit = { text ->
        scope.launch {
            if (clipboard.copyPlainText(text)) snackbarHostState.showSnackbar(copiedMessage)
        }
    }

    val barColors = winterBarColors()
    WinterScaffold(
        mood = WinterMood.BACKDROP,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nav_profile)) },
                actions = {
                    if (uiState.access == ProfileAccess.SIGNED_IN) {
                        IconButton(onClick = { ProfileEntry.EDIT.route?.let(onOpenPage) }) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = stringResource(R.string.profile_edit),
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = barColors.resting,
                    scrolledContainerColor = barColors.scrolled,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        CompositionLocalProvider(LocalCollapsingAppBar provides scrollBehavior) {
            ScrollToTopHandler(listState)

            CenteredContent(modifier = Modifier.padding(innerPadding)) {
                AnimatedContent(
                    targetState = uiState.access,
                    transitionSpec = {
                        fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects)
                    },
                    label = "profile-access",
                ) { access ->
                    when (access) {
                        ProfileAccess.UNDECIDED -> Box(Modifier.fillMaxSize())

                        ProfileAccess.SIGNED_OUT -> SignedOutProfile(onSignIn = onSignIn)

                        ProfileAccess.SIGNED_IN -> LazyColumn(
                            state = listState,
                            modifier = Modifier.imePadding().collapsingAppBarScroll().fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 12.dp,
                                end = 12.dp,
                                bottom = 24.dp,
                            ),
                        ) {
                            item(key = "card") {
                                OwnProfileCard(
                                    uiState = uiState,
                                    stickers = cardStickers,
                                    onPhotoPicked = onPhotoPicked,
                                    onDeletePhoto = onDeletePhoto,
                                    onEmojiClick = { explainingBadge = true },
                                    onBadgeClick = { badge -> explainingAchievement = badge.id },
                                    onOpenFriends = { unseen ->
                                        onOpenPage(ProfileFriendsDestination(requests = unseen))
                                    },
                                )
                            }

                            item(key = "sections", contentType = "sections") {
                                OwnProfileSectionSwitch(
                                    selected = section,
                                    onSelect = onSectionChange,
                                    modifier = Modifier.padding(top = 16.dp),
                                )
                            }

                            if (section == OwnProfileSection.WALL) {
                                wall?.invoke(this)
                            } else {
                                item(key = "requests", contentType = "requests") {
                                    FriendRequestsBannerSlot(
                                        requests = uiState.social
                                            ?.takeIf { it.incomingRequests > 0 }
                                            ?.let { FriendRequests(it.incomingRequests, uiState.requestPreview) },
                                        onClick = { onOpenPage(ProfileFriendsDestination(requests = true)) },
                                    )
                                }

                                item(key = "info") {
                                    ProfileInfoSection(
                                        username = uiState.username,
                                        invitesUsername = true,
                                        about = uiState.about,
                                        academic = uiState.academic,
                                        onUsernameClick = { onOpenPage(ProfileUsernameDestination) },
                                        onUsernameActions = { usernameActions = true },
                                        onShowCode = { showingCode = true },
                                        onAboutActions = { aboutActions = true },
                                        onAcademicClick = { entry -> academicActions = entry.field },
                                        modifier = Modifier.padding(top = 20.dp),
                                    )
                                }

                                awardsSection(state = awards, sheets = awardSheets)

                                ProfileSection.entries.forEach { group ->
                                    item(key = group.name) {
                                        BonchListSection(
                                            items = group.entries,
                                            header = stringResource(group.titleRes),
                                        ) { entry, shape ->
                                            ProfileRow(
                                                entry = entry,
                                                shape = shape,
                                                status = if (entry == ProfileEntry.CALENDAR) {
                                                    stringResource(
                                                        if (uiState.calendarSyncEnabled) {
                                                            R.string.profile_calendar_on
                                                        } else {
                                                            R.string.profile_calendar_off
                                                        },
                                                    )
                                                } else {
                                                    null
                                                },
                                                onClick = {
                                                    val route = entry.route
                                                    if (route == null) {
                                                        confirmingSignOut = true
                                                    } else {
                                                        onOpenPage(route)
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }

                                item(key = "version") { AppVersion() }
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.access == ProfileAccess.SIGNED_IN) {
        AwardsSheets(
            state = awards,
            sheets = awardSheets,
            events = awardEvents,
            onSetPinned = onSetAwardPinned,
            onSetHidden = onSetAwardHidden,
            pageSnackbar = snackbarHostState,
            onEditCardStickers = { userAwardId -> onOpenPage(CardStickersDestination(addAwardId = userAwardId)) },
        )
    }

    uiState.username?.let { username ->
        if (usernameActions) {
            UsernameActionSheet(
                username = username,
                onCopy = copy,
                onShowCode = { showingCode = true },
                onDismiss = { usernameActions = false },
            )
        }

        if (showingCode) {
            UsernameCodeSheet(
                username = username,
                displayName = uiState.name.ifBlank { stringResource(R.string.profile_no_name) },
                avatarUrl = uiState.avatarUrl,
                onDismiss = { showingCode = false },
            )
        }
    }

    uiState.about?.let { about ->
        if (aboutActions) {
            AboutActionSheet(
                about = about,
                onCopy = copy,
                onDismiss = { aboutActions = false },
                onEdit = { ProfileEntry.EDIT.route?.let(onOpenPage) },
            )
        }
    }

    uiState.academic.firstOrNull { it.field == academicActions }?.let { entry ->
        AcademicInfoActionSheet(
            entry = entry,
            onCopy = copy,
            onDismiss = { academicActions = null },
            onConfigure = { onOpenPage(ProfileAcademicInfoDestination) },
        )
    }

    if (explainingBadge) {
        uiState.emoji?.let { emoji ->
            StatusBadgeSheet(
                emoji = emoji,
                roleName = uiState.emojiRoleName,
                onDismiss = { explainingBadge = false },
            )
        }
    }

    uiState.badges.firstOrNull { it.id == explainingAchievement }?.let { badge ->
        UserBadgeSheet(badge = badge, onDismiss = { explainingAchievement = null })
    }

    if (confirmingSignOut) {
        SignOutSheet(
            onConfirm = {
                confirmingSignOut = false
                onSignOut()
            },
            onDismiss = { confirmingSignOut = false },
        )
    }
}

@Composable
private fun OwnProfileCard(
    uiState: ProfileUiState,
    stickers: List<CardSticker>,
    onPhotoPicked: (Uri) -> Unit,
    onDeletePhoto: () -> Unit,
    onEmojiClick: () -> Unit,
    onBadgeClick: (UserBadge) -> Unit,
    onOpenFriends: (unseenRequests: Boolean) -> Unit,
) {
    PhotoChooser(
        hasPhoto = uiState.avatarUrl != null,
        onPicked = onPhotoPicked,
        onDelete = onDeletePhoto,
    ) { openChooser ->
        UniversityCard(
            name = uiState.name.ifBlank { stringResource(R.string.profile_no_name) },
            role = uiState.role ?: stringResource(R.string.card_role_student),
            group = uiState.groupName,
            cardNumber = uiState.cardNumber,
            avatarUrl = uiState.avatarUrl,
            emoji = uiState.emoji,
            badges = uiState.badges,
            onEmojiClick = onEmojiClick,
            onBadgeClick = onBadgeClick,
            onPhotoClick = openChooser,
            photoClickLabel = stringResource(R.string.profile_edit_change_photo),
            isPhotoBusy = uiState.isPhotoBusy,
            friendsBand = uiState.social?.let { social ->
                CardFriendsBand(
                    friends = social.friends,
                    followers = social.followers,
                    unseenRequests = social.unseenRequests,
                    isOwn = true,
                    onClick = { onOpenFriends(social.unseenRequests > 0) },
                )
            },
            metal = true,
            stickers = stickers,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun ProfileRow(
    entry: ProfileEntry,
    shape: Shape,
    onClick: () -> Unit,
    status: String? = null,
) {
    val accent = entry.accent()

    BonchListRow(shape = shape, onClick = onClick) {
        BonchRowIcon(icon = entry.icon(), container = accent.container, tint = accent.onContainer)
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = stringResource(entry.titleRes),
            subtitle = stringResource(entry.subtitleRes),
            titleColor = entry.titleColor(),
            titleMaxLines = 1,
        )
        Spacer(Modifier.width(8.dp))
        status?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Spacer(Modifier.width(4.dp))
        }
        when {
            entry.isPending -> BonchBadge(
                text = stringResource(R.string.label_coming_soon),
                container = MaterialTheme.colorScheme.surfaceContainerHighest,
                content = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            entry.route == null -> Unit

            else -> Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SignedOutProfile(onSignIn: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().padding(bottom = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        MessageState(
            icon = Icons.Outlined.AccountCircle,
            title = stringResource(R.string.profile_signed_out_title),
            body = stringResource(R.string.profile_signed_out_body),
            action = {
                Button(onClick = onSignIn) { Text(stringResource(R.string.profile_sign_in)) }
            },
        )
    }
}

@Composable
private fun AppVersion() {
    Text(
        text = stringResource(
            R.string.profile_version,
            BuildConfig.VERSION_NAME,
            BuildConfig.VERSION_CODE,
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
    )
}

@Composable
private fun ProfileEntry.accent(): AccentColors = with(LocalAccentPalette.current) {
    when (this@accent) {
        ProfileEntry.NOTIFICATIONS -> red
        ProfileEntry.CALENDAR -> orange
        ProfileEntry.PRIVACY -> green
        ProfileEntry.APP -> teal
        ProfileEntry.SUGGESTION -> orange
        ProfileEntry.MY_SUGGESTIONS -> pink
        ProfileEntry.ROADMAP -> cyan
        ProfileEntry.SESSIONS -> indigo
        ProfileEntry.SIGN_OUT, ProfileEntry.EDIT -> blue
        ProfileEntry.DELETE_ACCOUNT -> AccentColors(
            accent = MaterialTheme.colorScheme.error,
            container = MaterialTheme.colorScheme.errorContainer,
            onContainer = MaterialTheme.colorScheme.onErrorContainer,
        )
    }
}

@Composable
private fun ProfileEntry.titleColor() = when (this) {
    ProfileEntry.DELETE_ACCOUNT -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurface
}

@Composable
internal fun ProfileEntry.icon(): ImageVector = when (this) {
    ProfileEntry.NOTIFICATIONS -> Icons.Default.Notifications
    ProfileEntry.CALENDAR -> Icons.Default.DateRange
    ProfileEntry.PRIVACY -> Icons.Default.Lock
    ProfileEntry.APP -> Icons.Default.Settings
    ProfileEntry.SUGGESTION -> BonchIcons.Lightbulb
    ProfileEntry.MY_SUGGESTIONS -> BonchIcons.FactCheck
    ProfileEntry.ROADMAP -> BonchIcons.Route
    ProfileEntry.SESSIONS -> BonchIcons.Devices
    ProfileEntry.SIGN_OUT -> BonchIcons.Logout
    ProfileEntry.DELETE_ACCOUNT -> Icons.Default.Delete
    ProfileEntry.EDIT -> Icons.Default.Edit
}
