package org.bonchhub.community.navigation

import org.bonchhub.community.core.settings.tabOrderOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TabOrderTest {
    private val default = TopLevelDestination.entries.toList()

    @Test
    fun `nothing stored is the default order`() {
        assertEquals(default, orderTabs(emptyList()))
        assertEquals(emptyList<String>(), tabOrderOf(null))
        assertEquals(emptyList<String>(), tabOrderOf(""))
    }

    @Test
    fun `a stored order survives being written and read back`() {
        val order = listOf(
            TopLevelDestination.SCHEDULE,
            TopLevelDestination.PROFILE,
            TopLevelDestination.MENU,
            TopLevelDestination.MESSAGES,
            TopLevelDestination.FEED,
        )
        val stored = order.joinToString(",") { it.name }
        assertEquals(order, orderTabs(tabOrderOf(stored)))
    }

    @Test
    fun `a tab this build does not know is dropped and a tab the list forgot is kept`() {
        assertEquals(
            listOf(
                TopLevelDestination.PROFILE,
                TopLevelDestination.SCHEDULE,
                TopLevelDestination.MENU,
                TopLevelDestination.MESSAGES,
                TopLevelDestination.FEED,
            ),
            orderTabs(listOf("PROFILE", "WALL", "SCHEDULE", "PROFILE")),
        )
    }

    @Test
    fun `moving takes the element out and puts it back in at the new place`() {
        assertEquals(listOf("b", "c", "a", "d"), listOf("a", "b", "c", "d").moved(0, 2))
        assertEquals(listOf("d", "a", "b", "c"), listOf("a", "b", "c", "d").moved(3, 0))
        assertEquals(listOf("a", "b"), listOf("a", "b").moved(1, 1))
    }

    private val bar = TabSlots(listOf(50f, 150f, 250f, 350f))

    @Test
    fun `a tab changes places once it is more than halfway over its neighbour`() {
        assertEquals(0, bar.targetOf(from = 0, offset = 49f))
        assertEquals(1, bar.targetOf(from = 0, offset = 51f))
        assertEquals(3, bar.targetOf(from = 1, offset = 160f))
        assertEquals(0, bar.targetOf(from = 2, offset = -151f))
    }

    @Test
    fun `a tab dragged past either end is held at the last slot`() {
        assertEquals(3, bar.targetOf(from = 0, offset = 10_000f))
        assertEquals(0, bar.targetOf(from = 3, offset = -10_000f))
        assertEquals(3f, bar.slotAt(10_000f))
        assertEquals(0f, bar.slotAt(-10_000f))
    }

    @Test
    fun `positions and slots convert both ways between the slots`() {
        assertEquals(200f, bar.positionOf(1.5f))
        assertEquals(1.5f, bar.slotAt(200f))
    }

    @Test
    fun `a right-to-left bar counts its slots from the right`() {
        val rtl = TabSlots(listOf(350f, 250f, 150f, 50f))
        assertEquals(1, rtl.targetOf(from = 0, offset = -51f))
        assertEquals(0, rtl.targetOf(from = 0, offset = 51f))
        assertEquals(1.5f, rtl.slotAt(200f))
    }

    @Test
    fun `a drop moves the tab to where it was let go, and neighbours make way while it is held`() {
        val state = TabReorderState(default)
        default.forEachIndexed { index, tab -> state.onPlaced(tab, 50f + index * 100f) }

        state.lift(TopLevelDestination.MENU)
        state.drag(160f)
        assertEquals(2, state.target)
        assertEquals(0f, state.slotTargetOf(TopLevelDestination.MESSAGES))
        assertEquals(1f, state.slotTargetOf(TopLevelDestination.SCHEDULE))
        assertEquals(3f, state.slotTargetOf(TopLevelDestination.PROFILE))

        val dropped = state.drop()
        assertEquals(
            listOf(
                TopLevelDestination.MESSAGES,
                TopLevelDestination.SCHEDULE,
                TopLevelDestination.MENU,
                TopLevelDestination.PROFILE,
                TopLevelDestination.FEED,
            ),
            dropped,
        )
        assertEquals(0f, state.slotTargetOf(TopLevelDestination.MESSAGES))
        assertEquals(1f, state.slotTargetOf(TopLevelDestination.SCHEDULE))
    }

    @Test
    fun `a tab put down where it was lifted changes nothing`() {
        val state = TabReorderState(default)
        default.forEachIndexed { index, tab -> state.onPlaced(tab, 50f + index * 100f) }
        state.lift(TopLevelDestination.SCHEDULE)
        state.drag(30f)
        assertNull(state.drop())
        assertEquals(default, state.order)
    }

    @Test
    fun `the accessibility action moves a tab one place and stops at the ends`() {
        val state = TabReorderState(default)
        assertEquals(
            listOf(
                TopLevelDestination.MESSAGES,
                TopLevelDestination.MENU,
                TopLevelDestination.SCHEDULE,
                TopLevelDestination.PROFILE,
                TopLevelDestination.FEED,
            ),
            state.step(TopLevelDestination.MENU, 1),
        )
        assertNull(state.step(TopLevelDestination.MESSAGES, -1))
        assertNull(state.step(TopLevelDestination.FEED, 1))
    }

    @Test
    fun `the stored order is taken up only while nothing is being dragged`() {
        val state = TabReorderState(default)
        default.forEachIndexed { index, tab -> state.onPlaced(tab, 50f + index * 100f) }
        state.lift(TopLevelDestination.MENU)
        state.syncWith(default.reversed())
        assertEquals(default, state.order)
        state.drop()
        state.syncWith(default.reversed())
        assertEquals(default.reversed(), state.order)
    }
}
