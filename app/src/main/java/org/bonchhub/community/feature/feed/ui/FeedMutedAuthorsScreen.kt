package org.bonchhub.community.feature.feed.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.ErrorState
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.ui.toLoadError
import org.bonchhub.community.feature.feed.domain.FeedMutedAuthor
import org.bonchhub.community.feature.wall.ui.components.wallErrorMessage

@Composable
fun FeedMutedAuthorsRoute(
    onBack: () -> Unit,
    viewModel: FeedMutedAuthorsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.failures.collect { snackbarHostState.showSnackbar(wallErrorMessage(it, context)) }
    }
    FeedMutedAuthorsScreen(
        uiState = uiState,
        onBack = onBack,
        onRetry = viewModel::load,
        onUnmute = viewModel::unmute,
        snackbarHostState = snackbarHostState,
    )
}

@Composable
fun FeedMutedAuthorsScreen(
    uiState: FeedMutedAuthorsUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onUnmute: (FeedMutedAuthor) -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    DetailScaffold(
        title = stringResource(R.string.feed_muted_authors),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            when {
                uiState.authors == null && uiState.failure != null -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { ErrorState(error = uiState.failure.toLoadError(), onRetry = onRetry) }
                uiState.authors == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                uiState.authors.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    MessageState(
                        icon = BonchIcons.Visibility,
                        title = stringResource(R.string.feed_muted_empty),
                        body = stringResource(R.string.feed_muted_empty_body),
                    )
                }
                else -> LazyColumn(
                    modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(uiState.authors, key = FeedMutedAuthor::userId) { author ->
                        BonchListRow(shape = org.bonchhub.community.core.designsystem.component.BonchListDefaults.RowShape) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BonchAvatar(name = author.name, photoUrl = author.avatarUrl, size = 40.dp)
                                Spacer(Modifier.width(12.dp))
                                BonchRowText(title = author.name, subtitle = author.username?.let { "@$it" })
                                Spacer(Modifier.width(12.dp))
                                FilledTonalButton(
                                    onClick = { onUnmute(author) },
                                    enabled = author.userId !in uiState.busy,
                                    colors = ButtonDefaults.filledTonalButtonColors(),
                                ) {
                                    Text(stringResource(R.string.feed_action_unmute))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
