package org.bonchhub.community.core.winter

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle

@Composable
fun WinterBackdrop(
    mood: WinterMood,
    modifier: Modifier = Modifier,
    base: Color = MaterialTheme.colorScheme.background,
    groundY: () -> Float = NoGround,
) {
    val weather = LocalWinterWeather.current
    val isDark = base.luminance() < 0.5f
    val sky = weather?.takeIf { it.isWinter && mood != WinterMood.CHAT }?.sky

    Box(modifier) {
        Spacer(
            Modifier.matchParentSize().drawWithCache {
                val top = sky?.top(isDark)
                val horizon = sky?.horizon(isDark)
                val line = groundY()
                val hasGround = mood == WinterMood.SCENE && line > 0f
                val height = when {
                    hasGround -> line + SnowLook.GROUND_DEPTH.dp.toPx()
                    mood == WinterMood.QUIET -> size.height * 0.3f
                    else -> size.height * 0.42f
                }
                val brush = when {
                    top == null || horizon == null -> null
                    hasGround -> Brush.verticalGradient(
                        0f to top,
                        line / height to horizon,
                        1f to horizon.copy(alpha = 0f),
                        endY = height,
                    )
                    else -> {
                        val strength = if (mood == WinterMood.QUIET) 0.75f else 1f
                        Brush.verticalGradient(
                            0f to top.copy(alpha = strength),
                            0.5f to horizon.copy(alpha = strength * 0.85f),
                            0.8f to horizon.copy(alpha = strength * 0.3f),
                            1f to horizon.copy(alpha = 0f),
                            endY = height,
                        )
                    }
                }
                onDrawBehind {
                    drawRect(base)
                    brush?.let { drawRect(it, size = Size(size.width, height)) }
                }
            },
        )
        if (weather != null && weather.isWinter) Snowfall(weather, mood, isDark, groundY, Modifier.matchParentSize())
    }
}

@Composable
private fun Snowfall(
    weather: WinterWeather,
    mood: WinterMood,
    isDark: Boolean,
    groundY: () -> Float,
    modifier: Modifier,
) {
    val density = LocalDensity.current.density
    val window = LocalWindowInfo.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val isSnowing = weather.isSnowing
    val painter = remember(density) { SnowPainter(density) }
    val drawnFrame = remember { mutableLongStateOf(-1L) }
    val strength by animateFloatAsState(
        targetValue = if (isSnowing) 1f else 0f,
        animationSpec = tween(if (isSnowing) 1200 else 500),
        label = "snow",
    )

    if (isSnowing) {
        LaunchedEffect(weather, lifecycle, density, mood) {
            weather.prepare(density)
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    withInfiniteAnimationFrameNanos { nanos ->
                        val size = window.containerSize
                        weather.advance(nanos, size.width / density, size.height / density)
                        if (mood == WinterMood.SCENE) weather.snow?.groundY = groundY() / density
                        drawnFrame.longValue = weather.frame
                    }
                }
            }
        }
    }

    if (mood == WinterMood.SCENE) {
        DisposableEffect(weather) { onDispose { weather.snow?.groundY = Float.NaN } }
    }

    Spacer(
        modifier
            .graphicsLayer { clip = true }
            .drawBehind {
                drawnFrame.longValue
                val snow = weather.snow ?: return@drawBehind
                val sprites = weather.sprites ?: return@drawBehind
                if (strength <= 0f) return@drawBehind
                drawIntoCanvas { canvas ->
                    painter.draw(canvas.nativeCanvas, snow, sprites, mood, isDark, groundY() / density, strength)
                }
            },
    )
}

internal val NoGround: () -> Float = { Float.NaN }
