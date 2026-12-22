package org.bonchhub.community.feature.users.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DirectorySearchMatchTest {
    private val artem = user(name = "Саша Невский", username = "nevsky")
    private val nameless = user(name = "Марина", username = null)

    @Test
    fun `a substring of the name matches as typed`() {
        assertEquals(DirectoryMatch.NAME, artem.directorySearchMatch("невск"))
        assertEquals(DirectoryMatch.NAME, artem.directorySearchMatch("Саша"))
    }

    @Test
    fun `a handle matches with or without its at`() {
        assertEquals(DirectoryMatch.USERNAME, artem.directorySearchMatch("nevsky"))
        assertEquals(DirectoryMatch.USERNAME, artem.directorySearchMatch("@nevs"))
    }

    @Test
    fun `the name wins when both match`() {
        val both = user(name = "Nevsky Ivan", username = "nevsky")
        assertEquals(DirectoryMatch.NAME, both.directorySearchMatch("nevs"))
    }

    @Test
    fun `somebody with no handle is matched on their name alone`() {
        assertEquals(DirectoryMatch.NAME, nameless.directorySearchMatch("мари"))
        assertNull(nameless.directorySearchMatch("nevsky"))
    }

    @Test
    fun `an empty query matches nobody, because nothing was asked`() {
        assertNull(artem.directorySearchMatch(""))
        assertNull(artem.directorySearchMatch("   "))
        assertNull(artem.directorySearchMatch("@"))
    }

    private fun user(name: String, username: String?) = PublicUser(
        userId = "u1",
        displayName = name,
        firstName = name.substringBefore(' '),
        lastName = name.substringAfter(' ', ""),
        status = null,
        about = null,
        avatarUrl = null,
        username = username,
        emoji = null,
        badges = emptyList(),
        roles = emptyList(),
    )
}
