package org.bonchhub.community.feature.cardmetal.domain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object CardProjection {
    fun homography(pose: CardTilt.Pose, width: Double, height: Double, pixelsPerDp: Double): FloatArray {
        val tx = pose.tiltX * PI / 180
        val ty = pose.tiltY * PI / 180
        val c0x = cos(tx)
        val c0z = -sin(tx)
        val sy = -sin(ty)
        val c1x = sy * sin(tx)
        val c1y = cos(ty)
        val c1z = sy * cos(tx)
        val d = CardTilt.PERSPECTIVE_DISTANCE * pixelsPerDp
        val sink = CardTilt.PRESS_DEPTH * pose.press * pixelsPerDp
        val cx = width / 2
        val cy = height / 2
        val g = -c0z / d
        val h = -c1z / d
        val i = (d + sink) / d
        val wc = g * cx + h * cy
        val a = c0x
        val b = c1x
        val e = c1y
        return floatArrayOf(
            (a + cx * g).toFloat(), (b + cx * h).toFloat(), (cx * i - a * cx - b * cy - cx * wc).toFloat(),
            (cy * g).toFloat(), (e + cy * h).toFloat(), (cy * i - e * cy - cy * wc).toFloat(),
            g.toFloat(), h.toFloat(), (i - wc).toFloat(),
        )
    }

    fun project(m: FloatArray, x: Double, y: Double): Pair<Double, Double> {
        val w = m[6] * x + m[7] * y + m[8]
        return (m[0] * x + m[1] * y + m[2]) / w to (m[3] * x + m[4] * y + m[5]) / w
    }

    class EdgeFrame(val rows: DoubleArray, val origin: Vec3, val light: Vec3)

    fun edgeFrame(pose: CardTilt.Pose, lightX: Double, lightY: Double, lightZ: Double): EdgeFrame {
        val a = -pose.tiltX * PI / 180
        val b = pose.tiltY * PI / 180
        val ca = cos(a)
        val sa = sin(a)
        val cb = cos(b)
        val sb = sin(b)
        val rows = doubleArrayOf(
            ca, 0.0, sa,
            -sb * -sa, cb, -sb * ca,
            cb * -sa, sb, cb * ca,
        )
        fun turn(x: Double, y: Double, z: Double) = Vec3(
            rows[0] * x + rows[1] * y + rows[2] * z,
            rows[3] * x + rows[4] * y + rows[5] * z,
            rows[6] * x + rows[7] * y + rows[8] * z,
        )
        val origin = turn(0.0, 0.0, CardTilt.PERSPECTIVE_DISTANCE + CardTilt.PRESS_DEPTH * pose.press)
        val light = turn(lightX, lightY, lightZ)
        return EdgeFrame(rows, origin, light / light.length)
    }
}
