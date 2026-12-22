package org.bonchhub.community.feature.cardmetal.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.hypot

class CardStickerDieCutTest {
    private val side = 200
    private val artSide = CardStickerDieCut.artSide(side)

    private fun disc(radius: Float, color: Int = 0x2060C0, alpha: Int = 255) = IntArray(artSide * artSide) { i ->
        val x = i % artSide - artSide / 2f + 0.5f
        val y = i / artSide - artSide / 2f + 0.5f
        if (hypot(x, y) <= radius) (alpha shl 24) or color else 0
    }

    private fun Int.alpha() = this ushr 24

    @Test
    fun `the sheet reaches a margin past the medal and is opaque right through`() {
        val radius = 60f
        val cut = CardStickerDieCut.cut(disc(radius), artSide, side)
        val border = side * CardStickerDieCut.BORDER_FRACTION
        val row = side / 2
        val centre = side / 2
        assertEquals(255, cut.pixels[row * side + centre + (radius + border * 0.5f).toInt()].alpha())
        assertEquals(0, cut.pixels[row * side + centre + (radius + border + 3).toInt()].alpha())
        assertEquals(CardStickerDieCut.PAPER_COLOR, cut.pixels[row * side + centre + (radius + border * 0.5f).toInt()] and 0xFFFFFF)
        assertEquals(0x2060C0, cut.pixels[row * side + centre] and 0xFFFFFF)
    }

    @Test
    fun `a translucent halo is ink on the sheet, not a translucent sheet`() {
        val art = disc(70f, alpha = 60)
        disc(50f).forEachIndexed { i, pixel -> if (pixel != 0) art[i] = pixel }
        val cut = CardStickerDieCut.cut(art, artSide, side)
        val row = side / 2
        val halo = cut.pixels[row * side + side / 2 + 53]
        assertEquals("paper under the halo is whole", 255, halo.alpha())
        assertTrue((halo and 0xFF) > 0xC0 && (halo and 0xFF) < 0xF2)
        assertTrue(cut.pixels[row * side + side / 2 + 68].alpha() >= 60)
    }

    @Test
    fun `a round sheet reaches the same way at any turn, a square one further on its diagonal`() {
        val round = CardStickerDieCut.cut(disc(60f), artSide, side).outline
        val straight = round.extent(0.0)
        val turned = round.extent(PI / 4)
        assertEquals(straight.first, turned.first, 0.02f)
        assertEquals((60f + side * CardStickerDieCut.BORDER_FRACTION) / side, straight.first, 0.02f)

        val square = CardStickerOutline.Square
        assertEquals(0.5f, square.extent(0.0).first, 1e-6f)
        assertEquals(0.7071f, square.extent(PI / 4).first, 1e-3f)
    }

    @Test
    fun `an empty medal has the whole square for an outline`() {
        val cut = CardStickerDieCut.cut(IntArray(artSide * artSide), artSide, side)
        assertTrue(cut.pixels.all { it == 0 })
        assertEquals(0.5f, cut.outline.extent(0.0).second, 1e-6f)
    }
}
