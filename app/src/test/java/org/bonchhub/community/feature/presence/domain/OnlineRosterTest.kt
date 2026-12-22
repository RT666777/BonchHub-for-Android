package org.bonchhub.community.feature.presence.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineRosterTest {
    private data class Member(val id: String, val status: String = "")

    @Test
    fun `those who stayed keep their places, newcomers go to the front, the absent leave`() {
        val merged = mergeOnlineRoster(
            current = listOf(Member("a"), Member("b"), Member("c")),
            fetched = listOf(Member("d"), Member("c", status = "fresh"), Member("a")),
            id = Member::id,
        )

        assertEquals(listOf(Member("d"), Member("a"), Member("c", status = "fresh")), merged)
    }

    @Test
    fun `a person listed twice is one face`() {
        val merged = mergeOnlineRoster(emptyList(), listOf(Member("a"), Member("a")), Member::id)

        assertEquals(listOf(Member("a")), merged)
    }

    @Test
    fun `a frame no newer than the snapshot is already in it`() {
        val ledger = ledger()
        ledger.applySnapshot(listOf(Member("a")), seq = 10)

        assertFalse(ledger.apply(RosterEvent.Leave("a", seq = 9)))
        assertFalse(ledger.apply(RosterEvent.Join(Member("b"), seq = 10)))
        assertTrue(ledger.apply(RosterEvent.Join(Member("b"), seq = 11)))
        assertEquals(listOf("b", "a"), ledger.members.map { it.id })
    }

    @Test
    fun `a frame older than one already applied for the same person is late`() {
        val ledger = ledger()
        ledger.applySnapshot(emptyList(), seq = 1)
        ledger.apply(RosterEvent.Join(Member("a"), seq = 5))

        assertFalse(ledger.apply(RosterEvent.Leave("a", seq = 4)))
        assertEquals(listOf("a"), ledger.members.map { it.id })
    }

    @Test
    fun `frames that arrive while a snapshot is out are applied at once and again over it`() {
        val ledger = ledger()
        ledger.beginSnapshot()
        assertTrue(ledger.apply(RosterEvent.Join(Member("late"), seq = 21)))
        ledger.applySnapshot(listOf(Member("a")), seq = 20)

        assertEquals(listOf("late", "a"), ledger.members.map { it.id })
    }

    @Test
    fun `a full shelf cut short asks for a snapshot once a departure makes room`() {
        val ledger = ledger(limit = 2)
        ledger.applySnapshot(listOf(Member("a"), Member("b")), seq = 1)
        assertTrue(ledger.isTruncated)
        assertFalse(ledger.hasRoomForUnseen)

        ledger.apply(RosterEvent.Leave("a", seq = 2))

        assertTrue(ledger.hasRoomForUnseen)
    }

    @Test
    fun `an arrival past the limit pushes the oldest off the shelf`() {
        val ledger = ledger(limit = 2)
        ledger.applySnapshot(listOf(Member("a"), Member("b")), seq = 1)
        ledger.apply(RosterEvent.Join(Member("c"), seq = 2))

        assertEquals(listOf("c", "a"), ledger.members.map { it.id })
    }

    @Test
    fun `presence versions admit a newer frame and a same-version snapshot only`() {
        assertTrue(admitsPresence(known = null, seq = 3, isSnapshot = false))
        assertTrue(admitsPresence(known = 3, seq = null, isSnapshot = false))
        assertFalse(admitsPresence(known = 3, seq = 3, isSnapshot = false))
        assertTrue(admitsPresence(known = 3, seq = 4, isSnapshot = false))
        assertTrue(admitsPresence(known = 3, seq = 3, isSnapshot = true))
        assertFalse(admitsPresence(known = 3, seq = 2, isSnapshot = true))
    }

    @Test
    fun `a first name labels a face, and namesakes alone get an initial`() {
        val labels = onlineShortNames(
            listOf(
                RosterName("1", "Анна", "Петрова", "Анна Петрова"),
                RosterName("2", "анна", "Смирнова", "анна Смирнова"),
                RosterName("3", "Олег", "Котов", "Олег Котов"),
                RosterName("4", "", "Без имени", "Пользователь"),
            ),
        )

        assertEquals("Анна П.", labels["1"])
        assertEquals("анна С.", labels["2"])
        assertEquals("Олег", labels["3"])
        assertEquals("Пользователь", labels["4"])
    }

    @Test
    fun `only someone online or seen at a known moment is anything but unknown`() {
        assertTrue(UserPresence(online = false, lastSeen = null).isUnknown)
        assertFalse(UserPresence.Online.isUnknown)
    }

    private fun ledger(limit: Int = 50) = OnlineRosterLedger<Member>(limit) { it.id }
}
