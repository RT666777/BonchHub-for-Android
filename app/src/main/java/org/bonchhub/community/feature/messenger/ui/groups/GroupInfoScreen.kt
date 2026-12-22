package org.bonchhub.community.feature.messenger.ui.groups

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSwitchRow
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.StatusEmojiIcon
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.feature.messenger.domain.GROUP_MAX_MEMBERS
import org.bonchhub.community.feature.messenger.domain.GroupMember
import org.bonchhub.community.feature.messenger.domain.GroupRole
import org.bonchhub.community.feature.messenger.ui.components.GroupAvatar
import org.bonchhub.community.feature.presence.domain.PresenceLabel
import org.bonchhub.community.feature.presence.domain.presenceLabel
import org.bonchhub.community.feature.presence.ui.presenceLabelText

private sealed interface MemberPrompt {
    data class Remove(val member: GroupMember) : MemberPrompt
    data class Transfer(val member: GroupMember) : MemberPrompt
}

@Composable
fun GroupInfoRoute(
    onBack: () -> Unit,
    onLeft: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onEdit: (Long) -> Unit,
    onAddMembers: (Long) -> Unit,
    viewModel: GroupInfoViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.left.collect { onLeft() } }

    GroupInfoScreen(
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::refresh,
        onMutedChanged = viewModel::onMutedChanged,
        onOpenProfile = onOpenProfile,
        onEdit = { onEdit(uiState.chatId) },
        onAddMembers = { onAddMembers(uiState.chatId) },
        onRemove = viewModel::onRemove,
        onSetRole = viewModel::onSetRole,
        onLeave = viewModel::onLeave,
    )

    uiState.failure?.let { failure ->
        GroupFailureSheet(failure = failure, onDismiss = viewModel::onDismissFailure)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupInfoScreen(
    uiState: GroupInfoUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onMutedChanged: (Boolean) -> Unit,
    onOpenProfile: (String) -> Unit,
    onEdit: () -> Unit,
    onAddMembers: () -> Unit,
    onRemove: (String) -> Unit,
    onSetRole: (String, GroupRole) -> Unit,
    onLeave: () -> Unit,
) {
    val haptics = LocalHaptics.current
    val accents = LocalAccentPalette.current
    var actionsFor by remember { mutableStateOf<GroupMember?>(null) }
    var prompt by remember { mutableStateOf<MemberPrompt?>(null) }
    var confirmingLeave by remember { mutableStateOf(false) }
    val group = uiState.group

    DetailScaffold(
        title = stringResource(R.string.group_info_title),
        onBack = onBack,
        actions = {
            if (group?.viewerRole?.canEditInfo == true) {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Create, contentDescription = stringResource(R.string.group_info_edit))
                }
            }
        },
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            val phase = when {
                group != null -> 2
                !uiState.hasSettled || uiState.isRefreshing -> 0
                else -> 1
            }
            AnimatedContent(
                targetState = phase,
                transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
                label = "group-info-phase",
            ) { current ->
                when {
                    current == 0 -> Box(Modifier.fillMaxSize())
                    current == 1 || group == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        MessageState(
                            icon = BonchIcons.Group,
                            title = stringResource(R.string.group_info_unavailable_title),
                            body = stringResource(R.string.group_info_unavailable_body),
                        )
                    }
                    else -> PullToRefreshBox(
                        isRefreshing = uiState.isRefreshing && uiState.members.isNotEmpty(),
                        onRefresh = {
                            haptics.threshold()
                            onRefresh()
                        },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        val membersHeader = pluralStringResource(
                            R.plurals.group_members_count,
                            group.memberCount,
                            group.memberCount,
                        )
                        val isFull = group.memberCount >= GROUP_MAX_MEMBERS
                        val fullFooter = stringResource(R.string.group_info_full_footer, GROUP_MAX_MEMBERS)

                        LazyColumn(
                            modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp),
                        ) {
                            item(key = "header") {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    GroupAvatar(title = group.title, photo = group.photo, size = 96.dp)
                                    Spacer(Modifier.size(4.dp))
                                    Text(
                                        text = group.title,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        text = membersHeader,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            item(key = "mute") {
                                BonchListSection {
                                    BonchSwitchRow(
                                        shape = BonchListDefaults.RowShape,
                                        checked = uiState.isMuted,
                                        onCheckedChange = { muted ->
                                            haptics.toggle(muted)
                                            onMutedChanged(muted)
                                        },
                                    ) {
                                        BonchRowIcon(
                                            icon = BonchIcons.NotificationsOff,
                                            container = accents.purple.container,
                                            tint = accents.purple.onContainer,
                                        )
                                        Spacer(Modifier.width(14.dp))
                                        BonchRowText(
                                            title = stringResource(R.string.group_info_mute),
                                            subtitle = stringResource(R.string.group_info_mute_subtitle),
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }

                            item(key = "add") {
                                BonchListSection(header = membersHeader) {
                                    BonchListRow(
                                        shape = BonchListDefaults.rowShape(index = 0, count = 2),
                                        onClick = onAddMembers.takeIf { !isFull },
                                    ) {
                                        BonchRowIcon(
                                            icon = BonchIcons.GroupAdd,
                                            container = MaterialTheme.colorScheme.primaryContainer,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            enabled = !isFull,
                                        )
                                        Spacer(Modifier.width(14.dp))
                                        BonchRowText(
                                            title = stringResource(R.string.group_info_add_members),
                                            titleColor = if (isFull) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            },
                                        )
                                    }
                                }
                            }

                            if (uiState.members.isEmpty()) {
                                item(key = "members-pending") {
                                    BonchListRow(
                                        shape = BonchListDefaults.rowShape(index = 1, count = 2),
                                        modifier = Modifier.padding(top = BonchListDefaults.RowSpacing),
                                    ) {
                                        if (uiState.refreshFailed) {
                                            BonchRowText(title = stringResource(R.string.group_info_members_failed))
                                        } else {
                                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                                            }
                                        }
                                    }
                                }
                            } else {
                                val total = uiState.members.size + 1
                                uiState.members.forEachIndexed { index, member ->
                                    item(key = "member-${member.userId}") {
                                        val isMe = member.userId == uiState.currentUserId
                                        val menu = memberActions(member, group.viewerRole, isMe)
                                        MemberRow(
                                            member = member,
                                            isMe = isMe,
                                            presence = presenceSubtitle(member, isMe, uiState),
                                            isBusy = member.userId in uiState.busyMemberIds,
                                            shape = BonchListDefaults.rowShape(index = index + 1, count = total),
                                            onClick = { if (!isMe && !member.isDeleted) onOpenProfile(member.userId) },
                                            onLongClick = { actionsFor = member }.takeIf { menu.isNotEmpty() },
                                            modifier = Modifier.padding(top = BonchListDefaults.RowSpacing),
                                        )
                                    }
                                }
                            }

                            if (isFull) {
                                item(key = "full") {
                                    Text(
                                        text = fullFooter,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    )
                                }
                            }

                            item(key = "leave") {
                                BonchListSection(modifier = Modifier.padding(top = 20.dp)) {
                                    BonchListRow(
                                        shape = BonchListDefaults.RowShape,
                                        onClick = { confirmingLeave = true }.takeIf { !uiState.isLeaving },
                                    ) {
                                        BonchRowIcon(
                                            icon = BonchIcons.Logout,
                                            container = MaterialTheme.colorScheme.errorContainer,
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                        Spacer(Modifier.width(14.dp))
                                        BonchRowText(
                                            title = stringResource(R.string.group_action_leave),
                                            titleColor = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (uiState.isLeaving) {
                                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    actionsFor?.let { member ->
        val viewerRole = group?.viewerRole ?: GroupRole.MEMBER
        val actions = memberActions(member, viewerRole, isMe = false).map { action ->
            when (action) {
                MemberAction.OPEN_PROFILE -> BonchAction(
                    icon = Icons.Default.Person,
                    label = stringResource(R.string.group_member_open_profile),
                    onClick = {
                        actionsFor = null
                        onOpenProfile(member.userId)
                    },
                )
                MemberAction.MAKE_ADMIN -> BonchAction(
                    icon = BonchIcons.Star,
                    label = stringResource(R.string.group_member_make_admin),
                    onClick = {
                        actionsFor = null
                        onSetRole(member.userId, GroupRole.ADMIN)
                    },
                )
                MemberAction.REVOKE_ADMIN -> BonchAction(
                    icon = BonchIcons.StarOutline,
                    label = stringResource(R.string.group_member_revoke_admin),
                    onClick = {
                        actionsFor = null
                        onSetRole(member.userId, GroupRole.MEMBER)
                    },
                )
                MemberAction.TRANSFER -> BonchAction(
                    icon = BonchIcons.Verified,
                    label = stringResource(R.string.group_member_transfer),
                    onClick = {
                        actionsFor = null
                        prompt = MemberPrompt.Transfer(member)
                    },
                )
                MemberAction.REMOVE -> BonchAction(
                    icon = BonchIcons.PersonRemove,
                    label = stringResource(R.string.group_member_remove),
                    isDestructive = true,
                    onClick = {
                        actionsFor = null
                        prompt = MemberPrompt.Remove(member)
                    },
                )
            }
        }
        BonchActionSheet(title = member.displayName, actions = actions, onDismiss = { actionsFor = null })
    }

    when (val current = prompt) {
        is MemberPrompt.Remove -> BonchConfirmSheet(
            icon = BonchIcons.PersonRemove,
            title = stringResource(R.string.group_remove_confirm_title),
            body = stringResource(R.string.group_remove_confirm_body, current.member.displayName),
            confirmLabel = stringResource(R.string.group_remove_confirm),
            isDestructive = true,
            onConfirm = {
                prompt = null
                onRemove(current.member.userId)
            },
            onDismiss = { prompt = null },
        )
        is MemberPrompt.Transfer -> BonchConfirmSheet(
            icon = BonchIcons.Verified,
            title = stringResource(R.string.group_transfer_confirm_title),
            body = stringResource(R.string.group_transfer_confirm_body, current.member.displayName),
            confirmLabel = stringResource(R.string.group_transfer_confirm),
            isDestructive = true,
            onConfirm = {
                prompt = null
                onSetRole(current.member.userId, GroupRole.OWNER)
            },
            onDismiss = { prompt = null },
        )
        null -> Unit
    }

    if (confirmingLeave && group != null) {
        val heir = uiState.heir
        BonchConfirmSheet(
            icon = BonchIcons.Logout,
            title = stringResource(R.string.group_leave_confirm_title),
            body = if (heir != null) {
                stringResource(R.string.group_leave_confirm_body_heir, group.title, heir.displayName)
            } else {
                stringResource(R.string.group_leave_confirm_body, group.title)
            },
            confirmLabel = stringResource(R.string.group_action_leave),
            isDestructive = true,
            onConfirm = {
                confirmingLeave = false
                onLeave()
            },
            onDismiss = { confirmingLeave = false },
        )
    }
}

internal enum class MemberAction { OPEN_PROFILE, MAKE_ADMIN, REVOKE_ADMIN, TRANSFER, REMOVE }

internal fun memberActions(member: GroupMember, viewerRole: GroupRole, isMe: Boolean): List<MemberAction> {
    if (isMe) return emptyList()
    return buildList {
        if (!member.isDeleted) add(MemberAction.OPEN_PROFILE)
        if (viewerRole.canManageRoles) {
            when (member.role) {
                GroupRole.MEMBER -> add(MemberAction.MAKE_ADMIN)
                GroupRole.ADMIN -> add(MemberAction.REVOKE_ADMIN)
                GroupRole.OWNER -> Unit
            }
            if (member.role != GroupRole.OWNER && !member.isDeleted) add(MemberAction.TRANSFER)
        }
        if (viewerRole.canRemove(member.role)) add(MemberAction.REMOVE)
    }.takeIf { actions -> actions.any { it != MemberAction.OPEN_PROFILE } }.orEmpty()
}

private data class PresenceLine(val text: String, val isOnline: Boolean)

@Composable
private fun presenceSubtitle(member: GroupMember, isMe: Boolean, uiState: GroupInfoUiState): PresenceLine {
    val online = stringResource(R.string.presence_online)
    if (isMe) return PresenceLine(online, true)
    return when (val label = presenceLabel(uiState.presence[member.userId], uiState.now)) {
        null -> PresenceLine(stringResource(R.string.group_info_seen_recently), false)
        PresenceLabel.Online -> PresenceLine(online, true)
        else -> PresenceLine(stringResource(R.string.group_info_seen, presenceLabelText(label)), false)
    }
}

@Composable
private fun MemberRow(
    member: GroupMember,
    isMe: Boolean,
    presence: PresenceLine,
    isBusy: Boolean,
    shape: Shape,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    BonchListRow(
        shape = shape,
        modifier = modifier,
        onClick = onClick.takeIf { !isMe && !isBusy && !member.isDeleted },
        onLongClick = onLongClick.takeIf { !isBusy },
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    ) {
        BonchAvatar(name = member.displayName, size = 40.dp, photoUrl = member.avatarUrl)
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = if (isMe) stringResource(R.string.group_info_you) else member.displayName,
            subtitle = presence.text,
            subtitleColor = if (presence.isOnline) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            titleMaxLines = 1,
            titleTrailing = member.emoji?.let { emoji -> { StatusEmojiIcon(emoji) } },
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        when {
            isBusy -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            member.role == GroupRole.OWNER -> Text(
                text = stringResource(R.string.group_role_owner),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            member.role == GroupRole.ADMIN -> Text(
                text = stringResource(R.string.group_role_admin),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
