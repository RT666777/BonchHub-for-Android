package org.bonchhub.community.feature.profile.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.MessageState

@Composable
fun ProfilePendingRoute(entry: ProfileEntry, onBack: () -> Unit) {
    DetailScaffold(title = stringResource(entry.titleRes), onBack = onBack) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            Box(
                modifier = Modifier.fillMaxSize().padding(bottom = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                MessageState(
                    icon = entry.icon(),
                    title = stringResource(R.string.profile_pending_title),
                    body = entry.pendingBodyRes?.let { stringResource(it) },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
