package org.bonchhub.community.feature.wall.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReactionsTest {
    private fun summary(vararg counts: Pair<String, Int>, mine: String? = null, version: Long, known: Boolean = true) =
        ReactionSummary(counts.map { ReactionCount(it.first, it.second) }, mine, version, known)

    @Test
    fun `a stale summary by version is dropped whole`() {
        val current = summary("🔥" to 3, version = 5)
        assertEquals(current, current.merged(summary("🔥" to 1, version = 4)))
    }

    @Test
    fun `a frame's summary does not erase the viewer's own reaction`() {
        val mine = summary("🔥" to 1, mine = "🔥", version = 2)
        val frame = summary("🔥" to 2, version = 3, known = false)
        val merged = mine.merged(frame)
        assertEquals(listOf(ReactionCount("🔥", 2)), merged.counts)
        assertEquals("🔥", merged.knownMine)
        assertTrue(merged.isMineKnown)
    }

    @Test
    fun `choosing another reaction moves one's vote without reordering the chips`() {
        val shown = summary("👍" to 2, "🔥" to 1, mine = "👍", version = 1).showing("🔥")
        assertEquals(listOf(ReactionCount("👍", 1), ReactionCount("🔥", 2)), shown.counts)
        assertEquals("🔥", shown.mine)
    }

    @Test
    fun `a new reaction goes last and an emptied one disappears`() {
        val shown = summary("👍" to 1, mine = "👍", version = 1).showing("🍌")
        assertEquals(listOf(ReactionCount("🍌", 1)), shown.counts)
        assertNull(summary("👍" to 1, mine = "👍", version = 1).showing(null).counts.firstOrNull())
    }

    @Test
    fun `an unknown own reaction is not taken off anything`() {
        val shown = summary("👍" to 1, version = 1, known = false).showing("🔥")
        assertEquals(listOf(ReactionCount("👍", 1), ReactionCount("🔥", 1)), shown.counts)
    }

    @Test
    fun `the heart with and without its selector is one reaction`() {
        assertEquals(ReactionCatalog.canonical("❤️"), ReactionCatalog.canonical("❤"))
        assertEquals("❤️", ReactionCatalog.display(ReactionCatalog.canonical("❤")))
    }

    @Test
    fun `the double tap's heart is one the server accepts, and the server's heart is recognised as it`() {
        assertTrue(ReactionCatalog.DoubleTap in ReactionCatalog.All)
        assertEquals("❤", ReactionCatalog.canonical(ReactionCatalog.DoubleTap))
    }

    @Test
    fun `an emoji this build does not know is still drawn as an emoji`() {
        assertEquals("☕️", ReactionCatalog.display("☕"))
        assertEquals("🦄", ReactionCatalog.display("🦄"))
    }

    @Test
    fun `the viewer's reaction shows at once and the answer settles it`() {
        val book = ReactionIntentBook<Long>()
        book.apply(summary("🔥" to 1, version = 1), 7)
        book.begin(7, "🔥")
        assertEquals(listOf(ReactionCount("🔥", 2)), book.reactions(7)?.counts)

        assertTrue(book.applyResponse(summary("🔥" to 2, mine = "🔥", version = 2), 7))
        assertNull(book.desired(7))
        assertEquals("🔥", book.mine(7))
    }

    @Test
    fun `a frame arriving while the write is in flight is held, not counted twice`() {
        val book = ReactionIntentBook<Long>()
        book.apply(summary(version = 0), 1)
        book.begin(1, "👍")
        book.apply(summary("👍" to 1, version = 1, known = false), 1)
        assertEquals(listOf(ReactionCount("👍", 1)), book.reactions(1)?.counts)

        assertTrue(book.applyResponse(summary("👍" to 1, mine = "👍", version = 1), 1))
        assertEquals(listOf(ReactionCount("👍", 1)), book.reactions(1)?.counts)
    }

    @Test
    fun `a change of mind while in flight is asked for again`() {
        val book = ReactionIntentBook<Long>()
        book.apply(summary(version = 0), 1)
        book.begin(1, "👍")
        book.begin(1, "🔥")
        assertFalse(book.applyResponse(summary("👍" to 1, mine = "👍", version = 1), 1))
        assertEquals(ReactionIntentBook.Desired("🔥"), book.desired(1))
        assertEquals("🔥", book.mine(1))
    }

    @Test
    fun `a failed write shows what the server knows, with what was held`() {
        val book = ReactionIntentBook<Long>()
        book.apply(summary("👍" to 1, version = 1), 1)
        book.begin(1, "🔥")
        book.apply(summary("👍" to 2, version = 2, known = false), 1)
        book.abandon(1)
        assertEquals(listOf(ReactionCount("👍", 2)), book.reactions(1)?.counts)
        assertNull(book.desired(1))
    }
}
