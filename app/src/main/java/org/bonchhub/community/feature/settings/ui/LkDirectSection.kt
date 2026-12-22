package org.bonchhub.community.feature.settings.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.BonchSwitchRow
import org.bonchhub.community.core.designsystem.component.BonchTextField
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.lkdirect.LkAccessState
import org.bonchhub.community.core.lkdirect.LkDirectException
import org.bonchhub.community.core.time.UniversityZone
import java.time.format.DateTimeFormatter

@Composable
fun LkDirectSection(
    state: LkAccessState,
    onPrefersPhoneChanged: (Boolean) -> Unit,
    onOpenPassword: (enableOnSave: Boolean) -> Unit,
) {
    val count = if (state.isServerDegraded && !state.prefersPhone) 3 else 2

    BonchListSection(
        header = stringResource(R.string.lk_direct_section),
        footer = footerText(state),
    ) {
        PreferPhoneRow(
            checked = state.switchOn,
            onCheckedChange = { enabled ->
                if (enabled && (!state.hasCredentials || state.credentialsRejected)) {
                    onOpenPassword(true)
                } else {
                    onPrefersPhoneChanged(enabled)
                }
            },
            shape = BonchListDefaults.animatedRowShape(index = 0, count = count),
        )
        PasswordRow(
            state = state,
            onClick = { onOpenPassword(false) },
            shape = BonchListDefaults.animatedRowShape(index = 1, count = count),
        )
        AnimatedVisibility(
            visible = count == 3,
            enter = fadeIn(BonchMotion.Effects) + expandVertically(BonchMotion.Expand),
            exit = fadeOut(BonchMotion.Effects) + shrinkVertically(BonchMotion.Expand),
        ) {
            DegradedRow(shape = BonchListDefaults.animatedRowShape(index = 2, count = count))
        }
    }
}

@Composable
private fun PreferPhoneRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit, shape: Shape) {
    val accent = LocalAccentPalette.current.teal

    BonchSwitchRow(shape = shape, checked = checked, onCheckedChange = onCheckedChange) {
        BonchRowIcon(icon = BonchIcons.Devices, container = accent.container, tint = accent.onContainer)
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = stringResource(R.string.lk_direct_switch),
            subtitle = stringResource(R.string.lk_direct_switch_subtitle),
        )
    }
}

@Composable
private fun PasswordRow(state: LkAccessState, onClick: () -> Unit, shape: Shape) {
    val accent = LocalAccentPalette.current.indigo

    BonchListRow(shape = shape, onClick = onClick) {
        BonchRowIcon(icon = BonchIcons.Lock, container = accent.container, tint = accent.onContainer)
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = stringResource(R.string.lk_direct_password),
            subtitle = stringResource(
                when {
                    state.credentialsRejected -> R.string.lk_direct_password_rejected
                    state.hasCredentials -> R.string.lk_direct_password_stored
                    else -> R.string.lk_direct_password_missing
                },
            ),
            subtitleColor = if (state.credentialsRejected) {
                MaterialTheme.colorScheme.error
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
private fun DegradedRow(shape: Shape) {
    val accent = LocalAccentPalette.current.orange

    BonchListRow(shape = shape) {
        BonchRowIcon(icon = Icons.Default.Warning, container = accent.container, tint = accent.onContainer)
        Spacer(Modifier.width(14.dp))
        BonchRowText(title = stringResource(R.string.lk_direct_degraded), titleMaxLines = 3)
    }
}

@Composable
private fun footerText(state: LkAccessState): String {
    val base = stringResource(R.string.lk_direct_footer)
    val success = state.lastPhoneSuccess
    val failure = state.lastPhoneFailure
    return when {
        success != null -> stringResource(
            R.string.lk_direct_last_success,
            base,
            ClockFormat.format(success.atZone(UniversityZone)),
        )
        failure != null -> stringResource(R.string.lk_direct_last_failure, base, describeLkFailure(failure))
        else -> base
    }
}

@Composable
fun describeLkFailure(failure: Throwable): String = when (failure) {
    LkDirectException.CredentialsRejected -> stringResource(R.string.lk_direct_error_stored_credentials)
    LkDirectException.NoCredentials -> stringResource(R.string.lk_direct_error_no_credentials)
    LkDirectException.Offline -> stringResource(R.string.lk_direct_error_offline)
    LkDirectException.Blocked -> stringResource(R.string.lk_direct_error_blocked)
    is LkDirectException.Unreachable, LkDirectException.SessionExpired -> stringResource(R.string.lk_direct_error_unreachable)
    is LkDirectException.BadStatus -> stringResource(R.string.lk_direct_error_status, failure.status)
    is LkDirectException.UnexpectedPage, is LkDirectException.Rejected ->
        failure.message ?: stringResource(R.string.lk_direct_error_unknown)
    else -> stringResource(R.string.lk_direct_error_unknown)
}

private val ClockFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun LkPasswordSheet(
    initialLogin: String,
    check: LkPasswordCheck,
    onSubmit: (login: String, password: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var login by rememberSaveable { mutableStateOf(initialLogin) }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val loginFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val canSubmit = !check.isVerifying && login.isNotBlank() && password.isNotEmpty()

    val submit = {
        if (canSubmit) {
            keyboard?.hide()
            onSubmit(login, password)
        }
    }

    LaunchedEffect(Unit) {
        runCatching { if (initialLogin.isBlank()) loginFocus.requestFocus() else passwordFocus.requestFocus() }
    }

    BonchModalSheet(onDismissRequest = onDismiss) {
        BonchSheetColumn(
            title = stringResource(R.string.lk_direct_sheet_title),
            subtitle = stringResource(R.string.lk_direct_sheet_subtitle),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(BonchListDefaults.RowSpacing)) {
                BonchTextField(
                    value = login,
                    onValueChange = { login = it },
                    label = stringResource(R.string.sign_in_login_label),
                    modifier = Modifier
                        .focusRequester(loginFocus)
                        .semantics { contentType = ContentType.Username },
                    shape = BonchListDefaults.rowShape(0, 2),
                    enabled = !check.isVerifying,
                    isError = check.failure == LkDirectException.CredentialsRejected,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { passwordFocus.requestFocus() }),
                )
                BonchTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.sign_in_password_label),
                    modifier = Modifier
                        .focusRequester(passwordFocus)
                        .semantics { contentType = ContentType.Password },
                    shape = BonchListDefaults.rowShape(1, 2),
                    enabled = !check.isVerifying,
                    isError = check.failure == LkDirectException.CredentialsRejected,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) BonchIcons.VisibilityOff else BonchIcons.Visibility,
                                contentDescription = stringResource(
                                    if (passwordVisible) R.string.sign_in_password_hide else R.string.sign_in_password_show,
                                ),
                            )
                        }
                    },
                )
            }

            AnimatedVisibility(
                visible = check.failure != null,
                enter = fadeIn(BonchMotion.Effects) + expandVertically(BonchMotion.Expand),
                exit = fadeOut(BonchMotion.Effects) + shrinkVertically(BonchMotion.Expand),
            ) {
                val failure = check.failure
                BonchListRow(shape = BonchListDefaults.RowShape, modifier = Modifier.padding(top = 12.dp)) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = when (failure) {
                            null -> ""
                            LkDirectException.CredentialsRejected -> stringResource(R.string.lk_direct_error_credentials)
                            else -> describeLkFailure(failure)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            BonchSectionFooter(text = stringResource(R.string.lk_direct_sheet_footer))
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = submit,
                enabled = canSubmit,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .height(52.dp),
            ) {
                if (check.isVerifying) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(stringResource(R.string.lk_direct_sheet_submit), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
