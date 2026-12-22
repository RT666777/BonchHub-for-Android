package org.bonchhub.community.feature.cardmetal.domain

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Double) = Vec3(x * s, y * s, z * s)
    operator fun div(s: Double) = Vec3(x / s, y / s, z / s)
    operator fun unaryMinus() = Vec3(-x, -y, -z)
    infix fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    val length: Double get() = sqrt(x * x + y * y + z * z)
    val maxAbs: Double get() = maxOf(abs(x), abs(y), abs(z))

    operator fun get(index: Int): Double = when (index) {
        0 -> x
        1 -> y
        else -> z
    }

    companion object {
        val Zero = Vec3(0.0, 0.0, 0.0)
    }
}

data class Quat(val w: Double, val x: Double, val y: Double, val z: Double) {
    operator fun times(o: Quat) = Quat(
        w * o.w - x * o.x - y * o.y - z * o.z,
        w * o.x + x * o.w + y * o.z - z * o.y,
        w * o.y - x * o.z + y * o.w + z * o.x,
        w * o.z + x * o.y - y * o.x + z * o.w,
    )

    operator fun unaryMinus() = Quat(-w, -x, -y, -z)

    val inverse: Quat get() = Quat(w, -x, -y, -z)

    val imagLength: Double get() = sqrt(x * x + y * y + z * z)

    fun normalized(): Quat {
        val n = sqrt(w * w + x * x + y * y + z * z)
        return if (n < 1e-12) Identity else Quat(w / n, x / n, y / n, z / n)
    }

    fun act(v: Vec3): Vec3 {
        val cx = y * v.z - z * v.y
        val cy = z * v.x - x * v.z
        val cz = x * v.y - y * v.x
        val ccx = y * cz - z * cy
        val ccy = z * cx - x * cz
        val ccz = x * cy - y * cx
        return Vec3(v.x + 2 * (w * cx + ccx), v.y + 2 * (w * cy + ccy), v.z + 2 * (w * cz + ccz))
    }

    val angle: Double get() = 2 * atan2(imagLength, abs(w))

    companion object {
        val Identity = Quat(1.0, 0.0, 0.0, 0.0)

        fun of(radians: Double, axis: Vec3): Quat {
            val s = sin(radians / 2)
            return Quat(cos(radians / 2), axis.x * s, axis.y * s, axis.z * s)
        }

        fun slerp(a: Quat, b: Quat, t: Double): Quat {
            var end = b
            var d = a.w * b.w + a.x * b.x + a.y * b.y + a.z * b.z
            if (d < 0) {
                end = -b
                d = -d
            }
            if (d > 0.9995) {
                return Quat(
                    a.w + (end.w - a.w) * t,
                    a.x + (end.x - a.x) * t,
                    a.y + (end.y - a.y) * t,
                    a.z + (end.z - a.z) * t,
                ).normalized()
            }
            val theta = acos(d.coerceIn(-1.0, 1.0))
            val s = sin(theta)
            val ka = sin((1 - t) * theta) / s
            val kb = sin(t * theta) / s
            return Quat(
                a.w * ka + end.w * kb,
                a.x * ka + end.x * kb,
                a.y * ka + end.y * kb,
                a.z * ka + end.z * kb,
            )
        }
    }
}
