package org.bonchhub.community.core.winter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class WinterLookTest {
    private val snow = SnowSimulation(402f, 874f, Random(3))

    private fun shown(mood: WinterMood, groundY: Float = Float.NaN) =
        snow.flakes.filter { SnowLook.visibility(it, mood, snow.height, groundY) > 0.01f }

    @Test
    fun `winter is december to february`() {
        val winter = (1..12).filter { isWinterSeason(LocalDate.of(2026, it, 15)) }
        assertEquals(listOf(1, 2, 12), winter)
    }

    @Test
    fun `the sky follows a petersburg day`() {
        assertEquals(WinterSky.NIGHT, WinterSky.at(7))
        assertEquals(WinterSky.DAWN, WinterSky.at(8))
        assertEquals(WinterSky.DAY, WinterSky.at(11))
        assertEquals(WinterSky.DUSK, WinterSky.at(15))
        assertEquals(WinterSky.NIGHT, WinterSky.at(19))
    }

    @Test
    fun `quieter screens show less snow`() {
        val scene = shown(WinterMood.SCENE).size
        val backdrop = shown(WinterMood.BACKDROP).size
        val quiet = shown(WinterMood.QUIET).size
        assertTrue("$scene $backdrop $quiet", scene > backdrop && backdrop > quiet && quiet > 0)
    }

    @Test
    fun `a conversation has only distant flakes`() {
        assertTrue(shown(WinterMood.CHAT).isNotEmpty())
        assertTrue(shown(WinterMood.CHAT).all { it.z < 0.62f })
    }

    @Test
    fun `large flakes do not fall across the list under the drift`() {
        val groundY = 200f
        assertFalse(shown(WinterMood.SCENE, groundY).any { it.z >= 0.62f && it.y > groundY + 24 })
    }

    @Test
    fun `snow turns blue over a white page and stays white in the dark`() {
        val y = snow.height * 0.8f
        assertEquals(1f, SnowLook.coolness(y, WinterMood.BACKDROP, isDark = false, height = snow.height, groundY = Float.NaN))
        assertEquals(0f, SnowLook.coolness(y, WinterMood.BACKDROP, isDark = true, height = snow.height, groundY = Float.NaN))
        assertEquals(0f, SnowLook.coolness(0f, WinterMood.BACKDROP, isDark = false, height = snow.height, groundY = Float.NaN))
    }

    @Test
    fun `every shape is clear at the corners of its square`() {
        val size = 48
        val masks = listOf(SnowMasks.flake(size, 0.5f, 0.3f), SnowMasks.crystal(size, 0.7f, 0.8f), SnowMasks.halo(size))
        masks.forEach { mask ->
            listOf(0, size - 1, size * (size - 1), size * size - 1).forEach { assertEquals(0, mask[it].toInt()) }
            assertTrue(mask.any { it.toInt() and 0xFF > 200 })
        }
    }
}
