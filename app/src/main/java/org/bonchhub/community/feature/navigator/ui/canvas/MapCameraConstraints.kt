package org.bonchhub.community.feature.navigator.ui.canvas

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.bonchhub.community.feature.navigator.domain.MapMetrics
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min

@Immutable
data class MapViewportInsets(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f,
)

@Immutable
class MapCameraConstraints(
    val contentBounds: Rect,
    val viewportSize: Size,
    val insets: MapViewportInsets,
    val density: Float = 1f,
) {
    val freeRect: Rect

    val centeringRect: Rect

    val fitScale: Float

    init {
        val whole = Rect(Offset.Zero, viewportSize)
        val inset = Rect(
            left = insets.left,
            top = insets.top,
            right = viewportSize.width - insets.right,
            bottom = viewportSize.height - insets.bottom,
        )
        val free = if (inset.width > 1f && inset.height > 1f) inset else whole
        freeRect = free

        val sideInset = min(insets.left, insets.right)
        val symmetricWidth = viewportSize.width - sideInset * 2f
        val coveredSide = abs(insets.left - insets.right) > SIDE_STRIP_MAX_DP * density
        centeringRect = if (coveredSide) {
            free
        } else if (symmetricWidth > 1f) {
            Rect(
                left = sideInset,
                top = free.top,
                right = sideInset + symmetricWidth,
                bottom = free.bottom,
            )
        } else {
            free
        }

        fitScale = if (
            contentBounds.width > 0f && contentBounds.height > 0f &&
            free.width > 0f && free.height > 0f
        ) {
            val padding = FIT_PADDING_DP * density
            val availableWidth = (free.width - padding * 2f).coerceAtLeast(1f)
            val availableHeight = (free.height - padding * 2f).coerceAtLeast(1f)
            min(
                min(availableWidth / contentBounds.width, availableHeight / contentBounds.height),
                MAXIMUM_SCALE_DP * density,
            )
        } else {
            1f
        }
    }

    val minimumScale: Float get() = fitScale
    val maximumScale: Float get() = maxOf(fitScale, MAXIMUM_SCALE_DP * density)

    val minimumLogScale: Float get() = ln(minimumScale)
    val maximumLogScale: Float get() = ln(maximumScale)

    val focusScale: Float
        get() {
            val span = MapMetrics.unitsOf(FOCUS_SPAN_METERS)
            if (span <= 0f || freeRect.width <= 0f || freeRect.height <= 0f) return maximumScale
            return (min(freeRect.width, freeRect.height) / span).coerceIn(minimumScale, maximumScale)
        }

    val fitCamera: MapCamera
        get() = camera(contentBounds.center, fitScale)

    fun camera(mapPoint: Offset, scale: Float): MapCamera {
        val resolved = scale.coerceIn(minimumScale, maximumScale)
        return MapCamera(
            center = Offset(
                x = mapPoint.x - (centeringRect.center.x - viewportSize.width / 2f) / resolved,
                y = mapPoint.y - (centeringRect.center.y - viewportSize.height / 2f) / resolved,
            ),
            scale = resolved,
        )
    }

    fun centerLimits(scale: Float): Rect {
        if (contentBounds.width <= 0f || contentBounds.height <= 0f || scale <= 0f) {
            return Rect(contentBounds.topLeft, Size.Zero)
        }

        val halfWidth = freeRect.width / (2f * scale)
        val halfHeight = freeRect.height / (2f * scale)

        val x = axisRange(halfWidth, contentBounds.left, contentBounds.right)
        val y = axisRange(halfHeight, contentBounds.top, contentBounds.bottom)

        val offsetX = (
            referenceCenter(
                collapsed = centeringRect.center.x,
                free = freeRect.center.x,
                slack = x.slack * scale,
            ) - viewportSize.width / 2f
            ) / scale
        val offsetY = (
            referenceCenter(
                collapsed = centeringRect.center.y,
                free = freeRect.center.y,
                slack = y.slack * scale,
            ) - viewportSize.height / 2f
            ) / scale

        return Rect(
            left = x.lower - offsetX,
            top = y.lower - offsetY,
            right = x.upper - offsetX,
            bottom = y.upper - offsetY,
        )
    }

    fun settled(camera: MapCamera): MapCamera {
        val scale = camera.scale.coerceIn(minimumScale, maximumScale)
        val limits = centerLimits(scale)
        return MapCamera(
            center = Offset(
                x = camera.center.x.coerceIn(limits.left, limits.right),
                y = camera.center.y.coerceIn(limits.top, limits.bottom),
            ),
            scale = scale,
        )
    }

    fun rubberBanded(camera: MapCamera): MapCamera {
        val bandedLog = rubberBand(
            value = camera.logScale,
            lower = minimumLogScale,
            upper = maximumLogScale,
            dimension = ln(2f) * 2f,
        )
        val scale = exp(bandedLog)

        val limits = centerLimits(scale.coerceIn(minimumScale, maximumScale))

        return MapCamera(
            center = Offset(
                x = rubberBand(camera.center.x, limits.left, limits.right, freeRect.width / scale),
                y = rubberBand(camera.center.y, limits.top, limits.bottom, freeRect.height / scale),
            ),
            scale = scale,
        )
    }

    fun overshoot(camera: MapCamera): Offset {
        val target = settled(camera)
        return Offset(
            x = (camera.center.x - target.center.x) * camera.scale,
            y = (camera.center.y - target.center.y) * camera.scale,
        )
    }

    fun isBeyondBounds(camera: MapCamera): Boolean {
        val overshoot = overshoot(camera)
        val epsilon = OVERSHOOT_EPSILON_DP * density
        if (abs(overshoot.x) > epsilon || abs(overshoot.y) > epsilon) return true
        return camera.logScale < minimumLogScale - LOG_SCALE_EPSILON ||
            camera.logScale > maximumLogScale + LOG_SCALE_EPSILON
    }

    override fun equals(other: Any?): Boolean = this === other || (
        other is MapCameraConstraints &&
            other.contentBounds == contentBounds &&
            other.viewportSize == viewportSize &&
            other.insets == insets &&
            other.density == density
        )

    override fun hashCode(): Int {
        var result = contentBounds.hashCode()
        result = 31 * result + viewportSize.hashCode()
        result = 31 * result + insets.hashCode()
        result = 31 * result + density.hashCode()
        return result
    }

    private class AxisRange(val lower: Float, val upper: Float, val slack: Float)

    private fun axisRange(half: Float, minimum: Float, maximum: Float): AxisRange {
        val lower = minimum + half
        val upper = maximum - half
        if (lower <= upper) return AxisRange(lower, upper, upper - lower)
        val middle = (minimum + maximum) / 2f
        return AxisRange(middle, middle, 0f)
    }

    private fun referenceCenter(collapsed: Float, free: Float, slack: Float): Float {
        val distance = free - collapsed
        if (distance == 0f) return free

        val transition = abs(distance) * REFERENCE_TRANSITION_RATIO
        val progress = (slack / transition).coerceIn(0f, 1f)
        val eased = progress * progress * (3f - 2f * progress)
        return collapsed + distance * eased
    }

    companion object {
        const val MAXIMUM_SCALE_DP = 12f

        private const val SIDE_STRIP_MAX_DP = 160f

        private const val FIT_PADDING_DP = 16f

        private const val FOCUS_SPAN_METERS = 20f

        private const val OVERSHOOT_EPSILON_DP = 0.5f

        private const val LOG_SCALE_EPSILON = 0.002f

        private const val REFERENCE_TRANSITION_RATIO = 4f

        fun rubberBand(value: Float, lower: Float, upper: Float, dimension: Float): Float {
            val constant = 0.55f
            if (dimension <= 0f || !lower.isFinite() || !upper.isFinite()) {
                return value.coerceIn(min(lower, upper), maxOf(lower, upper))
            }

            fun damped(overshoot: Float): Float =
                (overshoot * dimension * constant) / (dimension + constant * overshoot)

            if (value < lower) return lower - damped(lower - value)
            if (value > upper) return upper + damped(value - upper)
            return value
        }
    }
}
