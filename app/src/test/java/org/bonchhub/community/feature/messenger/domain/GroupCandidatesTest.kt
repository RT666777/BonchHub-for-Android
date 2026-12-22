package org.bonchhub.community.feature.messenger.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class GroupCandidatesTest {
    private fun person(id: String, name: String, username: String? = null) =
        GroupCandidate(id, name, null, username?.let { "@$it" }, username)

    private val anna = person("a", "Анна Иванова", "anna")
    private val boris = person("b", "Борис Смирнов")
    private val vera = person("v", "Вера Козлова")

    @Test
    fun `with nothing typed it is friends, then chat partners who are not friends`() {
        val sections = candidateSections("", listOf(anna), listOf(anna, boris), listOf(vera))
        assertEquals(listOf(CandidateSource.FRIENDS, CandidateSource.RECENTS), sections.map { it.source })
        assertEquals(listOf("b"), sections[1].people.map { it.userId })
    }

    @Test
    fun `a query matches friends and chats by name or @name, then the directory without repeats`() {
        val sections = candidateSections("anna", listOf(anna), listOf(boris), listOf(anna, vera))
        assertEquals(CandidateSource.LOCAL_MATCHES, sections[0].source)
        assertEquals(listOf("a"), sections[0].people.map { it.userId })
        assertEquals(listOf("v"), sections[1].people.map { it.userId })
    }

    @Test
    fun `nothing anywhere is no sections`() {
        assertEquals(emptyList<CandidateSection>(), candidateSections("", emptyList(), emptyList(), emptyList()))
    }

    @Test
    fun `picking toggles, and a member already in the group cannot be picked`() {
        val picked = emptyList<GroupCandidate>().toggled(anna, emptySet())
        assertEquals(listOf("a"), picked.map { it.userId })
        assertEquals(emptyList<GroupCandidate>(), picked.toggled(anna, emptySet()))
        assertEquals(emptyList<GroupCandidate>(), emptyList<GroupCandidate>().toggled(boris, setOf("b")))
    }
}
