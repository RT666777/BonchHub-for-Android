package org.bonchhub.community.feature.privacy.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSwitchRow
import org.bonchhub.community.core.designsystem.component.SectionPage
import org.bonchhub.community.core.designsystem.component.SectionSkeleton
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.academicinfo.domain.AcademicField
import org.bonchhub.community.feature.academicinfo.domain.AcademicInfo
import org.bonchhub.community.feature.username.domain.Username
import org.bonchhub.community.feature.wall.ui.settings.WallSettingsViewModel
import org.bonchhub.community.feature.wall.ui.settings.wallSettingsSection
import org.bonchhub.community.feature.messenger.ui.groups.GroupInvitesViewModel
import org.bonchhub.community.feature.messenger.ui.groups.groupInvitesSection
import androidx.compose.foundation.lazy.LazyListScope
import org.bonchhub.community.feature.users.ui.components.titleRes

@Composable
fun PrivacyRoute(
    onBack: () -> Unit,
    onOpenAcademicInfo: () -> Unit,
    viewModel: PrivacyViewModel = hiltViewModel(),
    wallSettingsViewModel: WallSettingsViewModel = hiltViewModel(),
    groupInvitesViewModel: GroupInvitesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val wallSettings by wallSettingsViewModel.uiState.collectAsStateWithLifecycle()
    val groupInvites by groupInvitesViewModel.policy.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val networkMessage = stringResource(R.string.state_save_failed_network)
    val unknownMessage = stringResource(R.string.state_save_failed_unknown)

    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                is PrivacyEvent.SaveFailed -> snackbarHostState.showSnackbar(
                    when (event.error) {
                        LoadError.NETWORK -> networkMessage
                        else -> unknownMessage
                    },
                )
            }
        }
    }

    PrivacyScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onRefresh = {
            viewModel.onRefresh()
            wallSettingsViewModel.load()
        },
        onRetry = viewModel::onRetry,
        onProfileVisibilityChanged = viewModel::onProfileVisibilityChanged,
        onLeaderboardVisibilityChanged = viewModel::onLeaderboardVisibilityChanged,
        onOpenAcademicInfo = onOpenAcademicInfo,
        wall = {
            wallSettingsSection(
                state = wallSettings,
                onWhoCanPost = wallSettingsViewModel::setWhoCanPost,
                onWhoCanComment = wallSettingsViewModel::setWhoCanComment,
                onRetry = wallSettingsViewModel::load,
            )
            groupInvitesSection(policy = groupInvites, onSelect = groupInvitesViewModel::onSelect)
        },
    )
}

@Composable
fun PrivacyScreen(
    uiState: PrivacyUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onProfileVisibilityChanged: (Boolean) -> Unit,
    onLeaderboardVisibilityChanged: (Boolean) -> Unit,
    onOpenAcademicInfo: () -> Unit = {},
    wall: LazyListScope.() -> Unit = {},
) {
    val haptics = LocalHaptics.current
    val accents = LocalAccentPalette.current

    var releasingUsername by rememberSaveable { mutableStateOf<String?>(null) }

    SectionPage(
        title = stringResource(R.string.profile_privacy),
        onBack = onBack,
        content = uiState.settings,
        status = uiState.status,
        onRefresh = onRefresh,
        onRetry = onRetry,
        snackbarHostState = snackbarHostState,
        emptyIcon = BonchIcons.Visibility,
        emptyTitle = stringResource(R.string.privacy_empty_title),
        emptyBody = stringResource(R.string.privacy_empty_body),
        skeleton = { SectionSkeleton(rows = 2) },
    ) { settings ->
        item(key = "profile") {
            BonchListSection(
                header = stringResource(R.string.privacy_section_profile),
                footer = stringResource(R.string.privacy_public_footer),
            ) {
                PrivacySwitchRow(
                    icon = BonchIcons.Visibility,
                    accent = accents.green,
                    title = stringResource(R.string.privacy_public),
                    subtitle = stringResource(R.string.privacy_public_subtitle),
                    checked = settings.isProfilePublic,
                    onCheckedChange = { isPublic ->
                        val username = uiState.username
                        if (!isPublic && username != null) {
                            releasingUsername = username
                        } else {
                            haptics.toggle(isPublic)
                            onProfileVisibilityChanged(isPublic)
                        }
                    },
                )
            }
        }

        item(key = "academic") {
            BonchListSection(
                header = stringResource(R.string.privacy_section_academic),
                footer = stringResource(R.string.privacy_academic_footer),
            ) {
                BonchListRow(shape = BonchListDefaults.RowShape, onClick = onOpenAcademicInfo) {
                    BonchRowIcon(
                        icon = BonchIcons.School,
                        container = accents.indigo.container,
                        tint = accents.indigo.onContainer,
                    )
                    Spacer(Modifier.width(14.dp))
                    BonchRowText(
                        title = stringResource(R.string.academic_title),
                        subtitle = uiState.academic?.let { academicSummary(it) },
                        titleMaxLines = 1,
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        wall()

        item(key = "leaderboards") {
            BonchListSection(
                header = stringResource(R.string.privacy_section_leaderboards),
                footer = stringResource(R.string.privacy_leaderboards_footer),
            ) {
                PrivacySwitchRow(
                    icon = BonchIcons.Trophy,
                    accent = accents.orange,
                    title = stringResource(R.string.privacy_leaderboards),
                    subtitle = stringResource(R.string.privacy_leaderboards_subtitle),
                    checked = settings.isListedInLeaderboards,
                    onCheckedChange = { isListed ->
                        haptics.toggle(isListed)
                        onLeaderboardVisibilityChanged(isListed)
                    },
                )
            }
        }
    }

    releasingUsername?.let { username ->
        BonchConfirmSheet(
            icon = BonchIcons.VisibilityOff,
            title = stringResource(R.string.privacy_hide_title),
            body = stringResource(R.string.privacy_hide_body, Username.display(username)),
            confirmLabel = stringResource(R.string.privacy_hide_confirm, Username.display(username)),
            isDestructive = true,
            onConfirm = {
                releasingUsername = null
                haptics.toggle(false)
                onProfileVisibilityChanged(false)
            },
            onDismiss = { releasingUsername = null },
        )
    }
}

@Composable
private fun academicSummary(info: AcademicInfo): String {
    val shown = info.publicEntries.map { it.field }
    val total = AcademicField.entries.size
    return when (shown.size) {
        0 -> stringResource(R.string.academic_summary_none)
        total -> stringResource(R.string.academic_summary_all)
        else -> shown.mapIndexed { index, field ->
            val title = stringResource(field.titleRes)
            if (index == 0) title else title.lowercase()
        }.joinToString(", ")
    }
}

@Composable
private fun PrivacySwitchRow(
    icon: ImageVector,
    accent: AccentColors,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    BonchSwitchRow(
        shape = BonchListDefaults.RowShape,
        checked = checked,
        onCheckedChange = onCheckedChange,
    ) {
        BonchRowIcon(icon = icon, container = accent.container, tint = accent.onContainer)
        Spacer(Modifier.width(14.dp))
        BonchRowText(title = title, subtitle = subtitle, titleMaxLines = 1)
    }
}
