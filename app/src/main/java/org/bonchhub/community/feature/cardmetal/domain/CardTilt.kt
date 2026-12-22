package org.bonchhub.community.feature.cardmetal.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object CardTilt {
    const val MAX_TILT = 22.0
    const val REDUCED_MAX_TILT = 11.0
    const val CEILING_TILT = 34.0
    const val REDUCED_CEILING_TILT = 17.0
    const val PRESS_DEPTH = 12.0
    const val THICKNESS = 5.75
    const val PERSPECTIVE_DISTANCE = 1500.0
    const val TAP_DURATION = 0.35

    const val PRESS_SHADOW_OPACITY = 0.16
    const val PRESS_SHADOW_RADIUS = 16.0
    const val PRESS_SHADOW_SHIFT = 7.0

    val ReturnSpring = CardSpring(response = 0.5, dampingRatio = 0.72)
    val CalmReturnSpring = CardSpring(response = 0.5, dampingRatio = 1.0)
    val PressSpring = CardSpring(response = 0.13, dampingRatio = 1.0)

    data class Pose(val tiltX: Double = 0.0, val tiltY: Double = 0.0, val press: Double = 0.0) {
        fun scaled(strength: Double) = Pose(tiltX * strength, tiltY * strength, press * strength)

        val tiltAmount: Double get() = min(1.0, hypot(tiltX, tiltY) / MAX_TILT)

        val shadowOffsetX: Double get() = -tiltX * PRESS_SHADOW_SHIFT / MAX_TILT
        val shadowOffsetY: Double
            get() = PRESS_SHADOW_SHIFT * tiltAmount - tiltY * PRESS_SHADOW_SHIFT / MAX_TILT
        val shadowOpacity: Double get() = PRESS_SHADOW_OPACITY * tiltAmount

        companion object {
            val Rest = Pose()
        }
    }

    fun pressPose(x: Double, y: Double, width: Double, height: Double, reduceMotion: Boolean = false): Pose {
        if (width <= 0 || height <= 0) return Pose(press = 1.0)
        val nx = (x - width / 2) / (width / 2)
        val ny = (y - height / 2) / (height / 2)
        val reach = hypot(nx, ny)
        if (reach <= 0) return Pose(press = 1.0)
        val edge = if (reduceMotion) REDUCED_MAX_TILT else MAX_TILT
        val ceiling = if (reduceMotion) REDUCED_CEILING_TILT else CEILING_TILT
        val inside = edge * min(reach, 1.0)
        val past = max(abs(nx), abs(ny)) - 1
        val degrees = overdrag(inside, past, edge, ceiling)
        return Pose(tiltX = nx / reach * degrees, tiltY = ny / reach * degrees, press = 1.0)
    }

    fun overdrag(inside: Double, past: Double, edge: Double, ceiling: Double): Double {
        if (past <= 0 || ceiling <= inside) return inside
        val spare = ceiling - inside
        return inside + spare * (1 - exp(-past * edge / spare))
    }

    fun visibleEdge(degrees: Double, distance: Double): Double =
        THICKNESS * (sin(degrees * PI / 180) - distance / PERSPECTIVE_DISTANCE)

    data class Lamp(val azimuth: Double, val elevation: Double, val size: Double, val power: Double) {
        val direction: Vec3
            get() {
                val a = azimuth * PI / 180
                val e = elevation * PI / 180
                return Vec3(sin(a) * cos(e), sin(e), cos(a) * cos(e))
            }
    }

    val Room: List<Lamp> = listOf(
        Lamp(azimuth = -17.0, elevation = 13.0, size = 5.0, power = 1.0),
        Lamp(azimuth = 3.0, elevation = 19.0, size = 5.0, power = 0.8),
        Lamp(azimuth = 17.0, elevation = 15.0, size = 2.2, power = 0.95),
        Lamp(azimuth = 21.0, elevation = -1.0, size = 4.5, power = 0.85),
        Lamp(azimuth = 14.0, elevation = -16.0, size = 4.0, power = 0.7),
        Lamp(azimuth = -4.0, elevation = -19.0, size = 5.5, power = 0.7),
        Lamp(azimuth = -22.0, elevation = -9.0, size = 4.5, power = 0.75),
    )

    const val LAMP_COUNT = 7

    const val REFLECTION_DISTANCE = 800.0

    private const val REST_LIGHT_X = -0.55
    private const val REST_LIGHT_Y = -0.83
    const val VIVID_ANGLE = 9.0

    data class Light(
        val eye: Vec3,
        val up: Vec3,
        val lamps: List<Vec3>,
        val directionX: Double,
        val directionY: Double,
        val vivid: Double,
    ) {
        companion object {
            val Rest: Light = light(Vec3.Zero)
        }
    }

    fun light(rotation: Vec3): Light {
        val inverse = quaternion(rotation).inverse
        val lamps = Room.map { inverse.act(it.direction) }
        val key = lamps[0]
        val flat = hypot(key.x, key.y)
        val dx: Double
        val dy: Double
        if (flat > 0.001) {
            dx = key.x / flat
            dy = -key.y / flat
        } else {
            dx = REST_LIGHT_X
            dy = REST_LIGHT_Y
        }
        return Light(
            eye = inverse.act(Vec3(0.0, 0.0, REFLECTION_DISTANCE)),
            up = inverse.act(Vec3(0.0, 1.0, 0.0)),
            lamps = lamps,
            directionX = dx,
            directionY = dy,
            vivid = smoothstep(rotation.length / VIVID_ANGLE),
        )
    }

    fun light(tiltX: Double, tiltY: Double): Light = light(rotation(tiltX, tiltY))

    fun rotation(tiltX: Double, tiltY: Double) = Vec3(tiltY, tiltX, 0.0)

    fun combine(device: Vec3, tiltX: Double, tiltY: Double): Vec3 =
        rotationVector(quaternion(device) * quaternion(rotation(tiltX, tiltY)))

    fun quaternion(vector: Vec3): Quat {
        val degrees = vector.length
        if (degrees <= 1e-9) return Quat.Identity
        return Quat.of(degrees * PI / 180, vector / degrees)
    }

    fun rotationVector(q: Quat): Vec3 {
        val p = if (q.w < 0) -q else q
        val s = p.imagLength
        if (s <= 1e-12) return Vec3.Zero
        val angle = 2 * atan2(s, p.w)
        return Vec3(p.x, p.y, p.z) / s * (angle * 180 / PI)
    }

    fun smoothstep(t: Double): Double {
        val x = t.coerceIn(0.0, 1.0)
        return x * x * (3 - 2 * x)
    }

    const val STILL_SPEED = 0.12
    const val RECENTER_DELAY = 2.0
    const val RECENTER_ANGLE = 30.0
    const val RECENTER_GLIDE = 0.6
    const val LIGHT_DEADBAND = 0.08
    val LightSpring = CardSpring(response = 0.18, dampingRatio = 1.0)

    class Orientation {
        var rotation: Quat = Quat.Identity
            private set
        private var reference: Quat? = null
        private var last: Quat? = null
        private var speed = 0.0
        private var stillTime = 0.0
        private var recentering = false

        val vector: Vec3 get() = rotationVector(rotation)

        fun ingest(attitude: Quat, deltaTime: Double) {
            val reference = reference
            val previous = last
            last = attitude
            if (reference == null || previous == null) {
                this.reference = attitude
                return
            }
            rotation = (reference.inverse * attitude).normalized()
            val dt = deltaTime.coerceIn(0.0, 0.1)
            if (dt <= 0) return

            val magnitude = (previous.inverse * attitude).angle / deltaTime.coerceAtLeast(1e-6)
            speed += (magnitude - speed) * (1 - exp(-dt / 0.25))
            val still = speed < STILL_SPEED
            stillTime = if (still) stillTime + dt else 0.0
            if (!recentering && stillTime >= RECENTER_DELAY && vector.length > RECENTER_ANGLE) {
                recentering = true
            }
            if (!recentering) return
            if (!still) {
                recentering = false
                return
            }
            rotation = Quat.slerp(rotation, Quat.Identity, 1 - exp(-dt / RECENTER_GLIDE))
            if (vector.length < 0.2) {
                rotation = Quat.Identity
                recentering = false
            }
            this.reference = attitude * rotation.inverse
        }
    }

    class LightFollower {
        var rotation: Vec3 = Vec3.Zero
            private set
        var velocity: Vec3 = Vec3.Zero
            private set

        fun step(target: Vec3, deltaTime: Double): Boolean {
            val dt = deltaTime.coerceIn(0.0, 1.0 / 30.0)
            if (dt > 0) {
                val (x, vx) = LightSpring.step(rotation.x, velocity.x, target.x, dt)
                val (y, vy) = LightSpring.step(rotation.y, velocity.y, target.y, dt)
                val (z, vz) = LightSpring.step(rotation.z, velocity.z, target.z, dt)
                rotation = Vec3(x, y, z)
                velocity = Vec3(vx, vy, vz)
            }
            if ((rotation - target).maxAbs < 0.01 && velocity.maxAbs < 0.05) {
                rotation = target
                velocity = Vec3.Zero
                return false
            }
            return true
        }

        fun reset() {
            rotation = Vec3.Zero
            velocity = Vec3.Zero
        }
    }

    fun toScreenAxes(v: Vec3, quarterTurns: Int): Vec3 = when (((quarterTurns % 4) + 4) % 4) {
        1 -> Vec3(v.y, -v.x, v.z)
        2 -> Vec3(-v.x, -v.y, v.z)
        3 -> Vec3(-v.y, v.x, v.z)
        else -> v
    }

    class Motion {
        var pose: Pose = Pose.Rest
            private set
        var velocity: Pose = Pose.Rest
            private set

        fun step(target: Pose, spring: CardSpring, deltaTime: Double): Boolean {
            val dt = deltaTime.coerceIn(0.0, 1.0 / 30.0)
            if (dt > 0) {
                val (x, vx) = spring.step(pose.tiltX, velocity.tiltX, target.tiltX, dt)
                val (y, vy) = spring.step(pose.tiltY, velocity.tiltY, target.tiltY, dt)
                val (p, vp) = spring.step(pose.press, velocity.press, target.press, dt)
                pose = Pose(x, y, p)
                velocity = Pose(vx, vy, vp)
            }
            if (isSettled(target)) {
                pose = target
                velocity = Pose.Rest
                return false
            }
            return true
        }

        fun reset() {
            pose = Pose.Rest
            velocity = Pose.Rest
        }

        private fun isSettled(target: Pose): Boolean {
            val close = abs(pose.tiltX - target.tiltX) < 0.01 &&
                abs(pose.tiltY - target.tiltY) < 0.01 &&
                abs(pose.press - target.press) < 0.001
            val still = abs(velocity.tiltX) < 0.05 && abs(velocity.tiltY) < 0.05 &&
                abs(velocity.press) < 0.005
            return close && still
        }
    }

    fun seed(identity: String?): Float {
        if (identity.isNullOrEmpty()) return 0f
        var hash = 2_166_136_261u
        for (byte in identity.encodeToByteArray()) {
            hash = (hash xor byte.toUByte().toUInt()) * 16_777_619u
        }
        return (hash % 1009u).toFloat() / 1009f + 0.0005f
    }
}
