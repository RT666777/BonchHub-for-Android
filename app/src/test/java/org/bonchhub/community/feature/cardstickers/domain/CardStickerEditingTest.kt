package org.bonchhub.community.feature.cardstickers.domain

import org.bonchhub.community.feature.awards.domain.AwardCardPlacement
import org.bonchhub.community.feature.cardmetal.domain.CardStickerOutline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class CardStickerEditingTest {
    private val metrics = EditorMetrics(
        cardWidth = 330f,
        cardHeight = 200f,
        snapDistance = 6f,
        edgeInset = 3f,
        minimumGrip = 22f,
        rubberReach = 120f,
    )
    private val square = CardStickerOutline.Square

    private fun placed(id: Int, x: Double, y: Double, size: Double = 0.24, rotation: Double = 0.0) =
        PlacedSticker(id, AwardCardPlacement(x, y, size, rotation))

    @Test
    fun `a sticker let go past the edge stands wholly on the card`() {
        val pose = StickerPose(x = -40f, y = 500f, side = 80f, rotation = 0f)
        val placement = CardStickerEditing.placementOf(pose, square, metrics)
        assertEquals((40f + 3f) / 330f, placement.x.toFloat(), 1e-4f)
        assertEquals((200f - 43f) / 200f, placement.y.toFloat(), 1e-4f)
    }

    @Test
    fun `past the edge a held sticker follows on a band, ever slower`() {
        val near = CardStickerEditing.shown(StickerPose(13f, 100f, 80f, 0.3f), square, metrics, final = false).pose
        val far = CardStickerEditing.shown(StickerPose(-200f, 100f, 80f, 0.3f), square, metrics, final = false).pose
        val bound = CardStickerEditing.shown(StickerPose(13f, 100f, 80f, 0.3f), square, metrics, final = true).pose.x
        assertTrue(near.x < bound && far.x < near.x)
        assertTrue(near.x - far.x < 213f * 0.3f)
        assertEquals(bound, CardStickerEditing.rubberBand(bound, bound, 300f, 120f), 0f)
    }

    @Test
    fun `a round sheet comes nearer the edge than a square one turned`() {
        val round = CardStickerOutline(FloatArray(32) { i ->
            val a = (i / 2) * PI / 8
            (if (i % 2 == 0) kotlin.math.cos(a) else kotlin.math.sin(a)).toFloat() * 0.4f
        })
        val pose = StickerPose(0f, 100f, 100f, (PI / 4).toFloat())
        val roundX = CardStickerEditing.shown(pose, round, metrics, final = true).pose.x
        val squareX = CardStickerEditing.shown(pose, square, metrics, final = true).pose.x
        assertEquals(43f, roundX, 0.5f)
        assertEquals(70.7f + 3f, squareX, 0.5f)
    }

    @Test
    fun `the middle of the card and a right angle hold a sticker`() {
        val shown = CardStickerEditing.shown(StickerPose(168f, 96f, 80f, (PI / 2 + 0.05).toFloat()), square, metrics, final = false)
        assertTrue(shown.snapsX && shown.snapsY && shown.snapsRotation)
        assertEquals(165f, shown.pose.x, 0f)
        assertEquals(100f, shown.pose.y, 0f)
        assertEquals((PI / 2).toFloat(), shown.pose.rotation, 1e-6f)

        val free = CardStickerEditing.shown(StickerPose(180f, 120f, 80f, 0.2f), square, metrics, final = false)
        assertFalse(free.snapsX || free.snapsY || free.snapsRotation)
    }

    @Test
    fun `the size stays within the server's bounds and the turn within its half-circle`() {
        val huge = CardStickerEditing.placementOf(StickerPose(165f, 100f, 900f, (3 * PI + 0.2).toFloat()), square, metrics)
        assertEquals(AwardCardPlacement.MAX_SIZE, huge.size, 1e-9)
        assertEquals(-PI + 0.2, huge.rotation, 1e-4)
        val tiny = CardStickerEditing.placementOf(StickerPose(165f, 100f, 2f, (-PI - 0.3).toFloat()), square, metrics)
        assertEquals(AwardCardPlacement.MIN_SIZE, tiny.size, 1e-6)
        assertEquals(PI - 0.3, tiny.rotation, 1e-4)
        assertEquals(metrics.maxSide * 1.15f, CardStickerEditing.heldSide(5000f, metrics), 1e-3f)
    }

    @Test
    fun `the topmost sticker under the finger is taken, the selected one by its frame`() {
        val list = listOf(placed(1, 0.5, 0.5), placed(2, 0.55, 0.5))
        fun at(x: Float, y: Float, selected: Int? = null) =
            CardStickerEditing.stickerAt(x, y, list, selected, lifted = null, metrics = metrics, selectionMargin = 16f)
        assertEquals(2, at(170f, 100f))
        assertEquals(1, at(135f, 100f))
        assertNull(at(20f, 20f))
        assertEquals(1, at(170f, 100f, selected = 1))
        val lifted = 9 to StickerPose(170f, 100f, 60f, 0f)
        assertEquals(9, CardStickerEditing.stickerAt(170f, 100f, list, null, lifted, metrics, 16f))
    }

    @Test
    fun `a small sticker is taken by the room a finger needs, a turned one by its own square`() {
        assertTrue(CardStickerEditing.contains(118f, 100f, 100f, 100f, side = 10f, rotation = 0f, minimumGrip = 22f))
        assertFalse(CardStickerEditing.contains(124f, 100f, 100f, 100f, side = 10f, rotation = 0f, minimumGrip = 22f))
        assertTrue(CardStickerEditing.contains(168f, 100f, 100f, 100f, side = 100f, rotation = (PI / 4).toFloat(), minimumGrip = 22f))
        assertFalse(CardStickerEditing.contains(168f, 100f, 100f, 100f, side = 100f, rotation = 0f, minimumGrip = 22f))
    }

    @Test
    fun `a new sticker goes to the middle, and beside it when the middle is taken`() {
        assertEquals(0.5, CardStickerEditing.freePlacement(emptyList()).x, 0.0)
        val second = CardStickerEditing.freePlacement(listOf(placed(1, 0.5, 0.5)))
        assertEquals(0.72, second.x, 0.0)
        assertEquals(CardStickerEditing.NEW_STICKER_SIZE, second.size, 0.0)
        val full = listOf(0.5 to 0.5, 0.72 to 0.5, 0.28 to 0.55, 0.6 to 0.3, 0.4 to 0.72, 0.82 to 0.74)
            .mapIndexed { index, (x, y) -> placed(index, x, y) }
        assertEquals(0.5, CardStickerEditing.freePlacement(full).x, 0.0)
    }

    @Test
    fun `the order is part of the layout, a hair's move is not`() {
        val initial = listOf(placed(1, 0.3, 0.5), placed(2, 0.6, 0.5))
        assertFalse(CardStickerEditing.hasChanges(initial, initial))
        assertFalse(CardStickerEditing.hasChanges(listOf(placed(1, 0.30001, 0.5), placed(2, 0.6, 0.5)), initial))
        assertTrue(CardStickerEditing.hasChanges(initial.reversed(), initial))
        assertTrue(CardStickerEditing.hasChanges(initial.take(1), initial))
        assertTrue(CardStickerEditing.hasChanges(listOf(placed(1, 0.3, 0.5), placed(2, 0.6, 0.5, rotation = 0.2)), initial))
    }
}
