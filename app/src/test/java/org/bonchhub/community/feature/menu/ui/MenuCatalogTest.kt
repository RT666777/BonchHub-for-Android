package org.bonchhub.community.feature.menu.ui

import org.bonchhub.community.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuCatalogTest {
    @Test
    fun `«Знакомства» are in the menu only when the build offers them`() {
        val listed = MenuSection.entries.flatMap { it.entries }
        assertEquals(BuildConfig.DATING_ENABLED, MenuEntry.DATING in listed)
    }

    @Test
    fun `hiding «Знакомства» hides nothing else`() {
        MenuEntry.entries.filter { it != MenuEntry.DATING }.forEach { assertTrue(it.name, it.isAvailable) }
    }

    @Test
    fun `an entry opens either a screen or a site over https`() {
        MenuEntry.entries.forEach { entry ->
            assertTrue(entry.name, (entry.route == null) != (entry.url == null))
            assertTrue(entry.name, entry.url?.startsWith("https://") != false)
        }
    }
}
