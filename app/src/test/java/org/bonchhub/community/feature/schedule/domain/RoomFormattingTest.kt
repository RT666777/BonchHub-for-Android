package org.bonchhub.community.feature.schedule.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class RoomFormattingTest {
    @Test
    fun `folds the campus building number onto the room`() {
        assertEquals("501/1", formatRooms(listOf("501", "пр. Большевиков 22/1")))
    }

    @Test
    fun `applies the building to every room of a merged lesson`() {
        assertEquals(
            "501/2; 502/2",
            formatRooms(listOf("501", "502", "пр. Большевиков 22/2")),
        )
    }

    @Test
    fun `leaves plain rooms untouched`() {
        assertEquals("221; 305", formatRooms(listOf("221", "305")))
    }

    @Test
    fun `keeps the address when it is the only thing given`() {
        assertEquals("пр. Большевиков 22/1", formatRooms(listOf("пр. Большевиков 22/1")))
    }

    @Test
    fun `drops the address when it carries no building number`() {
        assertEquals("501", formatRooms(listOf("501", "пр. Большевиков")))
    }

    @Test
    fun `ignores blanks`() {
        assertEquals("", formatRooms(listOf("", "   ")))
        assertEquals("", formatRooms(emptyList()))
    }
}
