package org.bonchhub.community.feature.navigator.ui.canvas

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.exp

private const val DRAG_ZOOM_SPAN_DP = 450f

private const val ZOOM_IN_STEP = 2f
private const val ZOOM_OUT_STEP = 0.5f

internal suspend fun PointerInputScope.detectMapGestures(
    state: CampusMapState,
    onTap: (Offset) -> Unit,
) {
    val touchSlop = viewConfiguration.touchSlop
    val dragZoomSpan = DRAG_ZOOM_SPAN_DP * density

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)

        val caughtInFlight = state.onPointerDown()

        val outcome = trackTransform(state, down, touchSlop)
        state.onPointerRelease()

        if (outcome !is GestureOutcome.Tap || caughtInFlight) return@awaitEachGesture

        val second = awaitSecondDown(outcome.up)
        if (second == null) {
            onTap(outcome.up.position)
            return@awaitEachGesture
        }

        state.onPointerDown()
        val zoomed = trackDragZoom(state, second, touchSlop, dragZoomSpan)
        if (!zoomed) state.zoomBy(ZOOM_IN_STEP, second.position)
    }
}

private sealed interface GestureOutcome {
    class Tap(val up: PointerInputChange) : GestureOutcome

    data object Moved : GestureOutcome
}

private suspend fun AwaitPointerEventScope.trackTransform(
    state: CampusMapState,
    down: PointerInputChange,
    touchSlop: Float,
): GestureOutcome {
    val velocityTracker = VelocityTracker()
    velocityTracker.addPosition(down.uptimeMillis, down.position)

    var started = false
    var travelled = 0f
    var usedTwoFingers = false
    var lastCentroid = down.position
    var lastUp = down

    while (true) {
        val event = awaitPointerEvent()
        val pressed = event.changes.count { it.pressed }
        if (pressed > 1) usedTwoFingers = true

        val zoom = event.calculateZoom()
        val pan = event.calculatePan()
        val centroid = event.calculateCentroid(useCurrent = true)
        if (centroid != Offset.Unspecified) lastCentroid = centroid

        travelled += pan.getDistance()
        if (!started && (travelled > touchSlop || zoom != 1f)) {
            started = true
            state.onGestureStart()
        }

        if (started) {
            state.onGesture(pan = pan, zoom = zoom, centroid = lastCentroid)
            event.changes.forEach { if (it.positionChanged()) it.consume() }
        }

        event.changes.forEach { change ->
            if (change.pressed) {
                velocityTracker.addPosition(change.uptimeMillis, change.position)
            } else {
                lastUp = change
            }
        }

        if (event.changes.none { it.pressed }) break
    }

    if (started) {
        val velocity = velocityTracker.calculateVelocity()
        state.onGestureEnd(Offset(velocity.x, velocity.y))
        return GestureOutcome.Moved
    }

    if (usedTwoFingers) {
        state.zoomBy(ZOOM_OUT_STEP, lastCentroid)
        return GestureOutcome.Moved
    }

    return GestureOutcome.Tap(lastUp)
}

private suspend fun AwaitPointerEventScope.trackDragZoom(
    state: CampusMapState,
    down: PointerInputChange,
    touchSlop: Float,
    span: Float,
): Boolean {
    var started = false
    var initialScale = state.gestureScale
    val anchor = down.position

    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == down.id } ?: break
        if (!change.pressed) break

        val travel = change.position.y - down.position.y
        if (!started && abs(travel) > touchSlop) {
            started = true
            state.onGestureStart()
            initialScale = state.gestureScale
        }

        if (started) {
            state.onGestureScale(initialScale * exp(-travel / span), anchor)
            change.consume()
        }
    }

    if (started) state.onGestureEnd(Offset.Zero)
    return started
}

private suspend fun AwaitPointerEventScope.awaitSecondDown(
    firstUp: PointerInputChange,
): PointerInputChange? = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
    val minimumUptime = firstUp.uptimeMillis + viewConfiguration.doubleTapMinTimeMillis
    var change: PointerInputChange
    do {
        change = awaitFirstDown(requireUnconsumed = false)
    } while (change.uptimeMillis < minimumUptime)
    change
}
