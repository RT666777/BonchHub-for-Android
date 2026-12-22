package org.bonchhub.community.feature.feed.ui

import androidx.compose.animation.core.animate
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Velocity
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import kotlin.math.roundToInt

@Stable
internal class FeedSectionBarState {
    private var height by mutableIntStateOf(0)

    private var offset by mutableFloatStateOf(0f)

    fun connection(canScrollForward: () -> Boolean): NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            val dy = available.y
            if (dy == 0f || (dy < 0f && !canScrollForward())) return Offset.Zero
            val before = offset
            offset = (offset + dy).coerceIn(-height.toFloat(), 0f)
            return Offset(0f, offset - before)
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            settle()
            return Velocity.Zero
        }
    }

    suspend fun reveal() = animateTo(0f)

    private suspend fun settle() {
        val full = height.toFloat()
        if (offset == 0f || offset == -full) return
        animateTo(if (offset < -full / 2) -full else 0f)
    }

    private suspend fun animateTo(target: Float) {
        if (offset == target) return
        animate(offset, target, animationSpec = BonchMotion.NavigationBar) { value, _ -> offset = value }
    }

    fun Modifier.collapsing(): Modifier = clipToBounds()
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            height = placeable.height
            val visible = (placeable.height + offset.coerceAtLeast(-placeable.height.toFloat())).roundToInt()
            layout(placeable.width, visible) { placeable.placeRelative(0, visible - placeable.height) }
        }
        .graphicsLayer { alpha = if (height == 0) 1f else (1f + offset / height).coerceIn(0f, 1f) }
}
