package org.bonchhub.community.feature.username.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsernameLinkTest {
    @Test
    fun `a link assembled for a name is parsed back to it`() {
        assertEquals("artem_v", usernameLinkOf(Username.link("artem_v")))
    }

    @Test
    fun `the at is not part of the link, because it is not part of the name`() {
        assertEquals(Username.link("artem"), Username.link("@artem"))
    }

    @Test
    fun `the demo build's own scheme is answered too, because the filter decides the scheme`() {
        assertEquals("artem", usernameLinkOf("bonchhub.demo://user/artem"))
    }

    @Test
    fun `another host of the same scheme is not a profile`() {
        assertNull(usernameLinkOf("bonchhub://link/artem"))
    }

    @Test
    fun `a name that could never be taken is refused here rather than at the server`() {
        assertNull(usernameLinkOf("bonchhub://user/2025"))
        assertNull(usernameLinkOf("bonchhub://user/ab"))
        assertNull(usernameLinkOf("bonchhub://user/artem.v"))
    }

    @Test
    fun `a link naming nobody is not a profile`() {
        assertNull(usernameLinkOf("bonchhub://user/"))
        assertNull(usernameLinkOf(null))
        assertNull(usernameLinkOf("   "))
    }

    @Test
    fun `a path deeper than one name is not a profile`() {
        assertNull(usernameLinkOf("bonchhub://user/artem/awards"))
    }
}
