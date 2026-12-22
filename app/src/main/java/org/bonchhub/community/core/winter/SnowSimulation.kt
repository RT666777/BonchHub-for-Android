package org.bonchhub.community.core.winter

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

internal class Flake(
    var x: Float,
    var y: Float,
    val z: Float,
    val isCrystal: Boolean,
    val size: Float,
    val fall: Float,
    val rank: Float,
    val look: Float,
    var phase: Float,
    val swayRate: Float,
    val swayAmount: Float,
    var spin: Float,
    val spinRate: Float,
    var tumble: Float,
    val tumbleRate: Float,
) {
    var vx = 0f
    var vy = 0f
    val alpha = SnowTuning.alpha(z)
    val windShare = SnowTuning.windShare(z)
    val inertia = SnowTuning.inertia(z)

    val lands = z > 0.3f && z < 0.85f
}

internal class Dust {
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var age = 0f
    var life = 0f
    var size = 0f
    val isAlive: Boolean get() = age < life
}

internal class Gust(val start: Float,  val strength: Float) {
    fun speedAt(x: Float, width: Float, time: Float): Float {
        val travelled = if (strength > 0) x else width - x
        val age = time - start - max(0f, travelled) / FRONT_SPEED
        if (age <= 0f) return 0f
        val t = min(age / RISE, 1f)
        return strength * t * t * (3 - 2 * t) * exp(-age / DECAY)
    }

    companion object {
        const val FRONT_SPEED = 950f
        private const val RISE = 0.22f
        private const val DECAY = 1.5f
    }
}

internal class SnowSimulation(width: Float, height: Float, private val random: Random = Random.Default) {
    var width = width
        private set
    var height = height
        private set
    var time = 0f
        private set
    var flakes: List<Flake> = emptyList()
        private set
    val dust: List<Dust> = List(DUST_LIMIT) { Dust() }
    val gusts = ArrayList<Gust>()

    val ground = FloatArray(SnowTuning.GROUND_COLUMNS, ::restingHeight)
    private val previousGround = FloatArray(SnowTuning.GROUND_COLUMNS)

    var groundY = Float.NaN

    private var nextGust = 7f
    private var windX = 0f
    private var windY = 0f

    init {
        populate()
    }

    fun resize(width: Float, height: Float) {
        if (width <= 0f || height <= 0f || (width == this.width && height == this.height)) return
        this.width = width
        this.height = height
        populate()
    }

    fun addGust(strength: Float) {
        gusts += Gust(time, strength)
        if (gusts.size > GUST_LIMIT) gusts.removeAt(0)
    }

    fun puff(x: Float, y: Float, spread: Float, count: Int = 16) {
        repeat(count) {
            val side = between(-1f, 1f)
            addDust(
                x = x + side * spread / 2,
                y = y + between(-3f, 3f),
                vx = side * between(8f, 34f),
                vy = between(-26f, 6f),
            )
        }
    }

    fun shakeGround() {
        if (groundY.isNaN()) return
        val step = width / (ground.size - 1)
        for (i in ground.indices) {
            val rest = restingHeight(i) * 0.6f
            val loose = ground[i] - rest
            if (loose <= 0.4f) continue
            ground[i] = rest
            if (between(0f, 1f) < min(1f, loose / 5)) {
                addDust(x = i * step, y = groundY + 2, vx = between(-14f, 14f), vy = between(6f, 40f))
            }
        }
    }

    private fun addDust(x: Float, y: Float, vx: Float, vy: Float) {
        for (i in dust.indices) {
            val speck = dust[i]
            if (speck.isAlive) continue
            speck.x = x
            speck.y = y
            speck.vx = vx
            speck.vy = vy
            speck.age = 0f
            speck.life = between(0.7f, 1.7f)
            speck.size = between(1.4f, 3.8f)
            return
        }
    }

    fun step(dt: Float) {
        if (dt <= 0f) return
        time += dt
        if (time >= nextGust) {
            nextGust = time + between(13f, 28f)
            addGust(between(45f, 105f) * if (random.nextBoolean()) 1 else -1)
        }
        while (gusts.isNotEmpty() && time - gusts[0].start > 9 + width / Gust.FRONT_SPEED) gusts.removeAt(0)

        for (i in flakes.indices) stepFlake(flakes[i], dt)
        stepDust(dt)
        stepGround(dt)
    }

    private fun stepFlake(f: Flake, dt: Float) {
        val before = f.y
        blowAt(f.x, f.y)
        f.phase += f.swayRate * dt
        val targetX = windX * f.windShare + sin(f.phase) * f.swayAmount +
            sin(f.phase * 2.31f + 1) * f.swayAmount * 0.4f
        val targetY = f.fall * (1 + 0.14f * cos(f.phase * 2)) + windY * f.windShare
        val follow = 1 - exp(-dt / f.inertia)
        f.vx += (targetX - f.vx) * follow
        f.vy += (targetY - f.vy) * follow
        f.x += f.vx * dt
        f.y += f.vy * dt
        val stir = 1 + abs(f.vx) / 70
        f.spin += f.spinRate * stir * dt
        f.tumble += f.tumbleRate * stir * dt

        val margin = f.size
        if (f.x < -margin) f.x += width + 2 * margin
        if (f.x > width + margin) f.x -= width + 2 * margin
        val line = groundY
        val landed = f.lands && !line.isNaN() && before < line && f.y >= line - groundHeight(f.x)
        if (landed) settle(f.x, 0.9f + f.size * 0.16f)
        if (landed || f.y > height + margin) {
            f.y = -margin
            f.x = between(0f, width)
        }
    }

    private fun blowAt(x: Float, y: Float) {
        var u = 9 * sin(time * 0.11f + 0.7f) + 5 * sin(time * 0.27f + 2)
        val a = x * 0.011f + time * 0.21f
        val b = y * 0.008f - time * 0.16f
        val c = x * 0.023f - time * 0.33f
        val d = y * 0.019f + time * 0.24f
        u += 9 * sin(a) * cos(b) + 5 * sin(c) * cos(d)
        var v = -6 * cos(a) * sin(b) - 3 * cos(c) * sin(d)
        for (i in gusts.indices) {
            val speed = gusts[i].speedAt(x, width, time)
            u += speed
            v += abs(speed) * 0.16f * sin(x * 0.02f + time * 2.2f)
        }
        windX = u
        windY = v
    }

    private fun stepDust(dt: Float) {
        val follow = 1 - exp(-dt / 0.45f)
        for (i in dust.indices) {
            val speck = dust[i]
            if (!speck.isAlive) continue
            blowAt(speck.x, speck.y)
            speck.vx += (windX - speck.vx) * follow
            speck.vy += (42 - speck.vy) * follow
            speck.x += speck.vx * dt
            speck.y += speck.vy * dt
            speck.age += dt
        }
    }

    fun groundHeight(x: Float): Float {
        val position = (x / width).coerceIn(0f, 1f) * (ground.size - 1)
        val i = min(position.toInt(), ground.size - 2)
        val t = position - i
        return ground[i] * (1 - t) + ground[i + 1] * t
    }

    private fun settle(x: Float, amount: Float) {
        val center = (x / width).coerceIn(0f, 1f) * (ground.size - 1)
        for (i in max(0, center.toInt() - 3)..min(ground.size - 1, center.toInt() + 4)) {
            val d = (i - center) / 1.5f
            ground[i] = min(SnowTuning.GROUND_LIMIT, ground[i] + amount * 0.09f * exp(-d * d))
        }
    }

    private fun stepGround(dt: Float) {
        ground.copyInto(previousGround)
        val sink = dt / SnowTuning.GROUND_SETTLING
        val spread = min(dt * 0.12f, 0.25f)
        for (i in ground.indices) {
            val old = previousGround[i]
            val left = previousGround[max(i - 1, 0)]
            val right = previousGround[min(i + 1, ground.size - 1)]
            ground[i] += (left + right - 2 * old) * spread + (restingHeight(i) - old) * sink
        }
    }

    private fun populate() {
        val scale = max(0.6f, width * height / SnowTuning.REFERENCE_AREA)
        val count = min(SnowTuning.FLAKE_COUNT_LIMIT, (SnowTuning.FLAKE_COUNT * scale).toInt())
        val crystals = (SnowTuning.CRYSTAL_COUNT * min(scale, 2f)).roundToInt()
        val near = (SnowTuning.NEAR_COUNT * min(scale, 2f)).roundToInt()
        flakes = List(count) { index ->
            val isCrystal = index < crystals
            val z = when {
                isCrystal -> between(0.72f, 0.8f)
                index < crystals + near -> between(0.92f, 1f)
                between(0f, 1f) < SnowTuning.FAR_SHARE -> between(0f, 0.35f)
                else -> between(0.35f, 0.62f)
            }
            Flake(
                x = between(0f, width),
                y = between(0f, height),
                z = z,
                isCrystal = isCrystal,
                size = SnowTuning.size(z) * between(0.85f, 1.15f),
                fall = SnowTuning.fallSpeed(z) * between(0.85f, 1.15f),
                rank = between(0f, 1f),
                look = between(0f, 1f),
                phase = between(0f, TAU),
                swayRate = between(0.7f, 1.6f),
                swayAmount = 5 + 13 * z * between(0.6f, 1.2f),
                spin = between(0f, TAU),
                spinRate = between(0.15f, 0.5f) * if (random.nextBoolean()) 1 else -1,
                tumble = between(0f, TAU),
                tumbleRate = between(0.5f, 1.2f),
            )
        }
    }

    private fun between(low: Float, high: Float): Float = low + (high - low) * random.nextFloat()

    companion object {
        private const val TAU = (2 * PI).toFloat()
        private const val GUST_LIMIT = 4
        const val DUST_LIMIT = 90

        fun restingHeight(column: Int): Float {
            val t = column / (SnowTuning.GROUND_COLUMNS - 1f)
            return SnowTuning.GROUND_BASE + 2.3f * sin(t * 6.4f + 0.6f) + 1.2f * sin(t * 14.3f + 2)
        }
    }
}
