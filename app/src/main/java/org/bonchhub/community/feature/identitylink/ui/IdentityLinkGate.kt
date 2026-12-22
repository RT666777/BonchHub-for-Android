package org.bonchhub.community.feature.identitylink.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun IdentityLinkGate(
    code: String?,
    onCodeHandled: () -> Unit,
    viewModel: IdentityLinkViewModel = hiltViewModel(),
) {
    LaunchedEffect(code) {
        if (code == null) return@LaunchedEffect
        viewModel.onPrompt(code)
        onCodeHandled()
    }

    val prompt by viewModel.prompt.collectAsStateWithLifecycle()
    val state = prompt ?: return

    IdentityLinkSheet(
        state = state,
        onApprove = viewModel::onApprove,
        onRetry = viewModel::onRetry,
        onDismiss = viewModel::onDismiss,
    )
}
