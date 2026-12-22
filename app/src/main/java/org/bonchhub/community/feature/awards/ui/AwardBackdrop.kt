package org.bonchhub.community.feature.awards.ui

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import android.util.LruCache
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.VectorPainter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.bonchhub.community.feature.awards.domain.AwardBackdrop
import org.bonchhub.community.feature.awards.domain.AwardTier
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class AwardBackdropPlacement { TILE, HEADER }

@Composable
fun AwardBackdrop(
    tier: AwardTier,
    backdrop: AwardBackdrop?,
    placement: AwardBackdropPlacement,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 0.dp,
    effectsActive: Boolean = true,
) {
    val neutral = MaterialTheme.colorScheme.surfaceContainerHigh
    val patternIcon = backdrop?.let { awardPatternDrawable(it.patternSymbol) }
    val patternPainter = patternIcon?.let { rememberVectorPainter(ImageVector.vectorResource(it)) }

    Box(
        modifier = modifier.clipToBounds().drawWithCache {
            val center = Offset(size.width * GRADIENT_CENTER_X, size.height * GRADIENT_CENTER_Y)
            val gradient = if (backdrop != null) {
                listOf(Color(backdrop.centerColor or OPAQUE), Color(backdrop.edgeColor or OPAQUE))
            } else when (placement) {
                AwardBackdropPlacement.TILE -> listOf(neutral, neutral)
                AwardBackdropPlacement.HEADER -> listOf(neutral, neutral.copy(alpha = 0f))
            }
            val pattern = if (backdrop != null && patternPainter != null && patternIcon != null) {
                AwardPatternImages.get(
                    key = PatternKey(patternIcon, backdrop.patternColor, size.width.toInt(), size.height.toInt(), placement),
                ) { renderPattern(patternPainter, Color(backdrop.patternColor or OPAQUE), placement) }
            } else {
                null
            }
            val ringStroke = 1.5.dp.toPx()
            val corner = cornerRadius.toPx()

            onDrawBehind {
                drawEllipticalGradient(gradient, center)
                pattern?.let { drawImage(it) }

                if (tier == AwardTier.LEGENDARY && placement == AwardBackdropPlacement.TILE) {
                    val inset = ringStroke / 2
                    drawRoundRect(
                        color = Color.White.copy(alpha = RING_ALPHA),
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - ringStroke, size.height - ringStroke),
                        cornerRadius = CornerRadius(max(0f, corner - inset)),
                        style = Stroke(width = ringStroke),
                    )
                }
            }
        },
    ) {
        if (tier == AwardTier.LEGENDARY) {
            Sparkles(active = effectsActive, modifier = Modifier.matchParentSize().graphicsLayer())
        }
    }
}

private fun DrawScope.drawEllipticalGradient(colors: List<Color>, center: Offset) {
    val radius = size.width * GRADIENT_RADIUS
    val squash = size.height / size.width
    val brush = Brush.radialGradient(colors, center = center, radius = radius)
    scale(scaleX = 1f, scaleY = squash, pivot = center) {
        val top = center.y - center.y / squash
        drawRect(brush, topLeft = Offset(0f, top), size = Size(size.width, size.height / squash))
    }
}

private fun CacheDrawScope.renderPattern(
    painter: VectorPainter,
    colour: Color,
    placement: AwardBackdropPlacement,
): ImageBitmap {
    val bitmap = ImageBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
    val center = Offset(size.width * GRADIENT_CENTER_X, size.height * GRADIENT_CENTER_Y)
    val rings = if (placement == AwardBackdropPlacement.HEADER) HEADER_RINGS else TILE_RINGS
    val base = min(size.width, size.height)
    val filter = ColorFilter.tint(colour)
    CanvasDrawScope().draw(this, layoutDirection, Canvas(bitmap), size) {
        rings.forEachIndexed { index, ring ->
            val glyph = base * ring.size * GLYPH_SCALE
            val offset = if (index % 2 == 0) 0.0 else PI / ring.count
            repeat(ring.count) { step ->
                val angle = offset + step.toDouble() / ring.count * 2 * PI
                val x = center.x + cos(angle).toFloat() * base * ring.radius
                val y = center.y + sin(angle).toFloat() * base * ring.radius
                translate(x - glyph / 2, y - glyph / 2) {
                    with(painter) { draw(Size(glyph, glyph), alpha = ring.alpha, colorFilter = filter) }
                }
            }
        }
    }
    return bitmap
}

private data class PatternKey(
    val icon: Int,
    val colour: Int,
    val width: Int,
    val height: Int,
    val placement: AwardBackdropPlacement,
)

private object AwardPatternImages {
    private val cache = object : LruCache<PatternKey, ImageBitmap>(MAX_BYTES) {
        override fun sizeOf(key: PatternKey, value: ImageBitmap) = value.width * value.height * 4
    }

    fun get(key: PatternKey, render: () -> ImageBitmap): ImageBitmap =
        cache.get(key) ?: render().also { cache.put(key, it) }

    private const val MAX_BYTES = 24 * 1024 * 1024
}

@Composable
private fun Sparkles(active: Boolean, modifier: Modifier = Modifier) {
    val animate = active && remember { ValueAnimator.areAnimatorsEnabled() }
    val clock = remember { SparkleClock() }

    if (animate) {
        LaunchedEffect(Unit) {
            val start = withFrameNanos { it } - clock.elapsedNanos
            while (true) {
                withFrameNanos { frame -> clock.elapsedNanos = frame - start }
            }
        }
    }

    Canvas(modifier) {
        if (!animate) return@Canvas
        val seconds = clock.elapsedNanos / 1_000_000_000.0
        drawSparkles(seconds)
    }
}

@Stable
private class SparkleClock {
    var elapsedNanos by mutableLongStateOf(0L)
}

private fun DrawScope.drawSparkles(seconds: Double) {
    val areaPt = (size.width / density) * (size.height / density)
    val birthRate = (areaPt / SPARKLE_AREA_PER_BIRTH).coerceIn(SPARKLE_MIN_RATE, SPARKLE_MAX_RATE)
    val slots = (birthRate * SPARKLE_MAX_LIFETIME).toInt() + 1
    val point = density
    val star = UnitSparkle

    repeat(slots) { slot ->
        val phase = slot / birthRate
        val t = seconds - phase
        if (t < 0) return@repeat
        val generation = floor(t / SPARKLE_MAX_LIFETIME).toLong()
        val age = (t - generation * SPARKLE_MAX_LIFETIME).toFloat()
        val random = ParticleRandom(slot * 7919L + generation * 104_729L)

        val lifetime = SPARKLE_LIFETIME + random.spread() * SPARKLE_LIFETIME_RANGE
        if (age > lifetime) return@repeat
        val alpha = (SPARKLE_ALPHA - SPARKLE_ALPHA_SPEED * age).coerceAtLeast(0f)
        val scale = SPARKLE_SCALE + random.spread() * SPARKLE_SCALE_RANGE - SPARKLE_SCALE_SPEED * age
        if (alpha <= 0f || scale <= 0f) return@repeat

        val startX = random.next() * size.width
        val startY = random.next() * size.height
        val direction = random.next() * 2 * PI.toFloat()
        val speed = (SPARKLE_VELOCITY + random.spread() * SPARKLE_VELOCITY_RANGE) * point
        val spin = SPARKLE_SPIN + random.spread() * SPARKLE_SPIN_RANGE
        val x = startX + cos(direction) * speed * age
        val y = startY + sin(direction) * speed * age
        val side = SPARKLE_IMAGE_SIDE * point * scale

        translate(x, y) {
            rotate(degrees = (spin * age) * 180f / PI.toFloat(), pivot = Offset.Zero) {
                scale(side, side, pivot = Offset.Zero) {
                    drawPath(
                        path = star,
                        color = Color.White.copy(alpha = alpha),
                        blendMode = BlendMode.Plus,
                    )
                }
            }
        }
    }
}

private val UnitSparkle: Path = run {
    val half = 0.5f
    Path().apply {
        moveTo(0f, -half)
        quadraticTo(0f, 0f, half, 0f)
        quadraticTo(0f, 0f, 0f, half)
        quadraticTo(0f, 0f, -half, 0f)
        quadraticTo(0f, 0f, 0f, -half)
        close()
    }
}

private class ParticleRandom(seed: Long) {
    private var state = seed xor 0x5DEECE66DL

    fun next(): Float {
        state = state * 6_364_136_223_846_793_005L + 1_442_695_040_888_963_407L
        return ((state ushr 40) and 0xFFFFFF).toFloat() / 0x1000000
    }

    fun spread(): Float = next() * 2 - 1
}

private data class PatternRing(val radius: Float, val count: Int, val size: Float, val alpha: Float)

private val TILE_RINGS = listOf(
    PatternRing(0.40f, 8, 0.085f, 0.55f),
    PatternRing(0.56f, 12, 0.075f, 0.45f),
    PatternRing(0.72f, 16, 0.065f, 0.35f),
)

private val HEADER_RINGS = TILE_RINGS + PatternRing(0.92f, 22, 0.06f, 0.28f)

private const val GLYPH_SCALE = 1.35f

private const val OPAQUE = 0xFF shl 24
private const val GRADIENT_CENTER_X = 0.5f

private const val GRADIENT_CENTER_Y = 0.45f
private const val GRADIENT_RADIUS = 0.65f
private const val RING_ALPHA = 0.55f

private const val SPARKLE_AREA_PER_BIRTH = 3_000f
private const val SPARKLE_MIN_RATE = 3f
private const val SPARKLE_MAX_RATE = 18f
private const val SPARKLE_LIFETIME = 2.2f
private const val SPARKLE_LIFETIME_RANGE = 0.8f
private const val SPARKLE_MAX_LIFETIME = SPARKLE_LIFETIME + SPARKLE_LIFETIME_RANGE
private const val SPARKLE_VELOCITY = 6f
private const val SPARKLE_VELOCITY_RANGE = 5f
private const val SPARKLE_SCALE = 0.32f
private const val SPARKLE_SCALE_RANGE = 0.18f
private const val SPARKLE_SCALE_SPEED = 0.08f

private const val SPARKLE_ALPHA = 0.9f
private const val SPARKLE_ALPHA_SPEED = 0.42f
private const val SPARKLE_SPIN = 0.6f
private const val SPARKLE_SPIN_RANGE = 1.2f

private const val SPARKLE_IMAGE_SIDE = 48f
