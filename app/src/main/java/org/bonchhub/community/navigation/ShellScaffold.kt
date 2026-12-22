package org.bonchhub.community.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.material3.Surface
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuite
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldState
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldValue
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.fastFirst
import org.bonchhub.community.core.designsystem.theme.BonchMotion

@Composable
internal fun ShellScaffold(
    navigationSuiteType: NavigationSuiteType,
    state: NavigationSuiteScaffoldState,
    navigationItems: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val progress = animateFloatAsState(
        targetValue = if (state.currentValue == NavigationSuiteScaffoldValue.Hidden) 0f else 1f,
        animationSpec = BonchMotion.NavigationBar,
        label = "navigation-bar",
    )
    val bottom = navigationSuiteType.runsAlongBottom
    val barSize = remember { mutableIntStateOf(0) }
    val cover = remember(bottom) { ShellBarCover(barSize, progress, bottom) }

    Surface(
        modifier = modifier,
        color = NavigationSuiteScaffoldDefaults.containerColor,
        contentColor = NavigationSuiteScaffoldDefaults.contentColor,
    ) {
        Layout(
            content = {
                Box(Modifier.layoutId(BarId)) {
                    NavigationSuite(navigationSuiteType = navigationSuiteType, content = navigationItems)
                }
                Box(Modifier.layoutId(ContentId).consumeWindowInsets(cover)) { content() }
            },
        ) { measurables, constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val bar = measurables.fastFirst { it.layoutId == BarId }.measure(loose)
            val size = if (bottom) bar.height else bar.width
            if (barSize.intValue != size) barSize.intValue = size
            val extent = barExtent(size, progress.value)

            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val page = measurables.fastFirst { it.layoutId == ContentId }.measure(
                if (bottom) {
                    Constraints.fixed(width, (height - extent).coerceAtLeast(0))
                } else {
                    Constraints.fixed((width - extent).coerceAtLeast(0), height)
                },
            )
            layout(width, height) {
                if (bottom) {
                    page.placeRelative(0, 0)
                    bar.placeRelative(0, height - extent)
                } else {
                    bar.placeRelative(extent - bar.width, 0)
                    page.placeRelative(extent, 0)
                }
            }
        }
    }
}

private class ShellBarCover(
    private val barSize: MutableIntState,
    private val progress: State<Float>,
    private val bottom: Boolean,
) : WindowInsets {
    private val extent: Int get() = barExtent(barSize.intValue, progress.value)

    override fun getBottom(density: Density): Int = if (bottom) extent else 0

    override fun getTop(density: Density): Int = 0

    override fun getLeft(density: Density, layoutDirection: LayoutDirection): Int =
        if (!bottom && layoutDirection == LayoutDirection.Ltr) extent else 0

    override fun getRight(density: Density, layoutDirection: LayoutDirection): Int =
        if (!bottom && layoutDirection == LayoutDirection.Rtl) extent else 0
}

private fun barExtent(size: Int, progress: Float): Int = (size * progress).toInt()

private val NavigationSuiteType.runsAlongBottom: Boolean
    get() = this == NavigationSuiteType.ShortNavigationBarCompact ||
        this == NavigationSuiteType.ShortNavigationBarMedium ||
        this == NavigationSuiteType.NavigationBar

private const val BarId = "navigation-bar"
private const val ContentId = "content"
