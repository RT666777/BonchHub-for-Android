package org.bonchhub.community.feature.comparison.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalTime

class CommonFreeTimeTest {
    @Test
    fun `a pair that fell out for everyone is a window`() {
        val day = commonFreeTime(listOf(group("own", 1, 2, 4), group("b", 2, 4), group("c", 2, 5)))

        assertEquals(listOf("12:20–14:45"), day.windows.clocks())
        assertEquals(at(18, 5), day.allFreeAt)
        assertEquals(listOf("c"), day.lastToFinish)
        assertEquals(at(16, 20), day.endByParticipant["own"])
    }

    @Test
    fun `ten minutes between pairs are a break, not a window`() {
        assertTrue(commonFreeTime(listOf(group("own", 4), group("b", 5))).windows.isEmpty())
    }

    @Test
    fun `the forty-minute lunch break is not a window`() {
        assertTrue(commonFreeTime(listOf(group("own", 2), group("b", 3))).windows.isEmpty())
    }

    @Test
    fun `the shortest window a missing pair leaves is one hour fifty-five`() {
        val day = commonFreeTime(listOf(group("own", 3, 5), group("b", 3, 5)))

        assertEquals(listOf("14:35–16:30"), day.windows.clocks())
    }

    @Test
    fun `one group gone home and the other not yet arrived is not a break`() {
        val day = commonFreeTime(listOf(group("own", 1, 2), group("b", 5, 6)))

        assertTrue(day.windows.isEmpty())
        assertEquals(at(19, 50), day.allFreeAt)
        assertEquals(at(12, 20), day.endByParticipant["own"])
    }

    @Test
    fun `a group that has not arrived yet cancels a window`() {
        assertTrue(commonFreeTime(listOf(group("own", 4, 5), group("b", 1, 2))).windows.isEmpty())
    }

    @Test
    fun `a break while everyone is still on campus is a window, whoever leaves first after it`() {
        val day = commonFreeTime(listOf(group("own", 1, 3, 4), group("b", 1, 3, 4, 5)))

        assertEquals(listOf("10:35–13:00"), day.windows.clocks())
    }

    @Test
    fun `somebody's day off means no shared breaks at all`() {
        assertTrue(commonFreeTime(listOf(group("own", 1, 4), group("b"))).windows.isEmpty())
    }

    @Test
    fun `the morning and the evening are not windows`() {
        assertTrue(commonFreeTime(listOf(group("own", 3), group("b", 3))).windows.isEmpty())
    }

    @Test
    fun `a window cannot be one group's own - anybody busy cancels it`() {
        assertTrue(commonFreeTime(listOf(group("own", 1, 4), group("b", 2, 3))).windows.isEmpty())
    }

    @Test
    fun `windows are counted over everyone, and stop once one group has left`() {
        val day = commonFreeTime(listOf(group("own", 1, 6), group("b", 1, 4), group("c", 2, 6)))

        assertEquals(listOf("12:20–14:45"), day.windows.clocks())
    }

    @Test
    fun `overlapping spans are merged and their order does not matter`() {
        val odd = TimeSpan(at(10, 0), at(11, 0))
        val day = commonFreeTime(
            listOf(
                FreeTimeParticipant("own", listOf(bell(4), bell(1))),
                FreeTimeParticipant("b", listOf(odd, bell(5))),
            ),
        )

        assertEquals(listOf("11:00–14:45"), day.windows.clocks())
    }

    @Test
    fun `an empty span takes no time and does not split a window`() {
        val broken = TimeSpan(at(12, 0), at(12, 0))
        val day = commonFreeTime(listOf(FreeTimeParticipant("own", listOf(bell(1), broken, bell(5)))))

        assertEquals(listOf("10:35–16:30"), day.windows.clocks())
    }

    @Test
    fun `a day off for everyone has neither windows nor an end`() {
        val day = commonFreeTime(listOf(group("own"), group("b")))

        assertTrue(day.windows.isEmpty())
        assertNull(day.allFreeAt)
        assertTrue(day.lastToFinish.isEmpty())
    }

    @Test
    fun `finishing at the same time makes everyone last, in the participants' order`() {
        val day = commonFreeTime(listOf(group("own", 2, 4), group("b", 1, 4), group("c", 4)))

        assertEquals(listOf("own", "b", "c"), day.lastToFinish)
    }

    @Test
    fun `the threshold is the caller's`() {
        val day = commonFreeTime(listOf(group("own", 2, 3), group("b", 2, 3)), Duration.ofMinutes(30))

        assertEquals(listOf("12:20–13:00"), day.windows.clocks())
    }
}

internal val Bells = mapOf(
    1 to TimeSpan(at(9, 0), at(10, 35)),
    2 to TimeSpan(at(10, 45), at(12, 20)),
    3 to TimeSpan(at(13, 0), at(14, 35)),
    4 to TimeSpan(at(14, 45), at(16, 20)),
    5 to TimeSpan(at(16, 30), at(18, 5)),
    6 to TimeSpan(at(18, 15), at(19, 50)),
)

internal fun at(hour: Int, minute: Int): LocalTime = LocalTime.of(hour, minute)

internal fun bell(number: Int): TimeSpan = Bells.getValue(number)

private fun group(id: String, vararg numbers: Int) = FreeTimeParticipant(id, numbers.map(::bell))

internal fun List<TimeSpan>.clocks(): List<String> = map { "${it.start}–${it.end}" }
