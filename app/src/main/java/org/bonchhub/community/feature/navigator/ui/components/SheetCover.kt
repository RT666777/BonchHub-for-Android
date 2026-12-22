package org.bonchhub.community.feature.navigator.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

@Stable
class NavigatorSheetCover {
    private var count by mutableIntStateOf(0)

    val isCovered: Boolean get() = count > 0

    internal fun add() {
        count++
    }

    internal fun remove() {
        count--
    }
}

val LocalNavigatorSheetCover = staticCompositionLocalOf<NavigatorSheetCover?> { null }

@Composable
fun CoversNavigatorSheet() {
    val cover = LocalNavigatorSheetCover.current ?: return
    DisposableEffect(cover) {
        cover.add()
        onDispose { cover.remove() }
    }
}
