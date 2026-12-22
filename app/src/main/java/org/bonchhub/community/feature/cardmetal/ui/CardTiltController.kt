package org.bonchhub.community.feature.cardmetal.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import org.bonchhub.community.feature.cardmetal.domain.CardTilt
import kotlinx.coroutines.channels.Channel

private val TAP_MILLIS = (CardTilt.TAP_DURATION * 1000).toLong()

internal class CardTiltController {
    private var _pose by mutableStateOf(CardTilt.Pose.Rest)

    val pose: CardTilt.Pose get() = _pose

    private val motion = CardTilt.Motion()
    private var touch: Offset? = null
    private var width = 0.0
    private var height = 0.0
    private var reduceMotion = false
    private val wake = Channel<Unit>(Channel.CONFLATED)

    suspend fun track(scope: PointerInputScope) = scope.awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        width = size.width.toDouble()
        height = size.height.toDouble()
        val slop = viewConfiguration.touchSlop
        val start = down.position
        var turning = false
        press(start)
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!turning) {
                    val far = (change.position - start).getDistance() > slop
                    val long = change.uptimeMillis - down.uptimeMillis > TAP_MILLIS
                    val second = event.changes.any { it.id != down.id && it.pressed }
                    turning = far || long || second
                }
                if (turning) event.changes.forEach { it.consume() }
                if (!change.pressed) break
                move(change.position)
            }
        } finally {
            release()
        }
    }

    private fun press(at: Offset) {
        touch = at
        wake.trySend(Unit)
    }

    private fun move(at: Offset) {
        touch = at
        wake.trySend(Unit)
    }

    private fun release() {
        touch = null
        wake.trySend(Unit)
    }

    private fun target(): CardTilt.Pose {
        val point = touch ?: return CardTilt.Pose.Rest
        return CardTilt.pressPose(point.x.toDouble(), point.y.toDouble(), width, height, reduceMotion)
    }

    private fun spring() = when {
        touch != null -> CardTilt.PressSpring
        reduceMotion -> CardTilt.CalmReturnSpring
        else -> CardTilt.ReturnSpring
    }

    suspend fun run(reduceMotion: () -> Boolean) {
        while (true) {
            wake.receive()
            var last = -1L
            while (true) {
                val moving = withFrameNanos { now ->
                    val dt = if (last < 0) 1.0 / 60 else (now - last) / 1e9
                    last = now
                    this.reduceMotion = reduceMotion()
                    val moving = motion.step(target(), spring(), dt)
                    _pose = motion.pose
                    moving
                }
                if (!moving) break
            }
        }
    }
}
