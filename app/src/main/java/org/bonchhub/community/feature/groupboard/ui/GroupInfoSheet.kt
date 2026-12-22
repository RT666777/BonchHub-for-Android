package org.bonchhub.community.feature.groupboard.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchChoiceSection
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.rememberBonchSheetHandle
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.groupboard.domain.GroupBoardLimits
import org.bonchhub.community.feature.groupboard.domain.GroupOverview
import org.bonchhub.community.feature.groupboard.domain.GroupRole
import kotlinx.coroutines.launch

@Composable
fun GroupInfoSheet(
    overview: GroupOverview?,
    pendingSubgroup: Int?,
    onSubgroup: (Int) -> Unit,
    onOpenAssistants: () -> Unit,
    onDismiss: () -> Unit,
) {
    val overview = overview ?: return
    val handle = rememberBonchSheetHandle()
    val scope = rememberCoroutineScope()
    val haptics = LocalHaptics.current
    val resources = LocalContext.current.resources

    BonchModalSheet(onDismissRequest = onDismiss, handle = handle) {
        val members = pluralStringResource(R.plurals.group_board_members, overview.memberCount, overview.memberCount)
        BonchSheetColumn(
            title = stringResource(R.string.group_board_info),
            subtitle = overview.group?.name?.let { stringResource(R.string.group_board_info_subtitle, it, members) } ?: members,
        ) {
            val starosta = overview.starosta
            val assistants = overview.assistants
            val manages = overview.canManageAssistants
            val count = 1 + assistants.size + (if (manages) 1 else 0)
            var index = 0
            BonchListSection(header = stringResource(R.string.group_board_publishers)) {
                if (starosta != null) {
                    PersonRow(
                        name = if (overview.role == GroupRole.STAROSTA) stringResource(R.string.group_board_you_suffix, starosta.name) else starosta.name,
                        avatarName = starosta.name,
                        role = stringResource(R.string.group_board_role_starosta),
                        shape = BonchListDefaults.rowShape(index++, count),
                    )
                } else {
                    BonchListRow(shape = BonchListDefaults.rowShape(index++, count)) {
                        BonchRowText(
                            title = stringResource(R.string.group_board_no_starosta_row),
                            titleColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                assistants.forEach { assistant ->
                    PersonRow(
                        name = assistant.name,
                        avatarName = assistant.name,
                        role = stringResource(R.string.group_board_role_assistant),
                        shape = BonchListDefaults.rowShape(index++, count),
                    )
                }
                if (manages) {
                    val accent = LocalAccentPalette.current.indigo
                    BonchListRow(
                        shape = BonchListDefaults.rowShape(index, count),
                        onClick = {
                            scope.launch {
                                handle.close()
                                onDismiss()
                                onOpenAssistants()
                            }
                        },
                    ) {
                        BonchRowIcon(icon = BonchIcons.PersonAdd, container = accent.container, tint = accent.onContainer)
                        Spacer(Modifier.width(14.dp))
                        BonchRowText(
                            title = stringResource(
                                if (assistants.isEmpty()) R.string.group_board_assistants_add else R.string.group_board_assistants_manage,
                            ),
                            subtitle = stringResource(R.string.group_board_assistants_count, assistants.size, overview.maxAssistants),
                            titleColor = MaterialTheme.colorScheme.primary,
                        )
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            val options = listOf(0) + (1..GroupBoardLimits.MAX_SUBGROUP).toList()
            BonchChoiceSection(
                options = options,
                selected = pendingSubgroup ?: overview.subgroup ?: 0,
                label = { value ->
                    if (value == 0) resources.getString(R.string.group_board_subgroup_none) else resources.getString(R.string.group_board_subgroup_line, value)
                },
                onSelect = { value ->
                    if (value != (pendingSubgroup ?: overview.subgroup ?: 0)) {
                        haptics.tick()
                        onSubgroup(value)
                    }
                },
                header = stringResource(R.string.group_board_subgroup),
            )
            BonchSectionFooter(stringResource(R.string.group_board_subgroup_footer))
        }
    }
}

@Composable
private fun PersonRow(name: String, avatarName: String, role: String, shape: androidx.compose.ui.graphics.Shape) {
    BonchListRow(shape = shape) {
        BonchAvatar(name = avatarName, size = 40.dp)
        Spacer(Modifier.width(14.dp))
        BonchRowText(title = name, subtitle = role)
    }
}
