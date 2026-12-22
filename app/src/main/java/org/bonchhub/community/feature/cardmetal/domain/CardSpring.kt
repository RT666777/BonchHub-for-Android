package org.bonchhub.community.feature.cardmetal.domain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

data class CardSpring(val response: Double, val dampingRatio: Double) {
    private val omega = 2 * PI / response

    fun step(value: Double, velocity: Double, target: Double, dt: Double): Pair<Double, Double> {
        if (dt <= 0) return value to velocity
        val x0 = value - target
        val v0 = velocity
        val zeta = dampingRatio
        val w = omega
        return when {
            zeta < 1 -> {
                val wd = w * sqrt(1 - zeta * zeta)
                val decay = exp(-zeta * w * dt)
                val a = x0
                val b = (v0 + zeta * w * x0) / wd
                val c = cos(wd * dt)
                val s = sin(wd * dt)
                val x = decay * (a * c + b * s)
                val v = decay * ((b * wd - zeta * w * a) * c - (a * wd + zeta * w * b) * s)
                target + x to v
            }
            zeta == 1.0 -> {
                val decay = exp(-w * dt)
                val b = v0 + w * x0
                val x = decay * (x0 + b * dt)
                val v = decay * (v0 - w * b * dt)
                target + x to v
            }
            else -> {
                val root = w * sqrt(zeta * zeta - 1)
                val r1 = -zeta * w + root
                val r2 = -zeta * w - root
                val c2 = (v0 - r1 * x0) / (r2 - r1)
                val c1 = x0 - c2
                val e1 = exp(r1 * dt)
                val e2 = exp(r2 * dt)
                target + c1 * e1 + c2 * e2 to c1 * r1 * e1 + c2 * r2 * e2
            }
        }
    }
}
