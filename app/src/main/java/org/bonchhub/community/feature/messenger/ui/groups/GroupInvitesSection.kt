package org.bonchhub.community.feature.messenger.ui.groups

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchChoiceSection
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.rememberBonchSheetHandle
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.messenger.data.GroupInvitePolicy
import org.bonchhub.community.feature.messenger.data.GroupInvitesSetting
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class GroupInvitesViewModel @Inject constructor(
    private val setting: GroupInvitesSetting,
) : ViewModel() {
    val policy: StateFlow<GroupInvitePolicy?> = setting.policy
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun onSelect(policy: GroupInvitePolicy) {
        viewModelScope.launch { setting.set(policy) }
    }
}

fun LazyListScope.groupInvitesSection(
    policy: GroupInvitePolicy?,
    onSelect: (GroupInvitePolicy) -> Unit,
) {
    item(key = "group-invites") {
        val accents = LocalAccentPalette.current
        var choosing by rememberSaveable { mutableStateOf(false) }
        BonchListSection(
            header = stringResource(R.string.group_invites_header),
            footer = stringResource(R.string.group_invites_footer),
        ) {
            BonchListRow(
                shape = BonchListDefaults.RowShape,
                onClick = { choosing = true }.takeIf { policy != null },
            ) {
                BonchRowIcon(icon = BonchIcons.GroupAdd, container = accents.teal.container, tint = accents.teal.onContainer)
                Spacer(Modifier.width(14.dp))
                BonchRowText(
                    title = stringResource(R.string.group_invites_title),
                    subtitle = policy?.let { policyLabel(it) },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (choosing && policy != null) {
            PolicySheet(selected = policy, onSelect = onSelect, onDismiss = { choosing = false })
        }
    }
}

@Composable
private fun PolicySheet(
    selected: GroupInvitePolicy,
    onSelect: (GroupInvitePolicy) -> Unit,
    onDismiss: () -> Unit,
) {
    val handle = rememberBonchSheetHandle()
    val scope = rememberCoroutineScope()
    val haptics = LocalHaptics.current
    BonchModalSheet(onDismissRequest = onDismiss, handle = handle) {
        BonchSheetColumn(title = stringResource(R.string.group_invites_title)) {
            BonchChoiceSection(
                options = GroupInvitePolicy.entries,
                selected = selected,
                label = { policyLabel(it) },
                onSelect = { policy ->
                    haptics.tick()
                    onSelect(policy)
                    scope.launch {
                        handle.close()
                        onDismiss()
                    }
                },
            )
        }
    }
}

@Composable
private fun policyLabel(policy: GroupInvitePolicy): String = stringResource(
    when (policy) {
        GroupInvitePolicy.EVERYONE -> R.string.group_invites_everyone
        GroupInvitePolicy.FRIENDS -> R.string.group_invites_friends
        GroupInvitePolicy.NOBODY -> R.string.group_invites_nobody
    },
)
