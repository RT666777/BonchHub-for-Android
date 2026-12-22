package org.bonchhub.community.feature.navigator.ui.canvas

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.exp
import kotlin.math.ln

@Immutable
class MapCamera(center: Offset, scale: Float) {
    val center: Offset = center

    val scale: Float = scale.coerceIn(MIN_SCALE, MAX_SCALE)

    val logScale: Float get() = ln(scale)

    fun viewPoint(mapPoint: Offset, viewportSize: Size): Offset = Offset(
        x = (mapPoint.x - center.x) * scale + viewportSize.width / 2f,
        y = (mapPoint.y - center.y) * scale + viewportSize.height / 2f,
    )

    fun mapPoint(viewPoint: Offset, viewportSize: Size): Offset = Offset(
        x = (viewPoint.x - viewportSize.width / 2f) / scale + center.x,
        y = (viewPoint.y - viewportSize.height / 2f) / scale + center.y,
    )

    fun visibleMapRect(viewportSize: Size): Rect {
        val topLeft = mapPoint(Offset.Zero, viewportSize)
        return Rect(
            offset = topLeft,
            size = Size(viewportSize.width / scale, viewportSize.height / scale),
        )
    }

    fun zoomed(newScale: Float, anchor: Offset, viewportSize: Size): MapCamera {
        val anchored = mapPoint(anchor, viewportSize)
        val zoomed = MapCamera(center, newScale)
        return MapCamera(
            center = Offset(
                x = anchored.x - (anchor.x - viewportSize.width / 2f) / zoomed.scale,
                y = anchored.y - (anchor.y - viewportSize.height / 2f) / zoomed.scale,
            ),
            scale = zoomed.scale,
        )
    }

    fun panned(viewTranslation: Offset): MapCamera = MapCamera(
        center = Offset(
            x = center.x - viewTranslation.x / scale,
            y = center.y - viewTranslation.y / scale,
        ),
        scale = scale,
    )

    override fun equals(other: Any?): Boolean =
        this === other || (other is MapCamera && other.center == center && other.scale == scale)

    override fun hashCode(): Int = 31 * center.hashCode() + scale.hashCode()

    override fun toString(): String = "MapCamera(center=$center, scale=$scale)"

    companion object {
        private const val MIN_SCALE = 0.001f
        private const val MAX_SCALE = 64f

        val Default = MapCamera(Offset.Zero, 1f)

        fun fromLog(center: Offset, logScale: Float): MapCamera = MapCamera(center, exp(logScale))
    }
}
