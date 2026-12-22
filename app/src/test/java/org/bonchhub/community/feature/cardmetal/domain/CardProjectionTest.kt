package org.bonchhub.community.feature.cardmetal.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardProjectionTest {
    private val w = 1000.0
    private val h = 606.0
    private val density = 2.75

    private fun reference(pose: CardTilt.Pose, x: Double, y: Double): Pair<Double, Double> {
        val tx = pose.tiltX * PI / 180
        val ty = pose.tiltY * PI / 180
        var vx = x - w / 2
        var vy = y - h / 2
        var vz = 0.0
        val a = -ty
        val y1 = vy * cos(a) - vz * sin(a)
        val z1 = vy * sin(a) + vz * cos(a)
        vy = y1
        vz = z1
        val x2 = vx * cos(tx) + vz * sin(tx)
        val z2 = -vx * sin(tx) + vz * cos(tx)
        vx = x2
        vz = z2
        vz -= CardTilt.PRESS_DEPTH * pose.press * density
        val d = CardTilt.PERSPECTIVE_DISTANCE * density
        val k = d / (d - vz)
        return w / 2 + vx * k to h / 2 + vy * k
    }

    @Test
    fun `the homography is the edge shader's transform`() {
        val poses = listOf(
            CardTilt.Pose.Rest,
            CardTilt.Pose(22.0, 0.0, 1.0),
            CardTilt.Pose(0.0, -18.0, 1.0),
            CardTilt.Pose(14.0, 11.0, 0.6),
            CardTilt.Pose(-30.0, 20.0, 1.0),
        )
        for (pose in poses) {
            val m = CardProjection.homography(pose, w, h, density)
            for ((x, y) in listOf(0.0 to 0.0, w to 0.0, 0.0 to h, w to h, 300.0 to 200.0, w / 2 to h / 2)) {
                val (px, py) = CardProjection.project(m, x, y)
                val (rx, ry) = reference(pose, x, y)
                assertEquals("$pose x at ($x, $y)", rx, px, 0.01)
                assertEquals("$pose y at ($x, $y)", ry, py, 0.01)
            }
        }
    }

    @Test
    fun `pressing on the right takes the right edge away`() {
        val m = CardProjection.homography(CardTilt.pressPose(w, h / 2, w, h), w, h, density)
        val (rightTop, _) = CardProjection.project(m, w, 0.0)
        val (_, rightTopY) = CardProjection.project(m, w, 0.0)
        val (_, leftTopY) = CardProjection.project(m, 0.0, 0.0)
        assertTrue(rightTop < w)
        assertTrue(rightTopY > leftTopY)
    }

    @Test
    fun `at rest the card is where it lies`() {
        val m = CardProjection.homography(CardTilt.Pose.Rest, w, h, density)
        val (x, y) = CardProjection.project(m, 123.0, 456.0)
        assertTrue(abs(x - 123.0) < 1e-6 && abs(y - 456.0) < 1e-6)
    }

    @Test
    fun `the edge's frame is the edge shader's toCard`() {
        fun rotateY(v: Vec3, a: Double) = Vec3(v.x * cos(a) + v.z * sin(a), v.y, -v.x * sin(a) + v.z * cos(a))
        fun rotateX(v: Vec3, a: Double) = Vec3(v.x, v.y * cos(a) - v.z * sin(a), v.y * sin(a) + v.z * cos(a))
        for (pose in listOf(CardTilt.Pose(22.0, 0.0, 1.0), CardTilt.Pose(-13.0, 17.0, 0.4), CardTilt.Pose(0.0, -30.0, 1.0))) {
            val toCard = { v: Vec3 -> rotateX(rotateY(v, -pose.tiltX * PI / 180), pose.tiltY * PI / 180) }
            val frame = CardProjection.edgeFrame(pose, -0.3, -0.45, 0.75)
            val v = Vec3(0.7, -1.3, 2.1)
            val r = frame.rows
            val turned = Vec3(
                r[0] * v.x + r[1] * v.y + r[2] * v.z,
                r[3] * v.x + r[4] * v.y + r[5] * v.z,
                r[6] * v.x + r[7] * v.y + r[8] * v.z,
            )
            assertTrue((turned - toCard(v)).length < 1e-9)
            val eye = toCard(Vec3(0.0, 0.0, CardTilt.PERSPECTIVE_DISTANCE + CardTilt.PRESS_DEPTH * pose.press))
            assertTrue((frame.origin - eye).length < 1e-6)
            val light = toCard(Vec3(-0.3, -0.45, 0.75))
            assertTrue((frame.light - light / light.length).length < 1e-9)
        }
    }
}
