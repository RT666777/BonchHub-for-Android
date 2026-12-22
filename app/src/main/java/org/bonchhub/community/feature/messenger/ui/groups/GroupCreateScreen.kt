package org.bonchhub.community.feature.messenger.ui.groups

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchTextField
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.bonchListSection
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.feature.messenger.domain.GroupCandidate
import org.bonchhub.community.feature.messenger.domain.GroupPhoto
import org.bonchhub.community.feature.messenger.domain.GroupTitleRule

@Composable
fun GroupCreateRoute(
    onBack: () -> Unit,
    onCreated: (Long) -> Unit,
    viewModel: GroupCreateViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val picker by viewModel.picker.state.collectAsStateWithLifecycle()
    var confirmingLeave by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(viewModel) { viewModel.created.collect(onCreated) }

    val leave: () -> Unit = {
        when {
            uiState.step == GroupCreateStep.DETAILS -> viewModel.onBackToMembers()
            uiState.hasDraft(picker.selected.size) -> confirmingLeave = true
            else -> onBack()
        }
    }
    BackHandler(enabled = !uiState.isCreating, onBack = leave)

    DetailScaffold(
        title = stringResource(R.string.group_new),
        onBack = leave,
        floatingActionButton = {
            when (uiState.step) {
                GroupCreateStep.MEMBERS -> ExtendedFloatingActionButton(
                    onClick = viewModel::onNext,
                    icon = { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null) },
                    text = {
                        Text(
                            if (picker.selected.isEmpty()) {
                                stringResource(R.string.group_create_next)
                            } else {
                                stringResource(R.string.group_create_next_count, picker.selected.size)
                            },
                        )
                    },
                )
                GroupCreateStep.DETAILS -> ExtendedFloatingActionButton(
                    onClick = { if (uiState.canCreate) viewModel.onCreate() },
                    expanded = true,
                    containerColor = if (uiState.canCreate || uiState.isCreating) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    contentColor = if (uiState.canCreate || uiState.isCreating) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    icon = {
                        if (uiState.isCreating) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Check, contentDescription = null)
                        }
                    },
                    text = { Text(stringResource(R.string.group_create_create)) },
                    modifier = Modifier.imePadding(),
                )
            }
        },
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            AnimatedContent(
                targetState = uiState.step,
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    (slideInHorizontally(BonchMotion.Slide) { width -> if (forward) width / 5 else -width / 5 } +
                        fadeIn(BonchMotion.Effects)) togetherWith
                        (slideOutHorizontally(BonchMotion.Slide) { width -> if (forward) -width / 5 else width / 5 } +
                            fadeOut(BonchMotion.Effects))
                },
                label = "group-create-step",
            ) { step ->
                when (step) {
                    GroupCreateStep.MEMBERS -> MemberPickerList(
                        state = picker,
                        onQueryChanged = viewModel.picker::onQueryChanged,
                        onToggle = viewModel.picker::toggle,
                    )
                    GroupCreateStep.DETAILS -> GroupDetailsStep(
                        uiState = uiState,
                        selected = picker.selected,
                        onTitleChanged = viewModel::onTitleChanged,
                        onPhotoPicked = viewModel::onPhotoPicked,
                        onRemovePhoto = viewModel::onRemovePhoto,
                        onRemoveMember = viewModel.picker::toggle,
                        onDone = viewModel::onCreate,
                    )
                }
            }
        }
    }

    if (confirmingLeave) {
        BonchConfirmSheet(
            icon = BonchIcons.Group,
            title = stringResource(R.string.group_create_leave_title),
            body = stringResource(R.string.group_create_leave_body),
            confirmLabel = stringResource(R.string.group_create_leave_confirm),
            isDestructive = true,
            onConfirm = {
                confirmingLeave = false
                onBack()
            },
            onDismiss = { confirmingLeave = false },
        )
    }

    uiState.failure?.let { failure ->
        GroupFailureSheet(
            failure = failure,
            onDismiss = viewModel::onDismissFailure,
            name = picker::nameOf,
            onRemoveUnavailable = viewModel.picker::deselect,
            onRetry = viewModel::onCreate,
        )
    }
    if (uiState.photoUnreadable) {
        BonchConfirmSheet(
            icon = BonchIcons.Image,
            title = stringResource(R.string.group_error_avatar),
            body = stringResource(R.string.group_photo_unreadable),
            confirmLabel = stringResource(R.string.group_error_ok),
            onConfirm = viewModel::onDismissPhotoUnreadable,
            onDismiss = viewModel::onDismissPhotoUnreadable,
        )
    }
}

@Composable
private fun GroupDetailsStep(
    uiState: GroupCreateUiState,
    selected: List<GroupCandidate>,
    onTitleChanged: (String) -> Unit,
    onPhotoPicked: (Uri) -> Unit,
    onRemovePhoto: () -> Unit,
    onRemoveMember: (GroupCandidate) -> Unit,
    onDone: () -> Unit,
) {
    val focus = androidx.compose.runtime.remember { FocusRequester() }
    LaunchedEffect(Unit) { if (uiState.title.isEmpty()) runCatching { focus.requestFocus() } }
    val count = selected.size + 1
    val membersHeader = pluralStringResource(R.plurals.group_members_count, count, count)

    LazyColumn(
        modifier = Modifier.collapsingAppBarScroll().fillMaxSize().imePadding(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 120.dp),
    ) {
        item(key = "identity") {
            GroupIdentityEditor(
                title = uiState.title,
                onTitleChanged = onTitleChanged,
                draft = uiState.photo,
                current = null,
                isPreparingPhoto = uiState.isPreparingPhoto,
                onPhotoPicked = onPhotoPicked,
                onRemovePhoto = onRemovePhoto.takeIf { uiState.photo != null },
                enabled = !uiState.isCreating,
                footer = stringResource(R.string.group_create_footer),
                titleModifier = Modifier.focusRequester(focus),
                onDone = onDone,
            )
        }

        if (selected.isEmpty()) {
            item(key = "only-you") {
                BonchListSection(header = membersHeader) {
                    BonchListRow(shape = BonchListDefaults.RowShape) {
                        BonchRowText(title = stringResource(R.string.group_create_only_you))
                    }
                }
            }
        } else {
            bonchListSection(
                items = selected,
                sectionKey = "members",
                key = { it.userId },
                header = membersHeader,
            ) { person, shape ->
                BonchListRow(shape = shape, contentPadding = PaddingValues(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)) {
                    BonchAvatar(name = person.name, size = 40.dp, photoUrl = person.avatarUrl)
                    Spacer(Modifier.width(14.dp))
                    BonchRowText(
                        title = person.name,
                        subtitle = person.subtitle,
                        titleMaxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { onRemoveMember(person) }, enabled = !uiState.isCreating) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.member_picker_selected_remove, person.name),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GroupIdentityEditor(
    title: String,
    onTitleChanged: (String) -> Unit,
    draft: ByteArray?,
    current: GroupPhoto?,
    isPreparingPhoto: Boolean,
    onPhotoPicked: (Uri) -> Unit,
    onRemovePhoto: (() -> Unit)?,
    enabled: Boolean,
    footer: String?,
    modifier: Modifier = Modifier,
    titleModifier: Modifier = Modifier,
    onDone: () -> Unit = {},
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            GroupPhotoPicker(
                draft = draft,
                current = current,
                title = title.ifBlank { "?" },
                size = 96.dp,
                isPreparing = isPreparingPhoto,
                onPicked = onPhotoPicked,
                enabled = enabled,
            )
            if (onRemovePhoto != null) {
                TextButton(onClick = onRemovePhoto, enabled = enabled) {
                    Text(stringResource(R.string.group_photo_remove), color = MaterialTheme.colorScheme.error)
                }
            } else {
                Text(
                    text = stringResource(R.string.group_photo_tap_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        }
        BonchListSection(header = stringResource(R.string.group_edit_name_header), footer = footer) {
            val length = GroupTitleRule.serverLength(title)
            BonchTextField(
                value = title,
                onValueChange = onTitleChanged,
                label = stringResource(R.string.group_create_title_hint),
                enabled = enabled,
                modifier = titleModifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
                trailingIcon = if (length > GroupTitleRule.MAX_LENGTH - TITLE_COUNTER_FROM) {
                    {
                        Text(
                            text = stringResource(R.string.group_title_counter, length, GroupTitleRule.MAX_LENGTH),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 12.dp),
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}

private const val TITLE_COUNTER_FROM = 20
