package org.bonchhub.community.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.winter.WinterMood
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T : Any> SectionPage(
    title: String,
    onBack: () -> Unit,
    content: T?,
    status: LoadStatus,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    emptyIcon: ImageVector,
    emptyTitle: String,
    modifier: Modifier = Modifier,
    emptyBody: String? = null,
    isEmpty: (T) -> Boolean = { false },
    snackbarHostState: SnackbarHostState? = null,
    mood: WinterMood = WinterMood.QUIET,
    actions: @Composable RowScope.() -> Unit = {},
    errorAction: @Composable (() -> Unit)? = null,
    skeleton: @Composable () -> Unit = { SectionSkeleton() },
    body: LazyListScope.(T) -> Unit,
) {
    DetailScaffold(
        title = title,
        onBack = onBack,
        modifier = modifier,
        snackbarHostState = snackbarHostState,
        mood = mood,
        actions = actions,
    ) { padding ->
        val listState = rememberLazyListState()
        ScrollToTopHandler(listState)

        val settled = rememberSettled(key = content != null)
        val phase = when {
            content != null && !isEmpty(content) -> SectionPhase.CONTENT
            content != null -> SectionPhase.EMPTY
            status.isLoading -> SectionPhase.SKELETON
            status.hasFailed -> SectionPhase.ERROR
            !settled -> SectionPhase.PENDING
            else -> SectionPhase.EMPTY
        }

        val haptics = LocalHaptics.current

        PullToRefreshBox(
            isRefreshing = status.isRefreshing,
            onRefresh = {
                haptics.threshold()
                onRefresh()
            },
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            CenteredContent {
                AnimatedContent(
                    targetState = phase,
                    transitionSpec = {
                        fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects)
                    },
                    label = "section-phase",
                ) { current ->
                    when (current) {
                        SectionPhase.CONTENT -> LazyColumn(
                            state = listState,
                            modifier = Modifier.imePadding().collapsingAppBarScroll().fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 12.dp,
                                end = 12.dp,
                                bottom = 32.dp,
                            ),
                        ) {
                            if (status.hasFailed) {
                                item(key = "stale") {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        StaleBanner()
                                        errorAction?.invoke()
                                    }
                                }
                            }
                            content?.let { body(it) }
                        }

                        SectionPhase.SKELETON -> skeleton()

                        SectionPhase.ERROR -> FullPage {
                            status.error?.let { ErrorState(error = it, onRetry = onRetry, extraAction = errorAction) }
                        }

                        SectionPhase.EMPTY -> FullPage {
                            MessageState(
                                icon = emptyIcon,
                                title = emptyTitle,
                                body = emptyBody,
                            )
                        }

                        SectionPhase.PENDING -> Box(Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

private enum class SectionPhase { PENDING, SKELETON, CONTENT, EMPTY, ERROR }

@Composable
fun rememberSettled(key: Any? = Unit, delayMillis: Long = SettleDelayMillis): Boolean {
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(key, delayMillis) {
        settled = false
        delay(delayMillis)
        settled = true
    }
    return settled
}

const val SettleDelayMillis = 120L

@Composable
private fun FullPage(content: @Composable () -> Unit) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) { content() }
        }
    }
}

@Composable
fun StaleBanner(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.state_stale_banner),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun SectionSkeleton(rows: Int = 6, showsAvatar: Boolean = false) {
    val alpha = rememberSkeletonAlpha()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(BonchListDefaults.RowSpacing),
    ) {
        repeat(rows) { index ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (showsAvatar) 76.dp else 72.dp)
                    .clip(BonchListDefaults.rowShape(index, rows))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showsAvatar) {
                    Box(
                        modifier = Modifier
                            .size(SkeletonAvatarSize)
                            .clip(RoundedCornerShape(percent = 50))
                            .alpha(alpha)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)),
                    )
                    Spacer(Modifier.width(14.dp))
                }
                Column {
                    SkeletonBlock(width = 180.dp, height = 16.dp, alpha = alpha)
                    Spacer(Modifier.height(10.dp))
                    SkeletonBlock(width = 110.dp, height = 12.dp, alpha = alpha)
                }
            }
        }
    }
}

private val SkeletonAvatarSize = 48.dp
