package org.bonchhub.community.feature.cabinet.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.SectionPage
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.openUrl
import org.bonchhub.community.feature.cabinet.domain.CABINET_URL
import org.bonchhub.community.feature.settings.ui.LkPasswordSheet

@Composable
internal fun <T : Any> CabinetPage(
    title: String,
    icon: ImageVector,
    emptyTitle: String,
    uiState: CabinetUiState<T>,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    isEmpty: (T) -> Boolean,
    snackbarHostState: SnackbarHostState? = null,
    errorAction: @Composable () -> Unit = {},
    passwordViewModel: CabinetPasswordViewModel = hiltViewModel(),
    body: LazyListScope.(T) -> Unit,
) {
    val passwordState by passwordViewModel.uiState.collectAsStateWithLifecycle()
    var editingPassword by rememberSaveable { mutableStateOf(false) }
    val haptics by rememberUpdatedState(LocalHaptics.current)
    val retry by rememberUpdatedState(onRetry)

    LaunchedEffect(passwordViewModel) {
        passwordViewModel.saved.collect {
            haptics.confirm()
            editingPassword = false
            retry()
        }
    }

    SectionPage(
        title = title,
        onBack = onBack,
        content = uiState.content,
        status = uiState.status,
        onRefresh = onRefresh,
        onRetry = onRetry,
        emptyIcon = icon,
        emptyTitle = emptyTitle,
        isEmpty = isEmpty,
        snackbarHostState = snackbarHostState,
        errorAction = {
            errorAction()
            if (passwordState.password.isNeeded) {
                PasswordPrompt(
                    onClick = {
                        passwordViewModel.onSheetOpened()
                        editingPassword = true
                    },
                )
            }
        },
        body = body,
    )

    if (editingPassword) {
        LkPasswordSheet(
            initialLogin = passwordState.password.login,
            check = passwordState.check,
            onSubmit = passwordViewModel::onSubmitted,
            onDismiss = { editingPassword = false },
        )
    }
}

@Composable
private fun PasswordPrompt(onClick: () -> Unit) {
    Column(
        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.cabinet_password_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onClick) { Text(stringResource(R.string.cabinet_password_enter)) }
    }
}

@Composable
internal fun StatusCard(
    icon: ImageVector,
    accent: AccentColors,
    title: String,
    body: String,
    progress: Float? = null,
    showsCabinetButton: Boolean = false,
) {
    val context = LocalContext.current
    BonchListRow(
        shape = BonchListDefaults.RowShape,
        modifier = Modifier.padding(top = 12.dp),
        containerColor = accent.container,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = icon, contentDescription = null, tint = accent.onContainer, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = accent.onContainer)
            }
            if (body.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(text = body, style = MaterialTheme.typography.bodyMedium, color = accent.onContainer)
            }
            if (progress != null) {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = accent.accent,
                    trackColor = accent.onContainer.copy(alpha = 0.15f),
                )
            }
            if (showsCabinetButton) {
                Spacer(Modifier.height(12.dp))
                Button(onClick = { context.openUrl(CABINET_URL) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.cabinet_open))
                }
            }
        }
    }
}
