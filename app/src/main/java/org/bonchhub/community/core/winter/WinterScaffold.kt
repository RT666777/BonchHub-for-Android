package org.bonchhub.community.core.winter

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.FabPosition
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

@Composable
fun WinterScaffold(
    mood: WinterMood,
    modifier: Modifier = Modifier,
    groundY: () -> Float = NoGround,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Box(modifier = modifier, propagateMinConstraints = true) {
        WinterBackdrop(mood = mood, groundY = groundY, modifier = Modifier.matchParentSize())
        Scaffold(
            topBar = topBar,
            bottomBar = bottomBar,
            snackbarHost = snackbarHost,
            floatingActionButton = floatingActionButton,
            floatingActionButtonPosition = FabPosition.End,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            content = content,
        )
    }
}

@Immutable
data class WinterBarColors(val resting: Color, val scrolled: Color)

@Composable
fun winterBarColors(): WinterBarColors {
    val scheme = MaterialTheme.colorScheme
    if (LocalWinterWeather.current?.isWinter != true) return WinterBarColors(scheme.surface, scheme.surfaceContainer)
    return WinterBarColors(
        resting = scheme.surfaceContainer.copy(alpha = 0f),
        scrolled = scheme.surfaceContainer.copy(alpha = 0.7f),
    )
}
