package org.bonchhub.community.feature.username.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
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
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.BonchTextField
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.ui.copyPlainText
import org.bonchhub.community.feature.username.domain.Username
import org.bonchhub.community.feature.username.domain.UsernameProblem
import org.bonchhub.community.feature.username.domain.UsernameRefusal
import kotlinx.coroutines.launch

@Composable
fun UsernameRoute(
    onBack: () -> Unit,
    viewModel: UsernameViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = LocalHaptics.current

    val networkMessage = stringResource(R.string.username_error_network)
    val unknownMessage = stringResource(R.string.username_error_unknown)
    val removedMessage = stringResource(R.string.username_removed)
    val refusal = rememberRefusalWording()

    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                UsernameEvent.Saved -> {
                    haptics.confirm()
                    onBack()
                }

                UsernameEvent.Removed -> {
                    haptics.confirm()
                    snackbarHostState.showSnackbar(removedMessage)
                }

                is UsernameEvent.Failed -> snackbarHostState.showSnackbar(refusal(event.refusal))
                is UsernameEvent.Broke -> snackbarHostState.showSnackbar(
                    if (event.error == LoadError.NETWORK) networkMessage else unknownMessage,
                )
            }
        }
    }

    UsernameScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onValueChanged = viewModel::onValueChanged,
        onSave = viewModel::onSave,
        onRemove = viewModel::onRemove,
        onMakeProfilePublic = viewModel::onMakeProfilePublic,
        onAcceptPublicProfile = viewModel::onPublicProfileOffered,
        onDismissOffer = viewModel::onOfferDismissed,
        onBack = onBack,
    )
}

@Composable
fun UsernameScreen(
    uiState: UsernameUiState,
    snackbarHostState: SnackbarHostState,
    onValueChanged: (String) -> Unit,
    onSave: () -> Unit,
    onRemove: () -> Unit,
    onMakeProfilePublic: () -> Unit,
    onAcceptPublicProfile: () -> Unit,
    onDismissOffer: () -> Unit,
    onBack: () -> Unit,
) {
    var confirmingRemoval by rememberSaveable { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val copiedMessage = stringResource(R.string.users_copied)

    DetailScaffold(
        title = stringResource(R.string.username_title),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        actions = { SaveAction(uiState = uiState, onSave = onSave) },
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            if (!uiState.hasSettled) {
                Box(Modifier.fillMaxSize())
            } else {
                UsernameForm(
                    uiState = uiState,
                    onValueChanged = onValueChanged,
                    onSave = onSave,
                    onRemove = { confirmingRemoval = true },
                    onMakeProfilePublic = onMakeProfilePublic,
                    onCopyLink = { link ->
                        scope.launch {
                            if (clipboard.copyPlainText(link)) {
                                snackbarHostState.showSnackbar(copiedMessage)
                            }
                        }
                    },
                )
            }
        }
    }

    if (confirmingRemoval) {
        BonchConfirmSheet(
            icon = BonchIcons.AlternateEmail,
            title = stringResource(R.string.username_remove_title),
            body = stringResource(R.string.username_remove_body),
            confirmLabel = stringResource(R.string.username_remove_confirm),
            isDestructive = true,
            onConfirm = {
                confirmingRemoval = false
                onRemove()
            },
            onDismiss = { confirmingRemoval = false },
        )
    }

    if (uiState.offersPublicProfile) {
        BonchConfirmSheet(
            icon = BonchIcons.Visibility,
            title = stringResource(R.string.username_public_offer_title),
            body = stringResource(R.string.username_public_offer_body),
            confirmLabel = stringResource(R.string.username_public_offer_confirm),
            onConfirm = onAcceptPublicProfile,
            onDismiss = onDismissOffer,
        )
    }
}

@Composable
private fun SaveAction(uiState: UsernameUiState, onSave: () -> Unit) {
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
private fun UsernameForm(
    uiState: UsernameUiState,
    onValueChanged: (String) -> Unit,
    onSave: () -> Unit,
    onRemove: () -> Unit,
    onMakeProfilePublic: () -> Unit,
    onCopyLink: (String) -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .collapsingAppBarScroll()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp)
            .padding(bottom = 32.dp),
    ) {
        if (uiState.isProfilePublic == false) {
            PrivateProfileSection(
                isOpening = uiState.isOpeningProfile,
                enabled = !uiState.isBusy,
                onMakeProfilePublic = onMakeProfilePublic,
            )
        }

        BonchSectionHeader(stringResource(R.string.username_title))
        BonchTextField(
            value = uiState.value,
            onValueChange = onValueChanged,
            label = stringResource(R.string.username_field_label),
            enabled = !uiState.isBusy,
            isError = uiState.check is UsernameCheck.Invalid || uiState.check is UsernameCheck.Taken,
            prefix = { Text("@", color = MaterialTheme.colorScheme.onSurfaceVariant) },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Ascii,
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = {
                keyboard?.hide()
                onSave()
            }),
        )

        StatusLine(uiState.check)

        BonchSectionFooter(
            stringResource(R.string.username_rules, Username.MIN_LENGTH, Username.MAX_LENGTH),
        )

        uiState.link?.let { link ->
            BonchSectionHeader(stringResource(R.string.username_link_header))
            BonchListRow(
                shape = BonchListDefaults.RowShape,
                onClick = { onCopyLink(link) },
            ) {
                BonchRowText(title = link, titleMaxLines = 2)
            }
            BonchSectionFooter(stringResource(R.string.username_link_footer))
        }

        if (uiState.current != null) {
            BonchListSection(modifier = Modifier.padding(top = 8.dp)) {
                BonchListRow(
                    shape = BonchListDefaults.RowShape,
                    onClick = onRemove.takeIf { !uiState.isBusy },
                ) {
                    BonchRowText(
                        title = stringResource(R.string.username_remove_title),
                        titleColor = MaterialTheme.colorScheme.error,
                        titleMaxLines = 1,
                    )
                    if (uiState.isRemoving) {
                        Spacer(Modifier.width(8.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                }
            }
            BonchSectionFooter(stringResource(R.string.username_remove_footer))
        }
    }
}

@Composable
private fun PrivateProfileSection(
    isOpening: Boolean,
    enabled: Boolean,
    onMakeProfilePublic: () -> Unit,
) {
    val accent = LocalAccentPalette.current.orange

    BonchListSection(
        modifier = Modifier.padding(bottom = 8.dp),
        footer = stringResource(R.string.username_private_footer),
    ) {
        BonchListRow(shape = BonchListDefaults.rowShape(index = 0, count = 2)) {
            BonchRowIcon(
                icon = BonchIcons.VisibilityOff,
                container = accent.container,
                tint = accent.onContainer,
            )
            Spacer(Modifier.width(14.dp))
            BonchRowText(
                title = stringResource(R.string.username_private_title),
                subtitle = stringResource(R.string.username_private_body),
                titleMaxLines = 1,
            )
        }
        BonchListRow(
            shape = BonchListDefaults.rowShape(index = 1, count = 2),
            onClick = onMakeProfilePublic.takeIf { enabled },
        ) {
            BonchRowText(
                title = stringResource(R.string.username_make_public),
                titleColor = MaterialTheme.colorScheme.primary,
                titleMaxLines = 1,
            )
            if (isOpening) {
                Spacer(Modifier.width(8.dp))
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            }
        }
    }
}

@Composable
private fun StatusLine(check: UsernameCheck) {
    AnimatedContent(
        targetState = check,
        transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
        label = "username-check",
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    ) { state ->
        val (text, color) = when (state) {
            UsernameCheck.Idle -> null to Color.Unspecified
            UsernameCheck.Checking ->
                stringResource(R.string.username_checking) to MaterialTheme.colorScheme.onSurfaceVariant

            is UsernameCheck.Available ->
                stringResource(R.string.username_available, Username.display(state.username)) to
                    MaterialTheme.colorScheme.primary

            is UsernameCheck.Taken ->
                stringResource(R.string.username_taken, Username.display(state.username)) to
                    MaterialTheme.colorScheme.error

            UsernameCheck.Own ->
                stringResource(R.string.username_own) to MaterialTheme.colorScheme.onSurfaceVariant

            is UsernameCheck.Invalid ->
                (state.message ?: stringResource(state.problem.messageRes())) to
                    MaterialTheme.colorScheme.error
        }

        Row(modifier = Modifier.height(20.dp)) {
            if (text != null) {
                Text(text = text, style = MaterialTheme.typography.bodySmall, color = color)
            }
        }
    }
}

private fun UsernameProblem?.messageRes(): Int = when (this) {
    UsernameProblem.TOO_SHORT -> R.string.username_problem_short
    UsernameProblem.TOO_LONG -> R.string.username_problem_long
    UsernameProblem.STARTS_WITH_DIGIT -> R.string.username_problem_digit
    UsernameProblem.STARTS_WITH_UNDERSCORE -> R.string.username_problem_leading_underscore
    UsernameProblem.ENDS_WITH_UNDERSCORE -> R.string.username_problem_trailing_underscore
    UsernameProblem.INVALID_CHARACTERS, null -> R.string.username_problem_characters
}

@Composable
private fun rememberRefusalWording(): (UsernameRefusal) -> String {
    val resources = LocalResources.current
    return remember(resources) {
        { refusal ->
            when (refusal) {
                UsernameRefusal.Taken -> resources.getString(R.string.username_taken_plain)
                is UsernameRefusal.InvalidFormat ->
                    refusal.message ?: resources.getString(R.string.username_error_unknown)

                UsernameRefusal.NotFound -> resources.getString(R.string.username_error_not_found)
                UsernameRefusal.ProfilePrivate ->
                    resources.getString(R.string.username_private_body)
                is UsernameRefusal.Refused -> refusal.message
                UsernameRefusal.Unavailable -> resources.getString(R.string.username_error_unknown)
            }
        }
    }
}
