package org.bonchhub.community.feature.teachertags.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TeacherTagsBoardTest {
    private fun entry(id: String, agree: Int, disagree: Int = 0, vote: TeacherTagVote? = null, authored: Boolean = false) =
        TeacherTagEntry(
            tag = TeacherTag(id, id, TeacherTagCategory.ATTENDANCE, isPendingReview = false),
            agreeCount = agree,
            disagreeCount = disagree,
            myVote = vote,
            isAuthoredByMe = authored,
        )

    private val snapshot = TeacherTagsSnapshot(
        entries = listOf(
            entry("a", 2), entry("b", 10), entry("c", 5), entry("d", 1, vote = TeacherTagVote.AGREE),
            entry("e", 0), entry("f", 5), entry("g", 12, 11),
        ),
    )

    private val board = TeacherTagsBoard.arrange(snapshot)

    @Test
    fun `tags are ordered by weight, then by agreeing votes, then by catalog order`() {
        assertEquals(listOf("b", "c", "f", "a", "g", "d", "e"), board.entries.map { it.id })
    }

    @Test
    fun `the profile shows a weight of three and up, and the viewer's own agreeing vote`() {
        assertEquals(listOf("b", "c", "f", "d"), board.prominentEntries.map { it.id })
    }

    @Test
    fun `a disputed tag is not on the profile however many agree`() {
        assertFalse(board.prominentEntries.any { it.id == "g" })
    }

    @Test
    fun `the full list is every tag somebody voted for`() {
        assertEquals(listOf("b", "c", "f", "a", "g", "d"), board.listedEntries.map { it.id })
        assertTrue(board.hasMoreThanProminent)
    }

    @Test
    fun `taking a vote back moves no chip and removes no row until the board is arranged again`() {
        val withdrawn = snapshot.copy(
            entries = snapshot.entries.map { if (it.id == "d") it.copy(agreeCount = 0, myVote = null) else it },
        )
        val kept = board.withSnapshot(withdrawn)

        assertEquals(listOf("b", "c", "f", "d"), kept.prominentEntries.map { it.id })
        assertTrue(kept.listedEntries.any { it.id == "d" })
        assertEquals(0, kept.prominentEntries.first { it.id == "d" }.agreeCount)

        val rearranged = TeacherTagsBoard.arrange(withdrawn)
        assertFalse(rearranged.prominentEntries.any { it.id == "d" })
        assertFalse(rearranged.listedEntries.any { it.id == "d" })
    }

    @Test
    fun `a tag that appears between arrangements goes to the end`() {
        val grown = snapshot.copy(entries = listOf(entry("z", 40)) + snapshot.entries)
        assertEquals("z", board.withSnapshot(grown).entries.last().id)
    }

    @Test
    fun `the profile holds six at most`() {
        val crowded = TeacherTagsBoard.arrange(TeacherTagsSnapshot((1..9).map { entry("t$it", 20 - it) }))
        assertEquals(TeacherTagsBoard.PROMINENT_LIMIT, crowded.prominentEntries.size)
    }

    @Test
    fun `a limit stops only an increase`() {
        val full = TeacherTagsSnapshot(
            entries = (1..6).map { entry("t$it", 1, vote = TeacherTagVote.AGREE) } + entry("x", 0),
            limits = TeacherTagLimits.Standard,
        )
        assertEquals(TeacherTagLimitReached.Agree(6), full.limitReached(TeacherTagVote.AGREE, "x"))
        assertNull(full.limitReached(null, "t1"))
        assertNull(full.limitReached(TeacherTagVote.DISAGREE, "x"))
    }

    private fun tag(id: String, category: TeacherTagCategory = TeacherTagCategory.ATTENDANCE, pending: Boolean = false) =
        TeacherTag(id, id, category, isPendingReview = pending)

    private fun selection(selected: Set<String> = emptySet(), authored: Set<String> = emptySet(), tags: List<TeacherTag>) =
        TeacherTagSelection(
            tags = tags,
            limits = TeacherTagLimits(maxAgree = 3, maxDisagree = 3, maxCustomTags = 2),
            authoredIds = authored,
            initialSelection = selected,
        )

    @Test
    fun `at the agreeing limit the unmarked tags go dim and the marked ones still let go`() {
        val tags = (1..4).map { tag("t$it") }
        val picker = selection(tags = tags)
            .toggled(tags[0]).toggled(tags[1]).toggled(tags[2])

        assertTrue(picker.isAtAgreeLimit)
        assertFalse(picker.isEnabled(tags[3]))
        assertEquals(picker, picker.toggled(tags[3]))
        assertTrue(picker.toggled(tags[0]).isEnabled(tags[3]))
    }

    @Test
    fun `a draft is an agreeing vote, and the same wording twice is one draft`() {
        val picker = selection(tags = listOf(tag("t1"))).creating("Разрешает ноут").creating("разрешает  ноут!")

        assertEquals(listOf("Разрешает ноут"), picker.drafts)
        assertEquals(1, picker.agreeCount)
        assertTrue(picker.hasChanges)
        assertTrue(picker.isSelected(picker.pool.last()))
    }

    @Test
    fun `an unmarked pending tag of one's own frees its place, an approved one does not`() {
        val pending = tag("custom.1", TeacherTagCategory.CUSTOM, pending = true)
        val approved = tag("custom.2", TeacherTagCategory.CUSTOM)
        val picker = selection(selected = setOf(pending.id), authored = setOf(pending.id, approved.id), tags = listOf(pending, approved))

        assertEquals(TeacherTagLimitReached.CustomTags(2), picker.creationLimit)
        assertNull(picker.toggled(pending).creationLimit)
    }

    @Test
    fun `the picker keeps disputes it does not show and votes it cannot see`() {
        val tags = listOf(tag("a"), tag("b"), tag("c"))
        val picker = selection(selected = setOf("a"), tags = tags).toggled(tags[1])

        val votes = picker.votes(
            mapOf(
                "a" to TeacherTagVote.AGREE,
                "c" to TeacherTagVote.DISAGREE,
                "punctuality.on_time" to TeacherTagVote.AGREE,
            ),
        )

        assertEquals(
            mapOf(
                "a" to TeacherTagVote.AGREE,
                "b" to TeacherTagVote.AGREE,
                "c" to TeacherTagVote.DISAGREE,
                "punctuality.on_time" to TeacherTagVote.AGREE,
            ),
            votes,
        )
    }

    @Test
    fun `agreeing in the picker replaces a dispute on the same tag`() {
        val tags = listOf(tag("a"))
        val votes = selection(tags = tags).toggled(tags[0]).votes(mapOf("a" to TeacherTagVote.DISAGREE))
        assertEquals(mapOf("a" to TeacherTagVote.AGREE), votes)
    }

}
