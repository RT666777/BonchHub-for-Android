package org.bonchhub.community.feature.onboarding.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.bonchhub.community.feature.onboarding.domain.OnboardingSlide
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

internal object PhoneMetrics {
    const val SCREEN_WIDTH = 411.4f
    const val SCREEN_HEIGHT = 914.3f
    const val BEZEL = 12f
    const val RIM = 2.5f
    const val FRAME_WIDTH = SCREEN_WIDTH + 2 * BEZEL
    const val FRAME_HEIGHT = SCREEN_HEIGHT + 2 * BEZEL
    const val SCREEN_CORNER = 38f
    const val FRAME_CORNER = SCREEN_CORNER + BEZEL
    const val CAMERA_DIAMETER = 11f
    const val CAMERA_CENTER_Y = 19f

    const val PAGE_GAP = 14f

    const val KEY_DEPTH = 2.5f
    const val POWER_TOP = 178f
    const val POWER_LENGTH = 66f
    const val VOLUME_TOP = 290f
    const val VOLUME_LENGTH = 128f
}

@Composable
internal fun OnboardingScene(
    slides: List<OnboardingSlide>,
    position: () -> Float,
    modifier: Modifier = Modifier,
    zooms: Boolean = true,
    frameSidePadding: Dp = 0.dp,
    intro: @Composable () -> Unit,
    page: @Composable (index: Int, slide: OnboardingSlide) -> Unit,
) {
    val introCount = if (slides.firstOrNull() is OnboardingSlide.Intro) 1 else 0
    val zoomValues = remember(slides, zooms) { slides.map { if (zooms) it.zoom else 1f } }
    val anchorsX = remember(slides) { slides.map { it.anchor.x } }
    val anchorsY = remember(slides) { slides.map { it.anchor.y } }

    BoxWithConstraints(modifier) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val density = LocalDensity.current
        val sidePadding = with(density) { frameSidePadding.toPx() }
        val unit = min((width - sidePadding * 2).coerceAtLeast(0f) / PhoneMetrics.FRAME_WIDTH, height / PhoneMetrics.FRAME_HEIGHT)
        val frameWidth = with(density) { (PhoneMetrics.FRAME_WIDTH * unit).toDp() }
        val frameHeight = with(density) { (PhoneMetrics.FRAME_HEIGHT * unit).toDp() }
        val screenWidthPx = (PhoneMetrics.SCREEN_WIDTH * unit).roundToInt()
        val screenHeightPx = (PhoneMetrics.SCREEN_HEIGHT * unit).roundToInt()
        val step = PhoneMetrics.SCREEN_WIDTH * unit + PhoneMetrics.PAGE_GAP * unit

        if (introCount == 1) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val progress = position().coerceIn(0f, 1f)
                        translationX = -progress * width * OFFSTAGE_SHIFT
                        val scale = 1f - (1f - OFFSTAGE_SCALE) * progress
                        scaleX = scale
                        scaleY = scale
                        alpha = 1f - progress
                    },
            ) { intro() }
        }

        Box(
            Modifier
                .align(Alignment.Center)
                .size(frameWidth, frameHeight)
                .graphicsLayer {
                    val now = position()
                    val shown = if (introCount == 1) now.coerceIn(0f, 1f) else 1f
                    val framePosition = now.coerceAtLeast(introCount.toFloat())
                    val zoom = valueAt(framePosition, zoomValues)
                    val zoomX = (valueAt(framePosition, anchorsX) * width - width / 2) * (1 - zoom)
                    val zoomY = (valueAt(framePosition, anchorsY) * height - height / 2) * (1 - zoom)
                    val scale = lerp(OFFSTAGE_SCALE, zoom, shown)
                    scaleX = scale
                    scaleY = scale
                    translationX = lerp(width * OFFSTAGE_SHIFT, zoomX, shown)
                    translationY = lerp(0f, zoomY, shown)
                    alpha = shown
                }
                .phoneBody(unit),
        ) {
            val bezel = with(density) { (PhoneMetrics.BEZEL * unit).toDp() }
            val corner = with(density) { (PhoneMetrics.SCREEN_CORNER * unit).toDp() }
            Box(
                Modifier
                    .offset(bezel, bezel)
                    .size(frameWidth - bezel * 2, frameHeight - bezel * 2)
                    .clip(RoundedCornerShape(corner))
                    .drawWithContent {
                        drawContent()
                        drawCamera(unit)
                    },
            ) {
                Layout(
                    content = {
                        slides.forEachIndexed { index, slide ->
                            if (index >= introCount) {
                                Box(
                                    Modifier.graphicsLayer {
                                        alpha = if (abs(index - position()) < 1f) 1f else 0f
                                    },
                                ) { page(index, slide) }
                            }
                        }
                    },
                    modifier = Modifier.graphicsLayer {
                        translationX = -(position() - introCount).coerceAtLeast(0f) * step
                    },
                ) { measurables, _ ->
                    val fixed = Constraints.fixed(screenWidthPx, screenHeightPx)
                    val placeables = measurables.map { it.measure(fixed) }
                    layout(screenWidthPx, screenHeightPx) {
                        placeables.forEachIndexed { index, placeable ->
                            placeable.place((index * step).roundToInt(), 0)
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.phoneBody(unit: Float): Modifier = drawWithCache {
    val frameCorner = PhoneMetrics.FRAME_CORNER * unit
    val rim = PhoneMetrics.RIM * unit
    val glass = PhoneMetrics.BEZEL * unit - rim + SEAM_PX
    val rimBrush = Brush.linearGradient(
        colors = listOf(RimLight, RimDark, RimMid, RimDark),
        start = Offset.Zero,
        end = Offset(size.width, size.height),
    )
    val keyDepth = PhoneMetrics.KEY_DEPTH * unit
    val keys = listOf(
        PhoneMetrics.POWER_TOP to PhoneMetrics.POWER_LENGTH,
        PhoneMetrics.VOLUME_TOP to PhoneMetrics.VOLUME_LENGTH,
    )
    fun strokeRect(inset: Float, width: Float, outerCorner: Float) = Triple(
        Offset(inset + width / 2, inset + width / 2),
        Size(size.width - (inset + width / 2) * 2, size.height - (inset + width / 2) * 2),
        CornerRadius(outerCorner - width / 2),
    )
    val (rimAt, rimSize, rimCorner) = strokeRect(0f, rim, frameCorner)
    val (glassAt, glassSize, glassCorner) = strokeRect(rim, glass, frameCorner - rim)
    onDrawBehind {
        keys.forEach { (top, length) ->
            drawRoundRect(
                color = RimDark,
                topLeft = Offset(size.width - keyDepth, top * unit),
                size = Size(keyDepth * 2, length * unit),
                cornerRadius = CornerRadius(keyDepth),
            )
        }
        drawRoundRect(rimBrush, rimAt, rimSize, rimCorner, style = Stroke(rim))
        drawRoundRect(Glass, glassAt, glassSize, glassCorner, style = Stroke(glass))
    }
}

private const val SEAM_PX = 1f

private fun DrawScope.drawCamera(unit: Float) {
    val center = Offset(size.width / 2, PhoneMetrics.CAMERA_CENTER_Y * unit)
    val radius = PhoneMetrics.CAMERA_DIAMETER / 2 * unit
    drawCircle(color = CameraRing, radius = radius, center = center)
    drawCircle(color = Color.Black, radius = radius * 0.78f, center = center)
    drawCircle(
        color = CameraGlint,
        radius = radius * 0.22f,
        center = center + Offset(-radius * 0.25f, -radius * 0.25f),
    )
}

private fun lerp(from: Float, to: Float, fraction: Float) = from + (to - from) * fraction

private const val OFFSTAGE_SHIFT = 0.55f
private const val OFFSTAGE_SCALE = 0.9f

private val RimLight = Color(0xFF5B5E66)
private val RimMid = Color(0xFF3C3E44)
private val RimDark = Color(0xFF232428)
private val Glass = Color(0xFF060607)
private val CameraRing = Color(0xFF1B1C1F)
private val CameraGlint = Color(0x332E3A5C)
