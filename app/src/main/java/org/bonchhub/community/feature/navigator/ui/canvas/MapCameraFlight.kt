package org.bonchhub.community.feature.navigator.ui.canvas

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.expm1

@Immutable
internal class MapCameraFlight(val start: MapCamera, val target: MapCamera) {
    private val zoom = target.logScale - start.logScale

    private val startOffset = offsetOf(start)
    private val targetOffset = offsetOf(target)

    fun at(progress: Float): MapCamera {
        val logScale = start.logScale + zoom * progress
        val scale = exp(logScale)
        val weight = weight(progress)
        val offset = Offset(
            x = startOffset.x + (targetOffset.x - startOffset.x) * weight,
            y = startOffset.y + (targetOffset.y - startOffset.y) * weight,
        )
        return MapCamera.fromLog(Offset(-offset.x / scale, -offset.y / scale), logScale)
    }

    fun velocityAt(progress: Float, progressSpeed: Float): MapCameraVelocity {
        val camera = at(progress)
        val scale = camera.scale
        val logSpeed = zoom * progressSpeed
        val weightSpeed = weightSlope(progress) * progressSpeed
        fun centreSpeed(from: Float, to: Float, centre: Float): Float =
            (-(to - from) * weightSpeed - centre * scale * logSpeed) / scale
        return MapCameraVelocity(
            x = centreSpeed(startOffset.x, targetOffset.x, camera.center.x),
            y = centreSpeed(startOffset.y, targetOffset.y, camera.center.y),
            logScale = logSpeed,
        )
    }

    fun initialProgressSpeed(velocity: MapCameraVelocity, zoomLengthPx: Float): Float {
        val direction = velocityAt(0f, 1f)
        val scale = start.scale
        val dx = direction.x * scale
        val dy = direction.y * scale
        val dz = direction.logScale * zoomLengthPx
        val length = dx * dx + dy * dy + dz * dz
        if (length <= EPSILON) return 0f
        val along = velocity.x * scale * dx + velocity.y * scale * dy + velocity.logScale * zoomLengthPx * dz
        return (along / length).coerceAtLeast(0f)
    }

    private fun weight(progress: Float): Float =
        if (abs(zoom) < ZOOM_EPSILON) progress else (expm1(zoom * progress) / expm1(zoom))

    private fun weightSlope(progress: Float): Float =
        if (abs(zoom) < ZOOM_EPSILON) 1f else zoom * exp(zoom * progress) / expm1(zoom)

    private companion object {
        const val ZOOM_EPSILON = 1e-4f
        const val EPSILON = 1e-6f

        fun offsetOf(camera: MapCamera) =
            Offset(-camera.center.x * camera.scale, -camera.center.y * camera.scale)
    }
}
