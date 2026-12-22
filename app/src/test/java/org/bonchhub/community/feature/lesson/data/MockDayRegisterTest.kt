package org.bonchhub.community.feature.lesson.data

import org.bonchhub.community.core.mock.MockBellSlot
import org.bonchhub.community.core.mock.MockPair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class MockDayRegisterTest {
    private val monday: LocalDate = LocalDate.of(2026, 9, 7)

    @Test
    fun `the pair happening now is the one still taking an attendance`() {
        val register = register(now = LocalTime.of(11, 0))

        assertEquals("Базы данных", register.open?.subject)
    }

    @Test
    fun `everything earlier in the day is already marked`() {
        val register = register(now = LocalTime.of(11, 0))

        assertEquals(listOf("Философия"), register.closed.map { it.subject })
    }

    @Test
    fun `after the last pair has ended the last pair is the open one`() {
        val register = register(now = LocalTime.of(22, 0))

        assertEquals("Архитектура ЭВМ", register.open?.subject)
        assertEquals(listOf("Философия", "Базы данных"), register.closed.map { it.subject })
    }

    @Test
    fun `a day still ahead has nothing to say`() {
        val register = register(date = monday.plusDays(1), now = LocalTime.of(22, 0))

        assertNull(register.open)
        assertEquals(emptyList<String>(), register.closed.map { it.subject })
    }

    @Test
    fun `a day already past is marked through and offers no button`() {
        val register = register(date = monday.minusDays(1), now = LocalTime.of(11, 0))

        assertNull(register.open)
        assertEquals(3, register.closed.size)
    }

    @Test
    fun `a pair missed on a past day has no mark, so the journal's «Н» never meets a tick`() {
        val register = mockDayRegister(
            pairs = day,
            date = monday.minusDays(1),
            today = monday,
            now = LocalTime.of(11, 0),
            isMarkedByHand = { false },
            wasMarked = { it.subject != "Базы данных" },
        )

        assertEquals(listOf("Философия", "Архитектура ЭВМ"), register.closed.map { it.subject })
    }

    @Test
    fun `today is marked through up to the open pair whatever the past days say`() {
        val register = mockDayRegister(
            pairs = day,
            date = monday,
            today = monday,
            now = LocalTime.of(13, 30),
            isMarkedByHand = { false },
            wasMarked = { false },
        )

        assertEquals(listOf("Философия", "Базы данных"), register.closed.map { it.subject })
    }

    @Test
    fun `pressing the button closes it and leaves a mark in its place`() {
        val register = register(
            now = LocalTime.of(11, 0),
            markedByHand = setOf("Базы данных"),
        )

        assertNull(register.open)
        assertEquals(listOf("Философия", "Базы данных"), register.closed.map { it.subject })
    }

    @Test
    fun `a session published with no hour is left out of the register entirely`() {
        val register = register(
            pairs = listOf(
                pair("Философия", 1, 9, 0, 10, 35, isTimeless = true),
                pair("Базы данных", 2, 10, 45, 12, 20),
            ),
            now = LocalTime.of(9, 30),
        )

        assertEquals("Базы данных", register.open?.subject)
        assertEquals(emptyList<String>(), register.closed.map { it.subject })
    }

    private fun register(
        pairs: List<MockPair> = day,
        date: LocalDate = monday,
        now: LocalTime,
        markedByHand: Set<String> = emptySet(),
    ) = mockDayRegister(
        pairs = pairs,
        date = date,
        today = monday,
        now = now,
        isMarkedByHand = { it.subject in markedByHand },
    )

    private val day = listOf(
        pair("Философия", 1, 9, 0, 10, 35),
        pair("Базы данных", 2, 10, 45, 12, 20),
        pair("Архитектура ЭВМ", 3, 13, 0, 14, 35),
    )

    private fun pair(
        subject: String,
        number: Int,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        isTimeless: Boolean = false,
    ) = MockPair(
        slot = MockBellSlot(
            number = number,
            start = LocalTime.of(startHour, startMinute),
            end = LocalTime.of(endHour, endMinute),
        ),
        subject = subject,
        type = "Лекция",
        teacher = "Иванов И. И.",
        room = "501",
        isTimeless = isTimeless,
    )
}
