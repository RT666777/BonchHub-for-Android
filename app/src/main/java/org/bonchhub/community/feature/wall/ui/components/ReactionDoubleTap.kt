package org.bonchhub.community.feature.wall.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.wall.domain.ReactionCatalog
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.random.Random

@Stable
class ReactionDoubleTap internal constructor(
    val modifier: Modifier,
    val onDoubleClick: (() -> Unit)?,
)

@Composable
fun rememberReactionDoubleTap(
    canReact: Boolean,
    mine: String?,
    onToggle: (String) -> Unit,
): ReactionDoubleTap {
    val haptics = LocalHaptics.current
    val bursts = LocalReactionBursts.current
    val currentMine by rememberUpdatedState(mine)
    val currentOnToggle by rememberUpdatedState(onToggle)
    val touch = remember { TouchPoint() }
    return remember(touch, canReact, haptics, bursts) {
        ReactionDoubleTap(
            modifier = touch.modifier,
            onDoubleClick = if (!canReact) null else {
                {
                    val emoji = ReactionCatalog.DoubleTap
                    val isSetting = currentMine != ReactionCatalog.canonical(emoji)
                    haptics.toggle(isSetting)
                    if (isSetting) touch.windowPosition()?.let { bursts?.play(it) }
                    currentOnToggle(emoji)
                }
            },
        )
    }
}

private class TouchPoint {
    private var coordinates: LayoutCoordinates? = null
    private var down: Offset? = null

    val modifier: Modifier = Modifier
        .onPlaced { coordinates = it }
        .pointerInput(Unit) {
            awaitEachGesture {
                down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position
            }
        }

    fun windowPosition(): Offset? {
        val coordinates = coordinates?.takeIf { it.isAttached } ?: return null
        return down?.let(coordinates::localToWindow)
    }
}

@Stable
class ReactionBursts internal constructor() {
    internal val active = mutableStateListOf<Burst>()
    private var nextId = 0L

    fun play(windowPosition: Offset) {
        active += Burst(nextId++, windowPosition, tilt = Random.nextFloat() * 2 * MAX_TILT - MAX_TILT)
    }

    internal fun finished(burst: Burst) {
        active.remove(burst)
    }
}

@Immutable
internal data class Burst(val id: Long, val windowPosition: Offset, val tilt: Float)

val LocalReactionBursts = staticCompositionLocalOf<ReactionBursts?> { null }

@Composable
fun ReactionBurstHost(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val bursts = remember { ReactionBursts() }
    val origin = remember { arrayOfNulls<LayoutCoordinates>(1) }
    Box(modifier = modifier.onPlaced { origin[0] = it }) {
        CompositionLocalProvider(LocalReactionBursts provides bursts, content = content)
        bursts.active.forEach { burst ->
            key(burst.id) {
                HeartBurst(burst = burst, origin = origin[0], onFinished = { bursts.finished(burst) })
            }
        }
    }
}

@Composable
private fun HeartBurst(burst: Burst, origin: LayoutCoordinates?, onFinished: () -> Unit) {
    val position = remember(burst) { origin?.takeIf { it.isAttached }?.windowToLocal(burst.windowPosition) }
    val alpha = remember { Animatable(0f) }
    val scale = remember { Animatable(START_SCALE) }
    val rise = remember { Animatable(0f) }
    val currentOnFinished by rememberUpdatedState(onFinished)

    LaunchedEffect(Unit) {
        if (position != null) {
            launch { scale.animateTo(1f, BonchMotion.Burst) }
            launch { alpha.animateTo(1f, BonchMotion.Effects) }
            delay(BonchMotion.BurstHoldMillis)
            coroutineScope {
                launch { alpha.animateTo(0f, BonchMotion.BurstAway) }
                launch { scale.animateTo(END_SCALE, BonchMotion.BurstAway) }
                launch { rise.animateTo(1f, BonchMotion.BurstAway) }
            }
        }
        currentOnFinished()
    }
    if (position == null) return

    val density = LocalDensity.current
    val style = remember(density) {
        with(density) {
            TextStyle(
                fontSize = HeartSize.toSp(),
                shadow = Shadow(
                    color = Color.Black.copy(alpha = SHADOW_ALPHA),
                    offset = Offset(0f, 4.dp.toPx()),
                    blurRadius = 10.dp.toPx(),
                ),
            )
        }
    }
    val risePx = with(density) { RiseDistance.toPx() }
    Text(
        text = ReactionCatalog.display(ReactionCatalog.canonical(ReactionCatalog.DoubleTap)),
        style = style,
        modifier = Modifier
            .clearAndSetSemantics {}
            .layout { measurable, _ ->
                val placeable = measurable.measure(Constraints())
                layout(0, 0) {
                    placeable.place(
                        (position.x - placeable.width / 2f).roundToInt(),
                        (position.y - placeable.height / 2f).roundToInt(),
                    )
                }
            }
            .graphicsLayer {
                this.alpha = alpha.value
                scaleX = scale.value
                scaleY = scale.value
                rotationZ = burst.tilt
                translationY = -rise.value * risePx
            },
    )
}

private val HeartSize = 80.dp
private val RiseDistance = 60.dp
private const val START_SCALE = 0.3f
private const val END_SCALE = 0.7f
private const val SHADOW_ALPHA = 0.18f

private const val MAX_TILT = 14f
