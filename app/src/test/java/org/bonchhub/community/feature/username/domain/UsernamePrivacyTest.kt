package org.bonchhub.community.feature.username.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsernamePrivacyTest {
    @Test
    fun `a hidden profile is asked to be opened before the name is saved`() {
        assertTrue(usernameNeedsPublicProfile(false))
    }

    @Test
    fun `a public profile saves without being asked anything`() {
        assertFalse(usernameNeedsPublicProfile(true))
    }

    @Test
    fun `not knowing lets the save through rather than guessing that the profile is hidden`() {
        assertFalse(usernameNeedsPublicProfile(null))
    }
}
