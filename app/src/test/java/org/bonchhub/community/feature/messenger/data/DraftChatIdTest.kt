package org.bonchhub.community.feature.messenger.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftChatIdTest {
    @Test
    fun `a negative id is a chat only this phone knows about`() {
        assertTrue(isDraftChatId(-1))
        assertFalse(isDraftChatId(19))
        assertFalse(isDraftChatId(0))
    }

    @Test
    fun `a draft follows the id the server issued for it`() {
        assertEquals(19, chatIdFor(openedWith = -1, cachedWithPeer = 19))
    }

    @Test
    fun `an id the server issued is never resolved by peer`() {
        assertEquals(19, chatIdFor(openedWith = 19, cachedWithPeer = 42))
    }

    @Test
    fun `an absent chat leaves the draft where it is`() {
        assertEquals(-1, chatIdFor(openedWith = -1, cachedWithPeer = null))
    }
}
