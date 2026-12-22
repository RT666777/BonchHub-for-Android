package org.bonchhub.community.core.designsystem.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.ui.LocalCollapsingAppBar
import org.bonchhub.community.core.winter.WinterMood
import org.bonchhub.community.core.winter.WinterScaffold
import org.bonchhub.community.core.winter.winterBarColors

val MaxContentWidth = 640.dp

val LargeAppBarHeight: Dp = TopAppBarDefaults.LargeFlexibleAppBarWithoutSubtitleExpandedHeight

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState? = null,
    mood: WinterMood = WinterMood.QUIET,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val barColors = winterBarColors()

    BoxWithConstraints(modifier = modifier) {
        val titleInset = ((maxWidth - MaxContentWidth) / 2).coerceAtLeast(0.dp)
        val expandedTitleSize = MaterialTheme.typography.headlineSmall.fontSize

        WinterScaffold(
            mood = mood,
            topBar = {
                LargeTopAppBar(
                    title = {
                        val expanded = LocalTextStyle.current.fontSize >= expandedTitleSize
                        Text(
                            text = title,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = if (expanded) Modifier.padding(start = titleInset) else Modifier,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                            )
                        }
                    },
                    actions = actions,
                    expandedHeight = LargeAppBarHeight,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = barColors.resting,
                        scrolledContainerColor = barColors.scrolled,
                    ),
                    scrollBehavior = scrollBehavior,
                )
            },
            snackbarHost = { snackbarHostState?.let { SnackbarHost(it) } },
            floatingActionButton = floatingActionButton,
        ) { padding ->
            CompositionLocalProvider(LocalCollapsingAppBar provides scrollBehavior) {
                content(padding)
            }
        }
    }
}

@Composable
fun CenteredContent(
    modifier: Modifier = Modifier,
    fillHeight: Boolean = true,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.then(if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(modifier = Modifier.widthIn(max = MaxContentWidth)) { content() }
    }
}
