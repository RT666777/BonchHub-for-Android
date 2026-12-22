package org.bonchhub.community.feature.navigator.ui.canvas

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow

@Stable
class CampusMapState(private val onEdgeReached: () -> Unit = {}) {
    var camera: MapCamera by mutableStateOf(MapCamera.Default)
        private set

    private var unbounded: MapCamera = MapCamera.Default

    var viewportSize: Size by mutableStateOf(Size.Zero)
        private set

    var insets: MapViewportInsets by mutableStateOf(MapViewportInsets())
        private set

    private var contentBounds: Rect? by mutableStateOf(null)
    private var density: Float by mutableFloatStateOf(1f)

    private val constraintsState = derivedStateOf {
        val bounds = contentBounds ?: return@derivedStateOf null
        if (viewportSize.width <= 0f || viewportSize.height <= 0f) return@derivedStateOf null
        MapCameraConstraints(bounds, viewportSize, insets, density)
    }

    val constraints: MapCameraConstraints? get() = constraintsState.value

    val isReady: Boolean get() = constraints != null

    private var motion: Motion? by mutableStateOf(null)
    private var activeGestures: Int by mutableIntStateOf(0)

    private var isHoldingCamera = false

    val isMoving: Boolean get() = motion != null || activeGestures > 0

    private val isInFreeMotion: Boolean get() = motion != null

    private var isAwaitingInitialFit = true

    private val edgeFeedback = MapEdgeFeedback(onEdgeReached)

    fun onViewportChanged(size: Size, insets: MapViewportInsets, density: Float) {
        val changed = size != viewportSize || insets != this.insets || density != this.density
        if (!changed) return
        viewportSize = size
        this.insets = insets
        this.density = density
        reconcile()
    }

    fun onContentBoundsChanged(bounds: Rect?) {
        if (bounds == contentBounds) return
        contentBounds = bounds
        reconcile()
    }

    private fun reconcile() {
        val constraints = constraints ?: return
        if (activeGestures > 0 || motion != null) return
        commit(if (isAwaitingInitialFit) constraints.fitCamera else constraints.settled(unbounded))
    }

    fun showEntirePlan(animated: Boolean) {
        val constraints = constraints ?: return
        setCamera(constraints.fitCamera, animated)
        isAwaitingInitialFit = true
    }

    fun focus(mapPoint: Offset, animated: Boolean) {
        val constraints = constraints ?: return
        isAwaitingInitialFit = false
        setCamera(
            constraints.camera(mapPoint, maxOf(camera.scale, constraints.focusScale)),
            animated,
        )
    }

    fun fit(mapPoints: List<Offset>, animated: Boolean) {
        val target = cameraFitting(mapPoints) ?: return
        isAwaitingInitialFit = false
        setCamera(target, animated)
    }

    fun cameraFitting(mapPoints: List<Offset>): MapCamera? {
        if (mapPoints.isEmpty()) return null
        val constraints = constraints ?: return null

        val padding = FIT_POINTS_PADDING_DP * density
        val free = constraints.freeRect
        if (free.width <= padding * 2f || free.height <= padding * 2f) return null

        val minX = mapPoints.minOf(Offset::x)
        val maxX = mapPoints.maxOf(Offset::x)
        val minY = mapPoints.minOf(Offset::y)
        val maxY = mapPoints.maxOf(Offset::y)
        val center = Offset((minX + maxX) / 2f, (minY + maxY) / 2f)

        val width = maxX - minX
        val height = maxY - minY
        val availableWidth = free.width - padding * 2f
        val availableHeight = free.height - padding * 2f

        val targetScale = if (width <= EPSILON && height <= EPSILON) {
            camera.scale
        } else {
            min(
                if (width > EPSILON) availableWidth / width else Float.MAX_VALUE,
                if (height > EPSILON) availableHeight / height else Float.MAX_VALUE,
            )
        }

        return constraints.settled(constraints.camera(center, targetScale))
    }

    fun zoomBy(factor: Float, anchor: Offset) {
        if (activeGestures > 0) return
        val constraints = constraints ?: return
        val target = camera.zoomed(camera.scale * factor, anchor, viewportSize)
        isAwaitingInitialFit = false
        setCamera(constraints.settled(target), animated = true)
    }

    private fun setCamera(target: MapCamera, animated: Boolean) {
        val resolved = constraints?.settled(target) ?: target
        if (!animated) {
            motion = null
            commit(resolved)
            return
        }
        val flight = MapCameraFlight(start = unbounded, target = resolved)
        val speed = flight.initialProgressSpeed(currentVelocity, zoomLengthPx)
        motion = Motion.Flight(flight, progress = 0f, progressSpeed = speed)
    }

    private val zoomLengthPx: Float
        get() = hypot(viewportSize.width, viewportSize.height) / 2f

    fun onPointerDown(): Boolean {
        edgeFeedback.reset()
        if (!isInFreeMotion) return false
        isHoldingCamera = true
        motion = null
        unbounded = camera
        return true
    }

    fun onGestureStart() {
        val isFirst = activeGestures == 0
        activeGestures++
        isAwaitingInitialFit = false
        isHoldingCamera = false
        if (isFirst) {
            motion = null
            unbounded = camera
        }
    }

    internal val gestureScale: Float get() = unbounded.scale

    fun onGesture(pan: Offset, zoom: Float, centroid: Offset) {
        var next = unbounded
        if (pan != Offset.Zero) next = next.panned(pan)
        if (zoom != 1f) next = next.zoomed(next.scale * zoom, centroid, viewportSize)
        commitBanded(next)
    }

    fun onGestureScale(scale: Float, anchor: Offset) {
        commitBanded(unbounded.zoomed(scale, anchor, viewportSize))
    }

    fun onGestureEnd(velocity: Offset) {
        activeGestures = (activeGestures - 1).coerceAtLeast(0)
        if (activeGestures > 0) return

        val constraints = constraints
        val speed = hypot(velocity.x, velocity.y)
        val restingSpeed = RESTING_SPEED_DP * density

        motion = when {
            speed <= restingSpeed || (constraints != null && constraints.isBeyondBounds(unbounded)) ->
                Motion.Settle(velocityOf(velocity, unbounded.scale))

            else -> Motion.Deceleration(velocity)
        }
    }

    fun onPointerRelease() {
        if (activeGestures > 0 || !isHoldingCamera) return
        isHoldingCamera = false
        val constraints = constraints ?: return
        if (constraints.isBeyondBounds(unbounded)) motion = Motion.Settle(MapCameraVelocity.Zero)
    }

    suspend fun run() {
        snapshotFlow { motion }.collectLatest { motion ->
            when (motion) {
                null -> edgeFeedback.reset()
                is Motion.Deceleration -> runDeceleration(motion.viewVelocity)
                is Motion.Settle -> runSpring(motion.velocity, SETTLE_RESPONSE, SETTLE_DAMPING)
                is Motion.Flight -> runFlight(motion)
            }
        }
    }

    private suspend fun runDeceleration(initial: Offset) {
        var velocity = initial
        var last = withFrameNanos { it }
        val restingSpeed = RESTING_SPEED_DP * density

        while (true) {
            val now = withFrameNanos { it }
            val elapsed = elapsedSeconds(last, now)
            last = now
            if (elapsed <= 0f) continue

            val damping = FRICTION_PER_MILLISECOND.pow(elapsed * 1000f)
            velocity = Offset(velocity.x * damping, velocity.y * damping)
            commitBanded(unbounded.panned(Offset(velocity.x * elapsed, velocity.y * elapsed)))

            val constraints = constraints
            if (constraints != null && constraints.isBeyondBounds(unbounded)) {
                motion = Motion.Settle(velocityOf(velocity, unbounded.scale))
                return
            }

            if (hypot(velocity.x, velocity.y) <= restingSpeed) {
                finish()
                return
            }
        }
    }

    private suspend fun runFlight(initial: Motion.Flight) {
        val flight = initial.flight
        val stiffness = (2f * PI.toFloat() / FLIGHT_RESPONSE).pow(2)
        val friction = 4f * PI.toFloat() * FLIGHT_DAMPING / FLIGHT_RESPONSE
        var progress = initial.progress
        var speed = initial.progressSpeed
        var last = withFrameNanos { it }
        val restingSpeed = RESTING_SPEED_DP * density

        while (true) {
            val now = withFrameNanos { it }
            val elapsed = elapsedSeconds(last, now)
            last = now
            if (elapsed <= 0f) continue

            var remaining = elapsed
            while (remaining > 0f) {
                val dt = min(SUBSTEP_SECONDS, remaining)
                remaining -= dt
                speed += (stiffness * (1f - progress) - friction * speed) * dt
                progress += speed * dt
            }
            initial.progress = progress
            initial.progressSpeed = speed

            commitBanded(flight.at(progress))

            val goal = flight.target
            val velocity = flight.velocityAt(progress, speed)
            val offset = hypot(
                (goal.center.x - unbounded.center.x) * unbounded.scale,
                (goal.center.y - unbounded.center.y) * unbounded.scale,
            )
            val pixelSpeed = hypot(velocity.x, velocity.y) * unbounded.scale
            if (
                offset < REST_OFFSET_PX && pixelSpeed < restingSpeed &&
                abs(goal.logScale - unbounded.logScale) < REST_LOG_SCALE &&
                abs(velocity.logScale) < REST_LOG_SPEED
            ) {
                commitBanded(goal)
                finish()
                return
            }
        }
    }

    private suspend fun runSpring(
        initialVelocity: MapCameraVelocity,
        response: Float,
        damping: Float,
    ) {
        val stiffness = (2f * PI.toFloat() / response).pow(2)
        val friction = 4f * PI.toFloat() * damping / response
        var velocity = initialVelocity
        var last = withFrameNanos { it }
        val restingSpeed = RESTING_SPEED_DP * density

        while (true) {
            val now = withFrameNanos { it }
            val elapsed = elapsedSeconds(last, now)
            last = now
            if (elapsed <= 0f) continue

            var position = unbounded
            var remaining = elapsed
            while (remaining > 0f) {
                val dt = min(SUBSTEP_SECONDS, remaining)
                remaining -= dt

                val goal = constraints?.settled(position) ?: position

                fun advance(value: Float, goalValue: Float, speed: Float): Pair<Float, Float> {
                    val acceleration = stiffness * (goalValue - value) - friction * speed
                    val newSpeed = speed + acceleration * dt
                    return (value + newSpeed * dt) to newSpeed
                }

                val (x, vx) = advance(position.center.x, goal.center.x, velocity.x)
                val (y, vy) = advance(position.center.y, goal.center.y, velocity.y)
                val (z, vz) = advance(position.logScale, goal.logScale, velocity.logScale)

                position = MapCamera.fromLog(Offset(x, y), z)
                velocity = MapCameraVelocity(vx, vy, vz)
            }

            commitBanded(position)

            val goal = constraints?.settled(unbounded) ?: unbounded
            val offset = hypot(
                (goal.center.x - unbounded.center.x) * unbounded.scale,
                (goal.center.y - unbounded.center.y) * unbounded.scale,
            )
            val speed = hypot(velocity.x, velocity.y) * unbounded.scale
            val zoomOffset = abs(goal.logScale - unbounded.logScale)

            if (
                offset < REST_OFFSET_PX && speed < restingSpeed &&
                zoomOffset < REST_LOG_SCALE && abs(velocity.logScale) < REST_LOG_SPEED
            ) {
                commitBanded(goal)
                finish()
                return
            }
        }
    }

    private fun finish() {
        val constraints = constraints
        if (constraints != null && constraints.isBeyondBounds(unbounded)) {
            motion = Motion.Settle(MapCameraVelocity.Zero)
            return
        }
        motion = null
    }

    private val currentVelocity: MapCameraVelocity
        get() = when (val motion = motion) {
            is Motion.Deceleration -> velocityOf(motion.viewVelocity, unbounded.scale)
            is Motion.Settle -> motion.velocity
            is Motion.Flight -> motion.flight.velocityAt(motion.progress, motion.progressSpeed)
            null -> MapCameraVelocity.Zero
        }

    private fun velocityOf(viewVelocity: Offset, scale: Float): MapCameraVelocity =
        MapCameraVelocity(-viewVelocity.x / scale, -viewVelocity.y / scale, 0f)

    private fun commit(resolved: MapCamera) {
        unbounded = resolved
        camera = resolved
    }

    private fun commitBanded(raw: MapCamera) {
        unbounded = raw
        val constraints = constraints
        if (constraints == null) {
            camera = raw
            return
        }
        camera = constraints.rubberBanded(raw)
        edgeFeedback.update(raw, constraints)
    }

    private fun elapsedSeconds(last: Long, now: Long): Float {
        val seconds = (now - last) / 1_000_000_000f
        return seconds.coerceIn(0f, MAXIMUM_FRAME_SECONDS)
    }

    private sealed interface Motion {
        class Deceleration(val viewVelocity: Offset) : Motion

        class Settle(val velocity: MapCameraVelocity) : Motion

        class Flight(
            val flight: MapCameraFlight,
            var progress: Float,
            var progressSpeed: Float,
        ) : Motion
    }

    private companion object {
        const val FRICTION_PER_MILLISECOND = 0.995f

        const val RESTING_SPEED_DP = 16f

        const val SETTLE_RESPONSE = 0.4f
        const val SETTLE_DAMPING = 1f

        const val FLIGHT_RESPONSE = 0.55f
        const val FLIGHT_DAMPING = 0.86f

        const val SUBSTEP_SECONDS = 1f / 240f
        const val MAXIMUM_FRAME_SECONDS = 1f / 30f

        const val REST_OFFSET_PX = 0.5f
        const val REST_LOG_SCALE = 0.002f
        const val REST_LOG_SPEED = 0.01f

        const val FIT_POINTS_PADDING_DP = 48f
        const val EPSILON = 1e-4f
    }
}

internal class MapCameraVelocity(val x: Float, val y: Float, val logScale: Float) {
    companion object {
        val Zero = MapCameraVelocity(0f, 0f, 0f)
    }
}

private class MapEdgeFeedback(private val onEdgeReached: () -> Unit) {
    private var horizontal = false
    private var vertical = false
    private var zoom = false

    fun update(camera: MapCamera, constraints: MapCameraConstraints) {
        val overshoot = constraints.overshoot(camera)
        val threshold = THRESHOLD_DP * constraints.density
        val log = camera.logScale

        val nextHorizontal = abs(overshoot.x) > threshold
        val nextVertical = abs(overshoot.y) > threshold
        val nextZoom = log < constraints.minimumLogScale - ZOOM_THRESHOLD ||
            log > constraints.maximumLogScale + ZOOM_THRESHOLD

        val crossed = (nextHorizontal && !horizontal) ||
            (nextVertical && !vertical) ||
            (nextZoom && !zoom)

        horizontal = nextHorizontal
        vertical = nextVertical
        zoom = nextZoom

        if (crossed) onEdgeReached()
    }

    fun reset() {
        horizontal = false
        vertical = false
        zoom = false
    }

    private companion object {
        const val THRESHOLD_DP = 6f

        const val ZOOM_THRESHOLD = 0.015f
    }
}
