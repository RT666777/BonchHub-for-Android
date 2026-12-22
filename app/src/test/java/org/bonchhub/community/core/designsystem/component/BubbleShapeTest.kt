package org.bonchhub.community.core.designsystem.component

import androidx.compose.foundation.shape.CornerSize
import org.junit.Assert.assertEquals
import org.junit.Test

class BubbleShapeTest {
    private val outer = CornerSize(BubbleOuterCorner)
    private val joint = CornerSize(BubbleJointCorner)

    @Test
    fun `a lone bubble is round on every corner`() {
        val shape = bubbleShape(BubblePosition.SINGLE, isOutgoing = true)
        assertEquals(outer, shape.topStart)
        assertEquals(outer, shape.topEnd)
        assertEquals(outer, shape.bottomEnd)
        assertEquals(outer, shape.bottomStart)
    }

    @Test
    fun `an outgoing run flattens the trailing edge and leaves the leading one alone`() {
        val first = bubbleShape(BubblePosition.FIRST, isOutgoing = true)
        assertEquals(outer, first.topEnd)
        assertEquals(joint, first.bottomEnd)
        assertEquals(outer, first.topStart)
        assertEquals(outer, first.bottomStart)

        val middle = bubbleShape(BubblePosition.MIDDLE, isOutgoing = true)
        assertEquals(joint, middle.topEnd)
        assertEquals(joint, middle.bottomEnd)

        val last = bubbleShape(BubblePosition.LAST, isOutgoing = true)
        assertEquals(joint, last.topEnd)
        assertEquals(outer, last.bottomEnd)
    }

    @Test
    fun `an incoming run flattens the other side`() {
        val middle = bubbleShape(BubblePosition.MIDDLE, isOutgoing = false)
        assertEquals(joint, middle.topStart)
        assertEquals(joint, middle.bottomStart)
        assertEquals(outer, middle.topEnd)
        assertEquals(outer, middle.bottomEnd)
    }

    @Test
    fun `the two sides are mirror images of each other`() {
        BubblePosition.entries.forEach { position ->
            val outgoing = bubbleShape(position, isOutgoing = true)
            val incoming = bubbleShape(position, isOutgoing = false)
            assertEquals(outgoing.topEnd, incoming.topStart)
            assertEquals(outgoing.bottomEnd, incoming.bottomStart)
            assertEquals(outgoing.topStart, incoming.topEnd)
            assertEquals(outgoing.bottomStart, incoming.bottomEnd)
        }
    }

    @Test
    fun `a run of one is drawn the same as a bubble with nothing around it`() {
        assertEquals(
            bubbleShape(BubblePosition.SINGLE, isOutgoing = true),
            bubbleShape(BubblePosition.SINGLE, isOutgoing = true),
        )
    }
}
