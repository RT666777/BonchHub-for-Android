package org.bonchhub.community.feature.profile.ui.edit

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.feature.profile.ui.components.PhotoChooser
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.BonchTextField
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.feature.profile.domain.ProfileLimits
import org.bonchhub.community.feature.profile.domain.ProfileProblem
import org.bonchhub.community.feature.username.domain.Username

private val AvatarSize = 112.dp

private val BadgeSize = 36.dp
private val BadgeGlyphSize = 20.dp

private val BadgeRing = 3.dp

private val BadgeTouchInset = 6.dp

@Composable
fun EditProfileRoute(
    onBack: () -> Unit,
    onOpenUsername: () -> Unit,
    viewModel: EditProfileViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = LocalHaptics.current

    val networkMessage = stringResource(R.string.profile_edit_error_network)
    val unknownMessage = stringResource(R.string.profile_edit_error_unknown)
    val avatarMessage = stringResource(R.string.profile_edit_error_avatar)
    val avatarDeleteMessage = stringResource(R.string.profile_edit_error_avatar_delete)
    val unreadableMessage = stringResource(R.string.profile_edit_error_unreadable)

    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                EditProfileEvent.Saved -> {
                    haptics.confirm()
                    onBack()
                }

                is EditProfileEvent.SaveFailed -> snackbarHostState.showSnackbar(
                    if (event.error == LoadError.NETWORK) networkMessage else unknownMessage,
                )

                is EditProfileEvent.AvatarFailed -> snackbarHostState.showSnackbar(
                    if (event.error == LoadError.NETWORK) networkMessage else avatarMessage,
                )

                is EditProfileEvent.AvatarDeleteFailed -> snackbarHostState.showSnackbar(
                    if (event.error == LoadError.NETWORK) networkMessage else avatarDeleteMessage,
                )

                EditProfileEvent.AvatarUnreadable ->
                    snackbarHostState.showSnackbar(unreadableMessage)
            }
        }
    }

    EditProfileScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onFirstNameChanged = viewModel::onFirstNameChanged,
        onLastNameChanged = viewModel::onLastNameChanged,
        onStatusChanged = viewModel::onStatusChanged,
        onAboutChanged = viewModel::onAboutChanged,
        onAvatarPicked = viewModel::onAvatarPicked,
        onDeleteAvatar = viewModel::onDeleteAvatar,
        onSave = viewModel::onSave,
        onOpenUsername = onOpenUsername,
        onBack = onBack,
    )
}

@Composable
fun EditProfileScreen(
    uiState: EditProfileUiState,
    snackbarHostState: SnackbarHostState,
    onFirstNameChanged: (String) -> Unit,
    onLastNameChanged: (String) -> Unit,
    onStatusChanged: (String) -> Unit,
    onAboutChanged: (String) -> Unit,
    onAvatarPicked: (Uri) -> Unit,
    onDeleteAvatar: () -> Unit,
    onSave: () -> Unit,
    onOpenUsername: () -> Unit,
    onBack: () -> Unit,
) {
    var confirmingDiscard by rememberSaveable { mutableStateOf(false) }
    val leave: () -> Unit = { if (uiState.hasChanges) confirmingDiscard = true else onBack() }

    BackHandler(enabled = uiState.hasChanges) { confirmingDiscard = true }

    DetailScaffold(
        title = stringResource(R.string.profile_edit_title),
        onBack = leave,
        snackbarHostState = snackbarHostState,
        actions = { SaveAction(uiState = uiState, onSave = onSave) },
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            if (!uiState.hasSettled) {
                Box(Modifier.fillMaxSize())
            } else {
                EditProfileForm(
                    uiState = uiState,
                    onFirstNameChanged = onFirstNameChanged,
                    onLastNameChanged = onLastNameChanged,
                    onStatusChanged = onStatusChanged,
                    onAboutChanged = onAboutChanged,
                    onAvatarPicked = onAvatarPicked,
                    onDeleteAvatar = onDeleteAvatar,
                    onOpenUsername = onOpenUsername,
                )
            }
        }
    }

    if (confirmingDiscard) {
        BonchConfirmSheet(
            icon = Icons.Default.Close,
            title = stringResource(R.string.profile_edit_discard_title),
            body = stringResource(R.string.profile_edit_discard_body),
            confirmLabel = stringResource(R.string.profile_edit_discard_confirm),
            isDestructive = true,
            onConfirm = {
                confirmingDiscard = false
                onBack()
            },
            onDismiss = { confirmingDiscard = false },
        )
    }
}

@Composable
private fun SaveAction(uiState: EditProfileUiState, onSave: () -> Unit) {
    if (!uiState.hasSettled) return
    val keyboard = LocalSoftwareKeyboardController.current

    if (uiState.isSaving) {
        Box(
            modifier = Modifier.minimumInteractiveComponentSize().padding(end = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        }
    } else {
        TextButton(
            onClick = {
                keyboard?.hide()
                onSave()
            },
            enabled = uiState.canSave,
        ) {
            Text(stringResource(R.string.profile_edit_save))
        }
    }
}

@Composable
private fun EditProfileForm(
    uiState: EditProfileUiState,
    onFirstNameChanged: (String) -> Unit,
    onLastNameChanged: (String) -> Unit,
    onStatusChanged: (String) -> Unit,
    onAboutChanged: (String) -> Unit,
    onAvatarPicked: (Uri) -> Unit,
    onDeleteAvatar: () -> Unit,
    onOpenUsername: () -> Unit,
) {
    val draft = uiState.draft
    val enabled = !uiState.isSaving

    val problem = uiState.problem?.takeIf { uiState.hasChanges }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .collapsingAppBarScroll()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp)
            .padding(bottom = 32.dp),
    ) {
        AvatarPicker(
            name = uiState.displayName,
            avatarUrl = uiState.avatarUrl,
            isUploading = uiState.isUploadingAvatar,
            isDeleting = uiState.isDeletingAvatar,
            onPicked = onAvatarPicked,
            onDelete = onDeleteAvatar,
        )

        BonchSectionHeader(stringResource(R.string.profile_edit_section_name))
        BonchTextField(
            value = draft.firstName,
            onValueChange = { onFirstNameChanged(it.clampedTo(ProfileLimits.MAX_NAME_LENGTH)) },
            label = stringResource(R.string.profile_edit_first_name),
            enabled = enabled,
            isError = problem == ProfileProblem.NAME_MISSING,
            shape = BonchListDefaults.rowShape(index = 0, count = 2),
            keyboardOptions = NameKeyboard,
        )
        Spacer(Modifier.height(BonchListDefaults.RowSpacing))
        BonchTextField(
            value = draft.lastName,
            onValueChange = { onLastNameChanged(it.clampedTo(ProfileLimits.MAX_NAME_LENGTH)) },
            label = stringResource(R.string.profile_edit_last_name),
            enabled = enabled,
            isError = problem == ProfileProblem.SURNAME_MISSING,
            shape = BonchListDefaults.rowShape(index = 1, count = 2),
            keyboardOptions = NameKeyboard,
        )
        FooterOrError(
            footer = stringResource(R.string.profile_edit_name_footer),
            problem = problem?.takeIf { it.isAboutTheName },
        )

        BonchSectionHeader(stringResource(R.string.username_title))
        UsernameLink(
            username = uiState.username,
            enabled = enabled,
            onClick = onOpenUsername,
        )
        BonchSectionFooter(stringResource(R.string.profile_edit_username_footer))

        BonchSectionHeader(stringResource(R.string.profile_edit_section_status))
        BonchTextField(
            value = draft.status,
            onValueChange = { onStatusChanged(it.clampedTo(ProfileLimits.MAX_STATUS_LENGTH)) },
            label = stringResource(R.string.profile_edit_status),
            enabled = enabled,
            trailingIcon = { FieldCounter(draft.status.length, ProfileLimits.MAX_STATUS_LENGTH) },
        )
        BonchSectionFooter(stringResource(R.string.profile_edit_status_footer))

        BonchSectionHeader(stringResource(R.string.profile_edit_section_about))
        BonchTextField(
            value = draft.about,
            onValueChange = { onAboutChanged(it.clampedTo(ProfileLimits.MAX_ABOUT_LENGTH)) },
            label = stringResource(R.string.profile_edit_about),
            singleLine = false,
            enabled = enabled,
            modifier = Modifier.heightIn(min = 120.dp),
        )
        Text(
            text = stringResource(
                R.string.profile_edit_counter,
                draft.about.length,
                ProfileLimits.MAX_ABOUT_LENGTH,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, end = 4.dp),
        )
        FooterOrError(
            footer = stringResource(R.string.profile_edit_about_footer),
            problem = problem?.takeIf { !it.isAboutTheName },
        )
    }
}

@Composable
private fun UsernameLink(username: String?, enabled: Boolean, onClick: () -> Unit) {
    BonchListRow(
        shape = BonchListDefaults.RowShape,
        onClick = onClick.takeIf { enabled },
        modifier = Modifier.heightIn(min = 60.dp),
    ) {
        BonchRowText(
            title = username?.let(Username::display) ?: stringResource(R.string.username_none),
            titleColor = if (username != null) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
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

@Composable
private fun FooterOrError(footer: String, problem: ProfileProblem?) {
    if (problem == null) {
        BonchSectionFooter(footer)
    } else {
        Text(
            text = stringResource(problem.hintRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        )
    }
}

@Composable
private fun AvatarPicker(
    name: String,
    avatarUrl: String?,
    isUploading: Boolean,
    isDeleting: Boolean,
    onPicked: (Uri) -> Unit,
    onDelete: () -> Unit,
) {
    val isBusy = isUploading || isDeleting
    val label = stringResource(R.string.profile_edit_change_photo)

    PhotoChooser(hasPhoto = avatarUrl != null, onPicked = onPicked, onDelete = onDelete) { openPicker ->
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = !isBusy, onClickLabel = label, onClick = openPicker),
                ) {
                    BonchAvatar(name = name, size = AvatarSize, photoUrl = avatarUrl)

                    if (isBusy) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.surface,
                                strokeWidth = 3.dp,
                            )
                        }
                    }
                }

                CameraBadge(label = label, enabled = !isBusy, onClick = openPicker)
            }

            TextButton(onClick = openPicker, enabled = !isBusy) {
                Text(
                    text = when {
                        isUploading -> stringResource(R.string.profile_edit_uploading_photo)
                        isDeleting -> stringResource(R.string.profile_edit_deleting_photo)
                        else -> label
                    },
                )
            }
        }
    }
}

@Composable
private fun CameraBadge(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .offset(x = BadgeTouchInset, y = BadgeTouchInset)
            .size(BadgeSize)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .padding(BadgeRing)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(enabled = enabled, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = BonchIcons.PhotoCamera,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(BadgeGlyphSize),
        )
    }
}

@Composable
private fun FieldCounter(length: Int, limit: Int) {
    Text(
        text = stringResource(R.string.profile_edit_counter, length, limit),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(end = 4.dp),
    )
}

private fun String.clampedTo(limit: Int): String = if (length <= limit) this else take(limit)

private val NameKeyboard = KeyboardOptions(
    capitalization = KeyboardCapitalization.Words,
    autoCorrectEnabled = false,
    imeAction = ImeAction.Next,
)

private val ProfileProblem.isAboutTheName: Boolean
    get() = this != ProfileProblem.TEXT_TOO_LONG

private val ProfileProblem.hintRes: Int
    get() = when (this) {
        ProfileProblem.NAME_MISSING -> R.string.profile_edit_hint_name_missing
        ProfileProblem.SURNAME_MISSING -> R.string.profile_edit_hint_surname_missing
        ProfileProblem.NAME_TOO_LONG -> R.string.profile_edit_hint_name_too_long
        ProfileProblem.TEXT_TOO_LONG -> R.string.profile_edit_hint_text_too_long
    }
