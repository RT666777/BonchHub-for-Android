package org.bonchhub.community.feature.messenger.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MessageReactionsTest {
    private val me = "me"
    private fun chip(emoji: String, vararg who: String) = MessageReaction(emoji, who.size, who.toList())

    @Test
    fun `a new reaction goes at the end and the old one is taken off`() {
        val shown = reactionsShowing(listOf(chip("❤", me, "a"), chip("👍", "b")), me, "🔥")
        assertEquals(listOf(chip("❤", "a"), chip("👍", "b"), chip("🔥", me)), shown)
    }

    @Test
    fun `an emptied chip goes and the others do not move`() {
        val shown = reactionsShowing(listOf(chip("👍", "b"), chip("❤", me), chip("🔥", "c")), me, null)
        assertEquals(listOf(chip("👍", "b"), chip("🔥", "c")), shown)
    }

    @Test
    fun `joining a chip adds the viewer to it`() {
        val shown = reactionsShowing(listOf(chip("❤", "a")), me, "❤")
        assertEquals(listOf(chip("❤", "a", me)), shown)
    }

    @Test
    fun `a summary that already has the choice is not counted twice`() {
        val known = listOf(chip("❤", "a", me))
        assertSame(known, reactionsShowing(known, me, "❤"))
    }

    @Test
    fun `faces while few and all known, a number in a crowded group`() {
        val pair = listOf(chip("❤", "a", me))
        assertTrue(showsReactorFaces(pair[0], pair, isGroup = false))
        val group = listOf(chip("❤", "a", "b"), chip("👍", "c", "d"))
        assertFalse(showsReactorFaces(group[0], group, isGroup = true))
        assertTrue(showsReactorFaces(group[0], group, isGroup = false))
        val unknown = MessageReaction("❤", 2, listOf("a"))
        assertFalse(showsReactorFaces(unknown, listOf(unknown), isGroup = false))
    }

    @Test
    fun `an unseen reaction stands in for the last message only until something newer is written`() {
        val unseen = UnseenReaction(1, "a", "❤", Instant.parse("2026-11-26T10:00:00Z"), "текст")
        assertTrue(unseen.outranks(Instant.parse("2026-11-26T09:59:00Z")))
        assertTrue(unseen.outranks(Instant.parse("2026-11-26T10:00:00Z")))
        assertFalse(unseen.outranks(Instant.parse("2026-11-26T10:01:00Z")))
    }
}
