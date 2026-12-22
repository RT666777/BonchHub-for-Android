package org.bonchhub.community.feature.users.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.SectionPage
import org.bonchhub.community.core.designsystem.component.UserBadgeSheet
import org.bonchhub.community.core.designsystem.component.rememberSkeletonAlpha
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.copyPlainText
import org.bonchhub.community.core.winter.WinterMood
import org.bonchhub.community.feature.academicinfo.domain.AcademicField
import org.bonchhub.community.feature.awards.ui.AwardsSheets
import org.bonchhub.community.feature.awards.ui.AwardsUiState
import org.bonchhub.community.feature.awards.ui.PublicAwardsViewModel
import org.bonchhub.community.feature.awards.ui.awardsSection
import org.bonchhub.community.feature.awards.ui.rememberAwardsSheetsState
import org.bonchhub.community.feature.awards.ui.rememberCardStickers
import org.bonchhub.community.feature.presence.ui.presenceLabelText
import org.bonchhub.community.feature.social.domain.FollowCircle
import org.bonchhub.community.feature.social.domain.FollowCircleState
import org.bonchhub.community.feature.social.domain.SocialListKind
import org.bonchhub.community.feature.social.domain.friendsBandList
import org.bonchhub.community.feature.social.domain.isFollowing
import org.bonchhub.community.feature.social.ui.PeopleListsSheet
import org.bonchhub.community.feature.social.ui.PeopleListsViewModel
import org.bonchhub.community.feature.social.ui.socialFailureText
import org.bonchhub.community.feature.username.domain.Username
import org.bonchhub.community.feature.username.ui.UsernameActionSheet
import org.bonchhub.community.feature.username.ui.UsernameCodeSheet
import org.bonchhub.community.feature.users.domain.PublicUser
import org.bonchhub.community.feature.users.domain.badgeRole
import org.bonchhub.community.feature.users.domain.studentCardNumber
import org.bonchhub.community.feature.users.domain.studentCardRole
import org.bonchhub.community.feature.users.ui.components.AboutActionSheet
import org.bonchhub.community.feature.users.ui.components.AcademicInfoActionSheet
import org.bonchhub.community.feature.users.ui.components.AvatarViewer
import org.bonchhub.community.feature.users.ui.components.CardFriendsBand
import org.bonchhub.community.feature.users.ui.components.ProfileActionItem
import org.bonchhub.community.feature.users.ui.components.ProfileActionStyle
import org.bonchhub.community.feature.users.ui.components.ProfileActionsRow
import org.bonchhub.community.feature.users.ui.components.ProfileInfoSection
import org.bonchhub.community.feature.users.ui.components.StatusBadgeSheet
import org.bonchhub.community.feature.users.ui.components.UniversityCard
import org.bonchhub.community.feature.wall.domain.WallException
import org.bonchhub.community.feature.wall.ui.PublicWallViewModel
import org.bonchhub.community.feature.wall.ui.WallSheets
import org.bonchhub.community.feature.wall.ui.rememberWallSheetsState
import org.bonchhub.community.feature.wall.ui.wallSection
import androidx.compose.foundation.lazy.LazyListScope
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

@Composable
fun PublicProfileRoute(
    onBack: () -> Unit,
    onWriteMessage: ((String) -> Unit)? = null,
    onOpenProfile: (String) -> Unit = {},
    onOpenWallPost: (Long) -> Unit = {},
    viewModel: PublicProfileViewModel = hiltViewModel(),
    awardsViewModel: PublicAwardsViewModel = hiltViewModel(),
    wallViewModel: PublicWallViewModel = hiltViewModel(),
    peopleViewModel: PeopleListsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val peopleLists by peopleViewModel.uiState.collectAsStateWithLifecycle()
    val awards by awardsViewModel.uiState.collectAsStateWithLifecycle()
    val wall by wallViewModel.uiState.collectAsStateWithLifecycle()
    val wallComposer by wallViewModel.composer.collectAsStateWithLifecycle()
    val wallEditor by wallViewModel.editor.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val networkMessage = stringResource(R.string.state_save_failed_network)
    val unknownMessage = stringResource(R.string.state_save_failed_unknown)
    val followSignInMessage = stringResource(R.string.profile_follow_sign_in)
    val followFailedMessage = stringResource(R.string.profile_follow_failed)

    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                is PublicProfileEvent.ActionFailed -> snackbarHostState.showSnackbar(
                    if (event.error == LoadError.NETWORK) networkMessage else unknownMessage,
                )
                is PublicProfileEvent.FollowFailed -> snackbarHostState.showSnackbar(
                    when (val error = event.error) {
                        is WallException.Refused -> error.serverMessage
                        is WallException.SignInRequired -> followSignInMessage
                        else -> followFailedMessage
                    },
                )
            }
        }
    }

    val friendsSignInMessage = stringResource(R.string.friends_action_sign_in)
    val friendsFailedMessage = stringResource(R.string.friends_action_failed)
    LaunchedEffect(peopleViewModel.failures) {
        peopleViewModel.failures.collect { error ->
            snackbarHostState.showSnackbar(socialFailureText(error, friendsSignInMessage, friendsFailedMessage))
        }
    }

    val wallSheets = rememberWallSheetsState()
    PublicProfileScreen(
        uiState = uiState,
        awards = awards,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onRefresh = {
            viewModel.onRefresh()
            wallViewModel.refresh()
        },
        onRetry = viewModel::onRetry,
        onWriteMessage = onWriteMessage,
        onToggleMuted = viewModel::onToggleMuted,
        onToggleBlocked = viewModel::onToggleBlocked,
        onToggleFollow = viewModel::onToggleFollow,
        onDismissRequest = viewModel::onDismissRequest,
        onDeleteChat = viewModel::onDeleteChat,
        onOpenPeople = { userId, kind -> peopleViewModel.open(userId, kind) },
        wall = { profile ->
            wallSection(
                state = wall,
                composer = wallComposer,
                editor = wallEditor,
                sheets = wallSheets,
                actions = wallViewModel,
                showsHeader = true,
                onOpenAuthor = onOpenProfile,
                onOpenPost = onOpenWallPost,
            )
        },
    )

    WallSheets(
        state = wall,
        sheets = wallSheets,
        actions = wallViewModel,
        events = wallViewModel.uiEvents,
        reactionFailures = wallViewModel.reactionFailures,
        snackbarHostState = snackbarHostState,
    )

    peopleLists?.let { lists ->
        PeopleListsSheet(
            state = lists,
            name = uiState.user?.displayName.orEmpty(),
            counts = uiState.counts,
            onListComposed = peopleViewModel::onListComposed,
            onLoadMore = peopleViewModel::onLoadMore,
            onAction = peopleViewModel::perform,
            onOpenProfile = onOpenProfile,
            onDismiss = peopleViewModel::close,
        )
    }
}

@Composable
fun PublicProfileScreen(
    uiState: PublicProfileUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    awards: AwardsUiState = AwardsUiState(),
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onWriteMessage: ((String) -> Unit)? = null,
    onToggleMuted: () -> Unit = {},
    onToggleBlocked: () -> Unit = {},
    onToggleFollow: () -> Unit = {},
    onDismissRequest: () -> Unit = {},
    onDeleteChat: () -> Unit = {},
    onOpenPeople: (userId: String, kind: SocialListKind) -> Unit = { _, _ -> },
    wall: LazyListScope.(PublicUser) -> Unit = {},
) {
    val user = uiState.user
    var viewingPhoto by rememberSaveable { mutableStateOf(false) }
    var explainingBadge by rememberSaveable { mutableStateOf(false) }
    var explainingAchievement by rememberSaveable { mutableStateOf<String?>(null) }
    var usernameActions by rememberSaveable { mutableStateOf(false) }
    var aboutActions by rememberSaveable { mutableStateOf(false) }
    var academicActions by rememberSaveable { mutableStateOf<AcademicField?>(null) }
    var showingCode by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    val awardSheets = rememberAwardsSheetsState()
    val cardStickers = rememberCardStickers(awards.awards)
    val haptics = LocalHaptics.current

    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val copiedMessage = stringResource(R.string.users_copied)
    val copy: (String) -> Unit = { text ->
        scope.launch {
            if (clipboard.copyPlainText(text)) snackbarHostState.showSnackbar(copiedMessage)
        }
    }

    SectionPage(
        title = stringResource(R.string.users_profile_title),
        onBack = onBack,
        content = user,
        status = uiState.status,
        onRefresh = onRefresh,
        onRetry = onRetry,
        emptyIcon = Icons.Default.Person,
        emptyTitle = stringResource(R.string.users_profile_missing_title),
        emptyBody = stringResource(R.string.users_profile_missing_body),
        snackbarHostState = snackbarHostState,
        mood = WinterMood.BACKDROP,
        actions = {
            user?.let {
                ProfileMenu(
                    user = it,
                    onCopy = copy,
                    onDeleteChat = if (uiState.actions?.chatId != null && !uiState.isSelf) {
                        { confirmingDelete = true }
                    } else {
                        null
                    },
                    deleteEnabled = uiState.actions?.isBusyWithChat != true,
                    onDismissRequest = onDismissRequest.takeIf {
                        uiState.actions?.hasIncomingRequest == true && !uiState.isSelf
                    },
                    dismissEnabled = uiState.actions?.follow?.isBusy != true,
                )
            }
        },
        skeleton = { ProfileSkeleton() },
    ) { profile ->
        item(key = "card") {
            UniversityCard(
                name = profile.displayName,
                role = studentCardRole(profile.roles.firstOrNull()?.name)
                    ?: stringResource(R.string.card_role_student),
                group = profile.status,
                cardNumber = studentCardNumber(profile.userId),
                avatarUrl = profile.avatarUrl,
                emoji = profile.emoji,
                badges = profile.badges,
                onEmojiClick = { explainingBadge = true },
                onBadgeClick = { badge -> explainingAchievement = badge.id },
                onPhotoClick = profile.avatarUrl?.let { { viewingPhoto = true } },
                photoClickLabel = stringResource(R.string.card_photo_open),
                presence = uiState.presence,
                presenceText = uiState.presence?.let { presenceLabelText(it) },
                friendsBand = uiState.counts?.takeIf { it.friends + it.followers > 0 }?.let { counts ->
                    CardFriendsBand(
                        friends = counts.friends,
                        followers = counts.followers,
                        onClick = { onOpenPeople(profile.userId, friendsBandList(counts.friends)) },
                    )
                },
                metal = true,
                stickers = cardStickers,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        val actions = uiState.actions
        if (actions != null && !uiState.isSelf) {
            item(key = "actions") {
                ProfileActionsRow(
                    items = profileActionItems(
                        actions = actions,
                        onWrite = onWriteMessage?.let { write -> { write(profile.userId) } },
                        onToggleFollow = {
                            actions.follow?.let { haptics.toggle(!it.isFollowing) }
                            onToggleFollow()
                        },
                        onToggleMuted = {
                            haptics.toggle(!actions.isMuted)
                            onToggleMuted()
                        },
                        onToggleBlocked = {
                            haptics.toggle(!actions.isBlocked)
                            onToggleBlocked()
                        },
                    ),
                    modifier = Modifier.padding(top = 16.dp, start = 4.dp, end = 4.dp),
                )
            }
        }

        item(key = "info") {
            ProfileInfoSection(
                username = profile.username,
                invitesUsername = false,
                about = profile.about,
                academic = profile.academic,
                onUsernameClick = { usernameActions = true },
                onUsernameActions = { usernameActions = true },
                onShowCode = { showingCode = true },
                onAboutActions = { aboutActions = true },
                onAcademicClick = { entry -> academicActions = entry.field },
                modifier = Modifier.padding(top = 20.dp),
            )
        }

        awardsSection(state = awards, sheets = awardSheets)

        if (profile.username == null && profile.about == null && profile.academic.isEmpty()) {
            item(key = "quiet") { QuietProfileNote() }
        }

        wall(profile)
    }

    if (user != null) {
        AwardsSheets(
            state = awards,
            sheets = awardSheets,
            events = emptyFlow(),
            onSetPinned = { _, _ -> },
            onSetHidden = { _, _ -> },
            pageSnackbar = snackbarHostState,
        )
    }

    user?.username?.let { username ->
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
                displayName = user.displayName,
                avatarUrl = user.avatarUrl,
                onDismiss = { showingCode = false },
            )
        }
    }

    user?.about?.let { about ->
        if (aboutActions) {
            AboutActionSheet(about = about, onCopy = copy, onDismiss = { aboutActions = false })
        }
    }

    user?.academic?.firstOrNull { it.field == academicActions }?.let { entry ->
        AcademicInfoActionSheet(entry = entry, onCopy = copy, onDismiss = { academicActions = null })
    }

    if (confirmingDelete) {
        BonchConfirmSheet(
            icon = Icons.Default.Delete,
            title = stringResource(R.string.chat_delete_confirm_title),
            body = stringResource(R.string.chat_delete_confirm_body),
            confirmLabel = stringResource(R.string.profile_action_delete_chat),
            isDestructive = true,
            onConfirm = {
                confirmingDelete = false
                haptics.confirm()
                onDeleteChat()
            },
            onDismiss = { confirmingDelete = false },
        )
    }

    if (viewingPhoto && user?.avatarUrl != null) {
        AvatarViewer(photoUrl = user.avatarUrl, onDismiss = { viewingPhoto = false })
    }

    if (explainingBadge && user?.emoji != null) {
        StatusBadgeSheet(
            emoji = user.emoji,
            roleName = user.badgeRole()?.name,
            onDismiss = { explainingBadge = false },
        )
    }

    user?.badges?.firstOrNull { it.id == explainingAchievement }?.let { badge ->
        UserBadgeSheet(badge = badge, onDismiss = { explainingAchievement = null })
    }
}

@Composable
private fun profileActionItems(
    actions: ProfileActions,
    onWrite: (() -> Unit)?,
    onToggleFollow: () -> Unit,
    onToggleMuted: () -> Unit,
    onToggleBlocked: () -> Unit,
): List<ProfileActionItem> = buildList {
    val follow = actions.follow
    if (follow != null) {
        add(
            ProfileActionItem(
                label = stringResource(follow.labelRes()),
                icon = follow.icon(),
                onClick = onToggleFollow,
                style = if (follow.isProminent) ProfileActionStyle.PROMINENT else ProfileActionStyle.STANDARD,
                description = stringResource(
                    when {
                        follow.isFollowing -> R.string.profile_action_unfollow_description
                        follow.state == FollowCircleState.ACCEPT -> R.string.profile_action_accept_description
                        else -> R.string.profile_action_follow_description
                    },
                ),
                isBusy = follow.isBusy,
                enabled = follow.enabled && !actions.isBusyWithChat,
            ),
        )
    }
    if (onWrite != null) {
        add(
            ProfileActionItem(
                label = stringResource(R.string.profile_action_write),
                icon = BonchIcons.Chat,
                onClick = onWrite,
                style = if (follow?.isProminent == true) ProfileActionStyle.STANDARD else ProfileActionStyle.PROMINENT,
                enabled = !actions.isBusyWithChat,
            ),
        )
    }
    add(
        ProfileActionItem(
            label = stringResource(
                if (actions.isMuted) R.string.profile_action_muted else R.string.profile_action_sound,
            ),
            icon = if (actions.isMuted) BonchIcons.NotificationsOff else BonchIcons.Notifications,
            onClick = onToggleMuted,
            description = stringResource(
                if (actions.isMuted) {
                    R.string.profile_action_unmute_description
                } else {
                    R.string.profile_action_mute_description
                },
            ),
            isBusy = actions.isUpdatingMute,
            enabled = !actions.isBusyWithChat,
        ),
    )
    add(
        ProfileActionItem(
            label = stringResource(
                if (actions.isBlocked) R.string.profile_action_allow else R.string.profile_action_restrict,
            ),
            icon = if (actions.isBlocked) Icons.Default.CheckCircle else BonchIcons.Block,
            onClick = onToggleBlocked,
            description = stringResource(
                if (actions.isBlocked) {
                    R.string.profile_action_allow_description
                } else {
                    R.string.profile_action_restrict_description
                },
            ),
            isBusy = actions.isUpdatingBlock,
            enabled = !actions.isBusyWithChat,
        ),
    )
}

private fun FollowCircle.labelRes(): Int = when (state) {
    FollowCircleState.FOLLOW -> R.string.profile_action_follow
    FollowCircleState.ACCEPT -> R.string.profile_action_accept
    FollowCircleState.FOLLOW_BACK -> R.string.profile_action_follow_back
    FollowCircleState.FOLLOWING -> R.string.profile_action_following
    FollowCircleState.FRIENDS -> R.string.profile_action_friends
}

@Composable
private fun FollowCircle.icon() = when (state) {
    FollowCircleState.FOLLOW, FollowCircleState.ACCEPT, FollowCircleState.FOLLOW_BACK -> BonchIcons.PersonAdd
    FollowCircleState.FOLLOWING -> BonchIcons.HowToReg
    FollowCircleState.FRIENDS -> BonchIcons.Group
}

@Composable
private fun QuietProfileNote() {
    Text(
        text = stringResource(R.string.users_profile_quiet),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
    )
}

@Composable
private fun ProfileMenu(
    user: PublicUser,
    onCopy: (String) -> Unit,
    onDeleteChat: (() -> Unit)?,
    deleteEnabled: Boolean,
    onDismissRequest: (() -> Unit)?,
    dismissEnabled: Boolean,
) {
    var open by remember { mutableStateOf(false) }

    IconButton(onClick = { open = true }) {
        Icon(
            imageVector = Icons.Default.MoreVert,
            contentDescription = stringResource(R.string.users_more_actions),
        )
    }

    if (open) {
        BonchActionSheet(
            onDismiss = { open = false },
            title = user.displayName,
            actions = buildList {
                if (onDismissRequest != null) {
                    add(
                        BonchAction(
                            icon = BonchIcons.HowToReg,
                            label = stringResource(R.string.profile_action_keep_follower),
                            enabled = dismissEnabled,
                            onClick = onDismissRequest,
                        ),
                    )
                }
                add(
                    BonchAction(
                        icon = BonchIcons.ContentCopy,
                        label = stringResource(R.string.users_copy_name),
                        onClick = {
                            open = false
                            onCopy(user.displayName)
                        },
                    ),
                )
                add(
                    BonchAction(
                        icon = BonchIcons.Link,
                        label = stringResource(R.string.username_copy_link),
                        enabled = user.username != null,
                        onClick = {
                            open = false
                            user.username?.let { onCopy(Username.link(it)) }
                        },
                    ),
                )
                add(
                    BonchAction(
                        icon = BonchIcons.Description,
                        label = stringResource(R.string.users_copy_id),
                        onClick = {
                            open = false
                            onCopy(user.userId)
                        },
                    ),
                )
                if (onDeleteChat != null) {
                    add(
                        BonchAction(
                            icon = Icons.Default.Delete,
                            label = stringResource(R.string.profile_action_delete_chat),
                            isDestructive = true,
                            enabled = deleteEnabled,
                            onClick = {
                                open = false
                                onDeleteChat()
                            },
                        ),
                    )
                }
            },
        )
    }
}

@Composable
private fun ProfileSkeleton() {
    val alpha = rememberSkeletonAlpha()
    val placeholder = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f)

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .aspectRatio(1.65f)
                .clip(RoundedCornerShape(18.dp))
                .alpha(alpha)
                .background(placeholder),
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .alpha(alpha)
                        .background(placeholder),
                )
            }
        }
        Spacer(Modifier.height(36.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .clip(BonchListDefaults.RowShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
    }
}
