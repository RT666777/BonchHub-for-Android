package org.bonchhub.community.feature.identitylink.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IdentityLinkDeepLinkTest {
    private val code = "Hk3rT9xQ2vLmNp01_aB-cD"

    @Test
    fun `a link of the one shape this app answers yields its code`() {
        assertEquals(code, identityLinkCodeOf("bonchhub://link/$code"))
    }

    @Test
    fun `the demo build's own scheme is answered too, because the filter is what decides the scheme`() {
        assertEquals(code, identityLinkCodeOf("bonchhub.demo://link/$code"))
    }

    @Test
    fun `the code keeps its case`() {
        val mixed = "AbCdEfGhIjKlMnOpQrSt"
        assertEquals(mixed, identityLinkCodeOf("bonchhub://link/$mixed"))
    }

    @Test
    fun `a trailing slash is not part of the code`() {
        assertEquals(code, identityLinkCodeOf("bonchhub://link/$code/"))
    }

    @Test
    fun `another host of the same scheme is not a confirmation`() {
        assertNull(identityLinkCodeOf("bonchhub://schedule/$code"))
    }

    @Test
    fun `a code with a path after it is not a code`() {
        assertNull(identityLinkCodeOf("bonchhub://link/$code/approve"))
    }

    @Test
    fun `a truncated code is refused rather than sent to the server`() {
        assertNull(identityLinkCodeOf("bonchhub://link/Hk3rT9"))
    }

    @Test
    fun `a code carrying anything outside the alphabet is refused`() {
        assertNull(identityLinkCodeOf("bonchhub://link/Hk3rT9xQ2vLmNp01.aB%20cD"))
    }

    @Test
    fun `the link with no code at all is not one`() {
        assertNull(identityLinkCodeOf("bonchhub://link"))
        assertNull(identityLinkCodeOf("bonchhub://link/"))
    }

    @Test
    fun `anything that is not an address is simply not one`() {
        assertNull(identityLinkCodeOf(null))
        assertNull(identityLinkCodeOf(""))
        assertNull(identityLinkCodeOf("   "))
        assertNull(identityLinkCodeOf("не ссылка"))
    }
}
