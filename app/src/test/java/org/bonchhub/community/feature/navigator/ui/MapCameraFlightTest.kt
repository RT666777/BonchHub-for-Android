package org.bonchhub.community.feature.navigator.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.bonchhub.community.feature.navigator.ui.canvas.MapCamera
import org.bonchhub.community.feature.navigator.ui.canvas.MapCameraConstraints
import org.bonchhub.community.feature.navigator.ui.canvas.MapCameraFlight
import org.bonchhub.community.feature.navigator.ui.canvas.MapCameraVelocity
import org.bonchhub.community.feature.navigator.ui.canvas.MapViewportInsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class MapCameraFlightTest {
    private val viewport = Size(1000f, 2000f)
    private val plan = Rect(0f, 0f, 1800f, 1800f)
    private val constraints = MapCameraConstraints(plan, viewport, MapViewportInsets(bottom = 900f, right = 68f))

    private val hall = constraints.settled(constraints.camera(Offset(900f, 900f), constraints.fitScale * 1.6f))

    private val room = Offset(140f, 160f)
    private val roomCamera = constraints.settled(constraints.camera(room, constraints.maximumScale))

    private val steps = (0..200).map { it / 200f }

    @Test
    fun `the room only ever comes closer to where it lands, never runs off first`() {
        val flight = MapCameraFlight(hall, roomCamera)
        val landing = roomCamera.viewPoint(room, viewport)

        var previous = Float.MAX_VALUE
        steps.forEach { progress ->
            val at = flight.at(progress).viewPoint(room, viewport)
            val distance = hypot(at.x - landing.x, at.y - landing.y)
            assertTrue("the room moved away at $progress: $distance > $previous", distance <= previous + 0.01f)
            previous = distance
        }
        assertEquals(0f, previous, 0.5f)
    }

    @Test
    fun `every camera on the way is one the map may hold, so the rubber band never bends the path`() {
        val flight = MapCameraFlight(hall, roomCamera)
        steps.forEach { progress ->
            val camera = flight.at(progress)
            val overshoot = constraints.overshoot(camera)
            assertTrue(
                "outside the bounds at $progress by $overshoot",
                hypot(overshoot.x, overshoot.y) < 1f,
            )
        }
    }

    @Test
    fun `a double tap's point stays under the finger the whole way`() {
        val anchor = Offset(300f, 500f)
        val start = MapCamera(Offset(900f, 900f), scale = 0.8f)
        val target = start.zoomed(start.scale * 2f, anchor, viewport)
        val flight = MapCameraFlight(start, target)
        val pinned = start.mapPoint(anchor, viewport)

        steps.forEach { progress ->
            val at = flight.at(progress).viewPoint(pinned, viewport)
            assertEquals(anchor.x, at.x, 0.05f)
            assertEquals(anchor.y, at.y, 0.05f)
        }
    }

    @Test
    fun `without a change of scale it is a plain pan at an even pace`() {
        val start = MapCamera(Offset(400f, 400f), scale = 2f)
        val target = MapCamera(Offset(1400f, 900f), scale = 2f)
        val flight = MapCameraFlight(start, target)

        val half = flight.at(0.5f)
        assertEquals(900f, half.center.x, 0.01f)
        assertEquals(650f, half.center.y, 0.01f)
        assertEquals(2f, half.scale, 1e-4f)
    }

    @Test
    fun `it ends exactly at the target`() {
        val end = MapCameraFlight(hall, roomCamera).at(1f)
        assertEquals(roomCamera.center.x, end.center.x, 0.01f)
        assertEquals(roomCamera.center.y, end.center.y, 0.01f)
        assertEquals(roomCamera.scale, end.scale, roomCamera.scale * 1e-4f)
    }

    @Test
    fun `the velocity it reports is the path's own`() {
        val flight = MapCameraFlight(hall, roomCamera)
        val progress = 0.4f
        val step = 1e-3f
        val before = flight.at(progress - step)
        val after = flight.at(progress + step)
        val velocity = flight.velocityAt(progress, progressSpeed = 1f)

        assertEquals((after.center.x - before.center.x) / (2 * step), velocity.x, 1f)
        assertEquals((after.center.y - before.center.y) / (2 * step), velocity.y, 1f)
        assertEquals((after.logScale - before.logScale) / (2 * step), velocity.logScale, 1e-2f)
    }

    @Test
    fun `a flight replaced on the way carries on at its speed rather than stopping dead`() {
        val first = MapCameraFlight(hall, roomCamera)
        val midway = first.at(0.3f)
        val moving = first.velocityAt(0.3f, progressSpeed = 2f)

        val second = MapCameraFlight(midway, roomCamera)
        val speed = second.initialProgressSpeed(moving, zoomLengthPx = 1100f)
        assertTrue("expected to carry on, got $speed", speed > 0.5f)

        val away = MapCameraVelocity(-moving.x, -moving.y, -moving.logScale)
        assertEquals(0f, second.initialProgressSpeed(away, zoomLengthPx = 1100f), 0f)
    }
}
