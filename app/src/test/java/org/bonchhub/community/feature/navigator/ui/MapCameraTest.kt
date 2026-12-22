package org.bonchhub.community.feature.navigator.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.bonchhub.community.feature.navigator.ui.canvas.MapCamera
import org.bonchhub.community.feature.navigator.ui.canvas.MapCameraConstraints
import org.bonchhub.community.feature.navigator.ui.canvas.MapViewportInsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MapCameraTest {
    private val viewport = Size(1000f, 2000f)
    private val plan = Rect(0f, 0f, 1800f, 1800f)

    private fun constraints(
        insets: MapViewportInsets = MapViewportInsets(),
        density: Float = 1f,
    ) = MapCameraConstraints(plan, viewport, insets, density)

    @Test
    fun `zooming keeps the map point under the fingers`() {
        val camera = MapCamera(Offset(900f, 900f), scale = 1f)
        val anchor = Offset(250f, 400f)
        val before = camera.mapPoint(anchor, viewport)

        val zoomed = camera.zoomed(newScale = 3f, anchor = anchor, viewportSize = viewport)
        val after = zoomed.mapPoint(anchor, viewport)

        assertEquals(before.x, after.x, 0.01f)
        assertEquals(before.y, after.y, 0.01f)
    }

    @Test
    fun `a drag moves the map with the finger, not against it`() {
        val camera = MapCamera(Offset(900f, 900f), scale = 2f)
        val panned = camera.panned(Offset(100f, 0f))

        assertTrue(panned.center.x < camera.center.x)
        assertEquals(50f, camera.center.x - panned.center.x, 0.01f)
    }

    @Test
    fun `the scale is bounded, because zero would be NaN everywhere`() {
        assertTrue(MapCamera(Offset.Zero, scale = 0f).scale > 0f)
        assertTrue(MapCamera(Offset.Zero, scale = -5f).scale > 0f)
    }

    @Test
    fun `fitting the floor measures the part of the window that is free`() {
        val open = constraints()
        val covered = constraints(MapViewportInsets(bottom = 1400f))

        assertTrue(covered.fitScale < open.fitScale)
        assertEquals(
            (covered.freeRect.height - 32f) / plan.height,
            covered.fitScale,
            0.001f,
        )
    }

    @Test
    fun `centring puts a place in the middle of what can be seen`() {
        val covered = constraints(MapViewportInsets(bottom = 800f))
        val target = Offset(900f, 900f)

        val camera = covered.camera(target, scale = 2f)
        val onScreen = camera.viewPoint(target, viewport)

        assertEquals(covered.freeRect.center.y, onScreen.y, 0.5f)
    }

    @Test
    fun `a strip of controls is centred across, a sheet column beside the plan is centred around`() {
        val target = Offset(900f, 900f)

        val strip = constraints(MapViewportInsets(right = 72f))
        assertEquals(viewport.width / 2f, strip.camera(target, scale = 1f).viewPoint(target, viewport).x, 0.5f)

        val column = constraints(MapViewportInsets(left = 400f, right = 72f))
        assertEquals(column.freeRect.center.x, column.camera(target, scale = 1f).viewPoint(target, viewport).x, 0.5f)
    }

    @Test
    fun `the closest zoom follows the screen's own density`() {
        assertEquals(
            constraints(density = 1f).maximumScale * 3f,
            constraints(density = 3f).maximumScale,
            0.001f,
        )
    }

    @Test
    fun `the room the camera has opens continuously as the map is zoomed in`() {
        val covered = constraints(MapViewportInsets(bottom = 600f, right = 68f))

        var previous = covered.centerLimits(covered.fitScale)
        var scale = covered.fitScale
        while (scale < covered.maximumScale) {
            val next = covered.centerLimits(scale)
            assertTrue(
                "limits jumped at scale $scale",
                abs(next.left - previous.left) < 40f && abs(next.top - previous.top) < 40f,
            )
            previous = next
            scale *= 1.02f
        }
    }

    @Test
    fun `at the widest view the camera has exactly one place to be, and it is where centring puts it`() {
        val covered = constraints(MapViewportInsets(bottom = 600f, right = 68f))
        val limits = covered.centerLimits(covered.fitScale)
        val fit = covered.fitCamera

        assertEquals(0f, limits.width, 0.01f)
        assertEquals(0f, limits.height, 0.01f)
        assertEquals(limits.left, fit.center.x, 0.5f)
        assertEquals(limits.top, fit.center.y, 0.5f)
    }

    @Test
    fun `past the edge the map gives rather than stops, and never runs away`() {
        val open = constraints()
        val limits = open.centerLimits(1f)

        var previous = 0f
        for (overshoot in listOf(10f, 50f, 200f, 1000f, 10_000f)) {
            val banded = MapCameraConstraints.rubberBand(
                value = limits.right + overshoot,
                lower = limits.left,
                upper = limits.right,
                dimension = viewport.width,
            ) - limits.right

            assertTrue("the band went backwards", banded > previous)
            assertTrue("the band let go", banded < overshoot)
            assertTrue("the band is unbounded", banded < viewport.width)
            previous = banded
        }
    }

    @Test
    fun `a camera resting on the edge is not read as being outside it`() {
        val open = constraints()
        val settled = open.settled(MapCamera(Offset(-5000f, -5000f), scale = 4f))

        assertFalse(open.isBeyondBounds(settled))
        val overZoomed = MapCamera(settled.center, scale = open.maximumScale * 1.5f)
        assertTrue(open.isBeyondBounds(overZoomed))
    }
}
