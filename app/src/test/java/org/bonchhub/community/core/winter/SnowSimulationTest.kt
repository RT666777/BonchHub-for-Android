package org.bonchhub.community.core.winter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SnowSimulationTest {
    private fun snow(width: Float = 402f, height: Float = 874f) = SnowSimulation(width, height, Random(7))

    private fun SnowSimulation.run(seconds: Float, each: () -> Unit = {}) {
        repeat((seconds * 60).toInt()) {
            step(1 / 60f)
            each()
        }
    }

    @Test
    fun `flakes stay in the window however long it snows`() {
        val snow = snow()
        snow.run(120f) {
            snow.flakes.forEach { flake ->
                assertTrue(flake.x.isFinite() && flake.y.isFinite())
                assertTrue("x ${flake.x}", flake.x in -60f..snow.width + 60f)
                assertTrue("y ${flake.y}", flake.y in -60f..snow.height + 60f)
            }
        }
    }

    @Test
    fun `a larger window gets more snow up to the limit`() {
        assertEquals(SnowTuning.FLAKE_COUNT, snow().flakes.size)
        assertEquals(SnowTuning.FLAKE_COUNT_LIMIT, snow(1280f, 900f).flakes.size)
    }

    @Test
    fun `the same size again does not scatter the snow anew`() {
        val snow = snow()
        val before = snow.flakes
        snow.resize(402f, 874f)
        assertTrue(before === snow.flakes)
    }

    @Test
    fun `a gust pushes one way and never winds back`() {
        val gust = Gust(start = 0f, strength = 230f)
        val speeds = (0..600).map { gust.speedAt(x = 200f, width = 402f, time = it / 60f) }
        assertTrue(speeds.all { it >= 0f })
        assertTrue(speeds.max() > 150f)
        assertTrue(speeds.last() < 1f)
    }

    @Test
    fun `the drift grows under the snow and keeps under its ceiling`() {
        val snow = snow().apply { groundY = 200f }
        val before = snow.ground.sum()
        snow.run(60f)
        assertTrue(snow.ground.sum() > before)
        assertTrue(snow.ground.all { it <= SnowTuning.GROUND_LIMIT })
    }

    @Test
    fun `a shaken drift comes down as powder that melts away`() {
        val snow = snow().apply { groundY = 200f }
        snow.run(60f)
        val before = snow.ground.sum()
        snow.shakeGround()
        assertTrue(snow.ground.sum() < before)
        assertTrue(snow.dust.any { it.isAlive })
        snow.run(2f)
        assertFalse(snow.dust.any { it.isAlive })
    }

    @Test
    fun `without a drift nothing is shaken off`() {
        val snow = snow()
        snow.shakeGround()
        assertFalse(snow.dust.any { it.isAlive })
    }

    @Test
    fun `powder never outgrows its pool`() {
        val snow = snow()
        repeat(40) { snow.puff(x = 100f, y = 100f, spread = 40f) }
        assertEquals(SnowSimulation.DUST_LIMIT, snow.dust.count { it.isAlive })
    }
}
