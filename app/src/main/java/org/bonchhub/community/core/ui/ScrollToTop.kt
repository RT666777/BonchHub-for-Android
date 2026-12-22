package org.bonchhub.community.core.ui

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

fun interface ScrollToTopTarget {
    suspend fun scrollToTop(): Boolean
}

@Stable
class ScrollToTopRegistry {
    private val targets = mutableListOf<ScrollToTopTarget>()

    fun register(target: ScrollToTopTarget) {
        targets += target
    }

    fun unregister(target: ScrollToTopTarget) {
        targets -= target
    }

    suspend fun scrollToTop(): Boolean = targets.lastOrNull()?.scrollToTop() ?: false
}

val LocalScrollToTop = staticCompositionLocalOf { ScrollToTopRegistry() }

@Composable
fun ScrollToTopHandler(target: ScrollToTopTarget) {
    val registry = LocalScrollToTop.current
    DisposableEffect(registry, target) {
        registry.register(target)
        onDispose { registry.unregister(target) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScrollToTopHandler(listState: LazyListState) {
    val appBar = LocalCollapsingAppBar.current?.state
    val target = remember(listState, appBar) {
        ScrollToTopTarget {
            val isListHome = listState.firstVisibleItemIndex == 0 &&
                listState.firstVisibleItemScrollOffset == 0
            val isBarHome = appBar == null || appBar.heightOffset == 0f
            if (isListHome && isBarHome) {
                false
            } else {
                coroutineScope {
                    launch { listState.animateScrollHome() }
                    launch {
                        if (appBar != null) {
                            animate(
                                initialValue = appBar.heightOffset,
                                targetValue = 0f,
                                animationSpec = BonchMotion.NavScroll,
                            ) { value, _ -> appBar.heightOffset = value }
                            appBar.contentOffset = 0f
                        }
                    }
                }
                true
            }
        }
    }
    ScrollToTopHandler(target)
}

private suspend fun LazyListState.animateScrollHome() {
    repeat(SCROLL_HOME_PASSES) {
        val distance = offsetFromTop()
        if (distance <= 0f) return
        animateScrollBy(-distance, BonchMotion.NavScroll)
    }
    if (firstVisibleItemIndex != 0 || firstVisibleItemScrollOffset != 0) scrollToItem(0)
}

private fun LazyListState.offsetFromTop(): Float {
    val withinFirstVisible = firstVisibleItemScrollOffset.toFloat()
    if (firstVisibleItemIndex == 0) return withinFirstVisible

    val visible = layoutInfo.visibleItemsInfo
    if (visible.isEmpty()) return withinFirstVisible
    val averageSize = visible.sumOf { it.size }.toFloat() / visible.size
    return firstVisibleItemIndex * averageSize + withinFirstVisible
}

private const val SCROLL_HOME_PASSES = 2
