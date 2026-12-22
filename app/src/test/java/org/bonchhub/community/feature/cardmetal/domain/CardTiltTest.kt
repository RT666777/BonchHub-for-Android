package org.bonchhub.community.feature.cardmetal.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardTiltTest {
    private val w = 361.0
    private val h = 218.8
    private val cx = w / 2
    private val cy = h / 2
    private val frame60 = 1.0 / 60
    private val frame120 = 1.0 / 120

    private fun pose(x: Double, y: Double) = CardTilt.pressPose(x, y, w, h)
    private fun CardTilt.Pose.magnitude() = hypot(tiltX, tiltY)

    @Test
    fun `a press in the centre only sinks`() {
        val middle = pose(cx, cy)
        assertTrue(middle.magnitude() < 0.001)
        assertEquals(1.0, middle.press, 0.0)
    }

    @Test
    fun `the middle of an edge tilts along one axis, the pressed edge away`() {
        val right = pose(w, cy)
        assertEquals(CardTilt.MAX_TILT, right.tiltX, 0.001)
        assertEquals(0.0, right.tiltY, 0.001)
        val bottom = pose(cx, h)
        assertEquals(CardTilt.MAX_TILT, bottom.tiltY, 0.001)
        assertTrue(pose(0.0, cy).tiltX < 0 && pose(cx, 0.0).tiltY < 0)
    }

    @Test
    fun `a corner tilts along the diagonal and never past the limit`() {
        for ((x, y) in listOf(0.0 to 0.0, w to 0.0, 0.0 to h, w to h)) {
            val p = pose(x, y)
            assertEquals(abs(p.tiltX), abs(p.tiltY), 0.001)
            assertEquals(CardTilt.MAX_TILT, p.magnitude(), 0.001)
            assertEquals(x > cx, p.tiltX > 0)
            assertEquals(y > cy, p.tiltY > 0)
        }
        var worst = 0.0
        var x = 0.0
        while (x <= w) {
            var y = 0.0
            while (y <= h) {
                worst = maxOf(worst, pose(x, y).magnitude())
                y += 10
            }
            x += 10
        }
        assertTrue(worst <= CardTilt.MAX_TILT + 0.001)
    }

    @Test
    fun `past the edge the tilt keeps growing without a kink and stays under the ceiling`() {
        val insideStep = pose(w, cy).magnitude() - pose(w - 1, cy).magnitude()
        var previous = CardTilt.MAX_TILT
        var firstStep = 0.0
        for (offset in 1..2000) {
            val value = pose(w + offset, cy).magnitude()
            val step = value - previous
            if (offset == 1) firstStep = step
            assertTrue("grows at $offset", step > 0)
            previous = value
        }
        assertEquals(insideStep, firstStep, 0.01)
        assertTrue(pose(w + 60, cy).magnitude() > CardTilt.MAX_TILT + 3)
        assertTrue(previous < CardTilt.CEILING_TILT && previous > CardTilt.CEILING_TILT - 0.5)
        assertTrue(pose(cx, h + 400).magnitude() < CardTilt.CEILING_TILT)
    }

    @Test
    fun `a finger drawn in a circle rolls the card without steps`() {
        var jump = 0.0
        var last = pose(cx + 100, cy)
        for (step in 1..360) {
            val a = step * PI / 180
            val p = pose(cx + 100 * cos(a), cy + 60 * sin(a))
            jump = maxOf(jump, hypot(p.tiltX - last.tiltX, p.tiltY - last.tiltY))
            last = p
        }
        assertTrue("$jump", jump < 0.3)
    }

    @Test
    fun `with animations off the tilt is halved and has a lower ceiling`() {
        val calm = CardTilt.pressPose(w, cy, w, h, reduceMotion = true)
        assertEquals(CardTilt.REDUCED_MAX_TILT, calm.magnitude(), 0.001)
        val far = CardTilt.pressPose(w + 2000, cy, w, h, reduceMotion = true)
        assertTrue(far.magnitude() < CardTilt.REDUCED_CEILING_TILT)
    }

    @Test
    fun `the plate's edge reads at the limit and is no brick`() {
        val shrink = 1 - CardTilt.PERSPECTIVE_DISTANCE / (CardTilt.PERSPECTIVE_DISTANCE + CardTilt.PRESS_DEPTH)
        assertTrue(shrink > 0.003 && shrink < 0.02)
        val side = CardTilt.visibleEdge(CardTilt.MAX_TILT, w / 2)
        val top = CardTilt.visibleEdge(CardTilt.MAX_TILT, h / 2)
        val corner = CardTilt.visibleEdge(CardTilt.MAX_TILT / sqrt(2.0), h / 2)
        assertTrue("$side…$top", side >= 1.2 && top <= 2.5)
        assertTrue("$corner", corner >= 1.0)
        assertTrue(CardTilt.THICKNESS / w < 0.02)
        assertTrue(CardTilt.visibleEdge(12.0, w / 2) < 0.7)
    }

    private data class Release(val overshoots: Int, val peak: Double, val settle: Double, val firstStep: Double)

    private fun release(from: CardTilt.Pose, spring: CardSpring, frame: Double): Release {
        val motion = CardTilt.Motion()
        repeat(240) { motion.step(from, CardTilt.PressSpring, frame) }
        var overshoots = 0
        var sign = if (from.tiltX >= 0) 1.0 else -1.0
        var peak = 0.0
        var time = 0.0
        var firstStep = 0.0
        val start = motion.pose.tiltX
        for (index in 0 until 600) {
            val moving = motion.step(CardTilt.Pose.Rest, spring, frame)
            time += frame
            if (index == 0) firstStep = abs(motion.pose.tiltX - start)
            val x = motion.pose.tiltX
            if (x * sign < -0.05) {
                overshoots += 1
                sign = -sign
            }
            if ((x < 0) != (from.tiltX < 0)) peak = maxOf(peak, abs(x))
            if (!moving) break
        }
        return Release(overshoots, peak, time, firstStep)
    }

    @Test
    fun `released, the card comes back with one small overshoot and no jerk`() {
        val pressed = pose(w, cy)
        val back = release(pressed, CardTilt.ReturnSpring, frame120)
        assertEquals(1, back.overshoots)
        assertTrue("${back.peak}", back.peak < pressed.magnitude() * 0.06)
        assertTrue("${back.settle}", back.settle < 1.2)
        assertTrue("${back.firstStep}", back.firstStep < pressed.magnitude() * 0.05)
        assertEquals(0, release(pressed, CardTilt.CalmReturnSpring, frame60).overshoots)
    }

    @Test
    fun `a press answers at once and without overshoot`() {
        val pressed = pose(w, cy)
        val press = CardTilt.Motion()
        var time = 0.0
        var overshoot = 0.0
        var at100 = 0.0
        while (time < 0.6) {
            press.step(pressed, CardTilt.PressSpring, frame120)
            time += frame120
            overshoot = maxOf(overshoot, press.pose.tiltX - pressed.tiltX)
            if (abs(time - 0.1) < frame120 / 2) at100 = press.pose.tiltX
        }
        assertTrue("$at100", at100 > pressed.tiltX * 0.66)
        assertTrue("$overshoot", overshoot < 0.01)
    }

    @Test
    fun `the spring carries the finger's speed past the release`() {
        val motion = CardTilt.Motion()
        var x = cx
        repeat(20) {
            x += 6
            motion.step(pose(x, cy), CardTilt.PressSpring, frame60)
        }
        val before = motion.pose.tiltX
        assertTrue(motion.velocity.tiltX > 0)
        motion.step(CardTilt.Pose.Rest, CardTilt.ReturnSpring, frame60)
        assertTrue(motion.pose.tiltX > before - 0.1)

        val stuck = CardTilt.Motion()
        val pressed = pose(w, cy)
        repeat(240) { stuck.step(pressed, CardTilt.PressSpring, frame60) }
        stuck.step(CardTilt.Pose.Rest, CardTilt.ReturnSpring, 0.5)
        assertTrue(abs(stuck.pose.tiltX) <= pressed.magnitude())
    }

    @Test
    fun `one step of a sixtieth lands where two of a hundred-and-twentieth do`() {
        val (a, va) = CardTilt.ReturnSpring.step(10.0, 3.0, 0.0, frame60)
        val (b1, vb1) = CardTilt.ReturnSpring.step(10.0, 3.0, 0.0, frame120)
        val (b, vb) = CardTilt.ReturnSpring.step(b1, vb1, 0.0, frame120)
        assertEquals(a, b, 1e-9)
        assertEquals(va, vb, 1e-9)
    }

    @Test
    fun `the shadow lies under the raised edge`() {
        val pressed = CardTilt.Pose(tiltX = CardTilt.MAX_TILT, press = 1.0)
        assertEquals(CardTilt.PRESS_SHADOW_OPACITY, pressed.shadowOpacity, 1e-4)
        assertTrue(pressed.shadowOffsetX < 0)
        assertEquals(0.0, CardTilt.Pose(press = 1.0).shadowOpacity, 0.0)
        assertEquals(0.0, CardTilt.Pose.Rest.shadowOpacity, 0.0)
    }

    private fun highlight(light: CardTilt.Light, x: Double, y: Double): Double {
        val p = Vec3(x - w / 2, h / 2 - y, 0.0)
        val v = p - light.eye
        val view = v / v.length
        val r = Vec3(view.x, view.y, -view.z)
        var keep = 1.0
        CardTilt.Room.forEachIndexed { i, lamp ->
            val e = r - light.lamps[i]
            val s = lamp.size * PI / 180
            keep *= 1 - exp(-(e dot e) / (2 * s * s)) * lamp.power
        }
        return 1 - keep
    }

    private fun brightest(light: CardTilt.Light): Double {
        var best = 0.0
        for (j in 0..20) for (i in 0..30) best = maxOf(best, highlight(light, w * i / 30, h * j / 20))
        return best
    }

    @Test
    fun `at rest the key light comes from above left and only touches the corner`() {
        val rest = CardTilt.Light.Rest
        assertEquals(1.0, hypot(rest.directionX, rest.directionY), 0.001)
        assertTrue(rest.directionX < 0 && rest.directionY < 0)
        val corner = highlight(rest, 0.0, 0.0)
        assertTrue("$corner", corner > 0.25 && corner < 0.75)
        assertTrue(highlight(rest, cx, cy) < 0.15)
    }

    @Test
    fun `a tilt in any direction brings a highlight onto the card`() {
        for (degrees in listOf(4.0, 8.0)) {
            for (step in 0 until 8) {
                val a = step * PI / 4
                val peak = brightest(CardTilt.light(degrees * cos(a), degrees * sin(a)))
                assertTrue("$degrees° at ${step * 45}°: $peak", peak > 0.45)
            }
        }
    }

    @Test
    fun `one pose is one light and it moves without jumps`() {
        assertEquals(CardTilt.light(-5.0, -5.0), CardTilt.light(-5.0, -5.0))
        var jump = 0.0
        var previous = highlight(CardTilt.light(-20.0, 0.0), cx, cy)
        var x = -19.9
        while (x <= 20) {
            val v = highlight(CardTilt.light(x, 0.0), cx, cy)
            jump = maxOf(jump, abs(v - previous))
            previous = v
            x += 0.1
        }
        assertTrue("$jump", jump < 0.06)
    }

    @Test
    fun `the foil is grey at rest and full with a strong tilt`() {
        assertEquals(0.0, CardTilt.Light.Rest.vivid, 0.0)
        assertEquals(1.0, CardTilt.light(16.0, 0.0).vivid, 0.0)
    }

    @Test
    fun `finger and phone are one law and add up`() {
        val press = CardTilt.pressPose(w, cy, w, h)
        assertEquals(
            CardTilt.light(press.tiltX, press.tiltY),
            CardTilt.light(CardTilt.combine(Vec3.Zero, CardTilt.MAX_TILT, 0.0)),
        )
        val both = CardTilt.combine(CardTilt.rotation(5.0, 0.0), 5.0, 0.0)
        assertEquals(10.0, both.y, 0.001)
    }

    private fun rate(x: Double = 0.0, y: Double = 0.0) = Vec3(x * PI / 180, y * PI / 180, 0.0)

    private class Phone {
        var attitude = CardTilt.quaternion(Vec3(17.0, -40.0, 63.0))
        val orientation = CardTilt.Orientation().also { it.ingest(attitude, 0.0) }

        fun turn(rate: Vec3, dt: Double) {
            val speed = rate.length
            if (speed > 1e-12) attitude = (attitude * Quat.of(speed * dt, rate / speed)).normalized()
            orientation.ingest(attitude, dt)
        }
    }

    private fun Phone.turnFor(rate: Vec3, seconds: Double) {
        repeat((seconds * 60).roundToInt()) { turn(rate, frame60) }
    }

    @Test
    fun `a still phone has no turn`() {
        val still = Phone()
        still.turnFor(rate(), 2.0)
        assertTrue(still.orientation.vector.length < 1e-9)
    }

    @Test
    fun `turning the right edge away is a tilt to the right and the same light as a finger's`() {
        val turned = Phone()
        turned.turnFor(rate(y = 100.0), 0.1)
        val v = turned.orientation.vector
        assertEquals(10.0, v.y, 0.2)
        assertEquals(0.0, v.x, 0.001)
        val a = CardTilt.light(v)
        val b = CardTilt.light(v.y, 0.0)
        assertEquals(a.eye.x, b.eye.x, 0.5)
        assertEquals(a.vivid, b.vivid, 0.01)
    }

    @Test
    fun `held at an angle the highlight stays, and turned back it is at rest`() {
        val phone = Phone()
        phone.turnFor(rate(y = 100.0), 0.1)
        val held = phone.orientation.vector
        phone.turnFor(rate(), 10.0)
        assertTrue((phone.orientation.vector - held).length < 0.001)
        phone.turnFor(rate(y = -100.0), 0.1)
        assertTrue(phone.orientation.vector.length < 0.2)
    }

    @Test
    fun `rocking twenty times leaves no accumulated error`() {
        val phone = Phone()
        repeat(20) {
            phone.turnFor(rate(x = 60.0, y = -90.0), 0.2)
            phone.turnFor(rate(x = -60.0, y = 90.0), 0.2)
        }
        assertTrue(phone.orientation.vector.length < 0.3)
    }

    @Test
    fun `admired at 20 degrees for long, rest does not move`() {
        val phone = Phone()
        phone.turnFor(rate(x = -200.0), 0.1)
        phone.turnFor(rate(), 15.0)
        assertEquals(-20.0, phone.orientation.vector.x, 0.3)
    }

    @Test
    fun `settled in a new pose, rest moves there smoothly after a pause`() {
        val phone = Phone()
        phone.turnFor(rate(x = -450.0), 0.1)
        phone.turnFor(rate(), 1.5)
        assertEquals(-45.0, phone.orientation.vector.x, 0.3)
        val series = mutableListOf<Double>()
        repeat(60 * 5) {
            phone.turn(rate(), frame60)
            series += phone.orientation.vector.length
        }
        assertTrue("${series.last()}", series.last() < 0.01)
        assertTrue(series.zipWithNext().all { (a, b) -> a >= b - 1e-9 })
    }

    @Test
    fun `sensor noise at rest stays under the deadband`() {
        val phone = Phone()
        var worst = 0.0
        for (i in 0 until 600) {
            phone.turn(rate(x = 0.15 * sin(i * 1.7), y = 0.15 * cos(i * 2.3)), frame60)
            worst = maxOf(worst, phone.orientation.vector.length)
        }
        assertTrue("$worst", worst < CardTilt.LIGHT_DEADBAND)
    }

    @Test
    fun `the light catches up without overshoot or jelly and stops`() {
        val follower = CardTilt.LightFollower()
        var overshoot = 0.0
        var reached90: Double? = null
        var time = 0.0
        val goal = Vec3(0.0, 10.0, 0.0)
        while (follower.step(goal, frame120)) {
            time += frame120
            overshoot = maxOf(overshoot, follower.rotation.y - 10)
            if (reached90 == null && follower.rotation.y >= 9) reached90 = time
            if (time > 3) break
        }
        assertTrue(overshoot <= 0.001)
        assertTrue("$reached90", (reached90 ?: 9.0) > 0.1 && (reached90 ?: 9.0) < 0.4)
        assertTrue("$time", time < 1.5)
    }

    @Test
    fun `a hand's tremor fades on the screen`() {
        val tremor = CardTilt.LightFollower()
        var amplitude = 0.0
        for (i in 0 until 240) {
            val t = i * frame120
            tremor.step(Vec3(0.0, 0.3 * sin(2 * PI * 8 * t), 0.0), frame120)
            if (i > 120) amplitude = maxOf(amplitude, abs(tremor.rotation.y))
        }
        assertTrue("$amplitude", amplitude < 0.15)
    }

    @Test
    fun `a turned screen maps the phone's axes as remapCoordinateSystem does`() {
        val v = Vec3(1.0, 2.0, 3.0)
        assertEquals(v, CardTilt.toScreenAxes(v, 0))
        assertEquals(Vec3(2.0, -1.0, 3.0), CardTilt.toScreenAxes(v, 1))
        assertEquals(Vec3(-1.0, -2.0, 3.0), CardTilt.toScreenAxes(v, 2))
        assertEquals(Vec3(-2.0, 1.0, 3.0), CardTilt.toScreenAxes(v, 3))
    }

    @Test
    fun `the seed is iOS's FNV-1a and differs between owners`() {
        assertEquals(0f, CardTilt.seed(null), 0f)
        assertEquals(0f, CardTilt.seed(""), 0f)
        val a = CardTilt.seed("123456789")
        assertEquals(a, CardTilt.seed("123456789"), 0f)
        assertTrue(a > 0f && a < 1f)
        assertTrue(a != CardTilt.seed("987654321"))
        assertEquals(345f / 1009f + 0.0005f, CardTilt.seed("a"), 1e-7f)
    }
}
