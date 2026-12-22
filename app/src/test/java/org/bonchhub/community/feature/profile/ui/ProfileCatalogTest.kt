package org.bonchhub.community.feature.profile.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileCatalogTest {
    private val listed = ProfileSection.entries.flatMap { it.entries }

    @Test
    fun `every row is listed in exactly one section, except the one in the app bar`() {
        val expected = ProfileEntry.entries - ProfileEntry.EDIT

        assertEquals(expected, listed.distinct())
        assertEquals(expected.size, listed.size)
    }

    @Test
    fun `no two rows open the same page`() {
        val routes = ProfileEntry.entries.mapNotNull { it.route }

        assertEquals(routes.size, routes.distinct().size)
    }

    @Test
    fun `signing out is the only row with no page behind it`() {
        val withoutRoute = ProfileEntry.entries.filter { it.route == null }

        assertEquals(listOf(ProfileEntry.SIGN_OUT), withoutRoute)
    }
}
