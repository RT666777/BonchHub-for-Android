package org.bonchhub.community.feature.onboarding.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingSettingsRulesTest {
    @Test
    fun `signed out there is no page - no profile to open and no feed of one's own`() {
        assertFalse(offersSettingsPage(OnboardingSettingsFacts(signedIn = false, feedTabEnabled = false, profilePublic = false)))
    }

    @Test
    fun `with the feed in the bar and the profile open there is nothing to offer`() {
        assertFalse(offersSettingsPage(OnboardingSettingsFacts(signedIn = true, feedTabEnabled = true, profilePublic = true)))
    }

    @Test
    fun `either setting still off is reason enough for the page`() {
        assertTrue(offersSettingsPage(OnboardingSettingsFacts(signedIn = true, feedTabEnabled = false, profilePublic = true)))
        assertTrue(offersSettingsPage(OnboardingSettingsFacts(signedIn = true, feedTabEnabled = true, profilePublic = false)))
    }

    @Test
    fun `a visibility never read on this phone counts as something to offer`() {
        assertTrue(offersSettingsPage(OnboardingSettingsFacts(signedIn = true, feedTabEnabled = true, profilePublic = null)))
    }

    @Test
    fun `rows offer only what is still off`() {
        assertEquals(
            OnboardingSettingsRows(offersPublicProfile = false, offersFeedTab = true),
            settingsRowsOf(feedTabEnabledAtPresentation = false, profilePublicNow = true),
        )
        assertEquals(
            OnboardingSettingsRows(offersPublicProfile = true, offersFeedTab = true),
            settingsRowsOf(feedTabEnabledAtPresentation = false, profilePublicNow = false),
        )
    }

    @Test
    fun `a page that turned out to have nothing to offer keeps its one row rather than none`() {
        val rows = settingsRowsOf(feedTabEnabledAtPresentation = true, profilePublicNow = true)
        assertEquals(OnboardingSettingsRows(offersPublicProfile = true, offersFeedTab = false), rows)
        assertFalse(settingsWritesOf(rows, OnboardingSettingsChoice(), feedTabEnabledNow = true, profilePublicNow = true).changesAnything)
    }

    @Test
    fun `saving with both switches on turns on both`() {
        val rows = OnboardingSettingsRows(offersPublicProfile = true, offersFeedTab = true)
        val writes = settingsWritesOf(rows, OnboardingSettingsChoice(), feedTabEnabledNow = false, profilePublicNow = false)
        assertEquals(OnboardingSettingsWrites(enableFeedTab = true, openProfile = true), writes)
    }

    @Test
    fun `a switch turned off means do not turn on, never turn off`() {
        val rows = OnboardingSettingsRows(offersPublicProfile = true, offersFeedTab = true)
        val writes = settingsWritesOf(
            rows,
            OnboardingSettingsChoice(opensProfile = false, addsFeedTab = false),
            feedTabEnabledNow = false,
            profilePublicNow = false,
        )
        assertFalse(writes.changesAnything)
    }

    @Test
    fun `a retry after the profile was refused does not send the feed again`() {
        val rows = OnboardingSettingsRows(offersPublicProfile = true, offersFeedTab = true)
        val retry = settingsWritesOf(rows, OnboardingSettingsChoice(), feedTabEnabledNow = true, profilePublicNow = false)
        assertEquals(OnboardingSettingsWrites(enableFeedTab = false, openProfile = true), retry)
    }

    @Test
    fun `the debug page offers everything but writes only what is off`() {
        val writes = settingsWritesOf(
            OnboardingSettingsRows.Everything,
            OnboardingSettingsChoice(),
            feedTabEnabledNow = true,
            profilePublicNow = true,
        )
        assertFalse(writes.changesAnything)
    }

    @Test
    fun `the live screen shows the switches, and the truth where there is no switch`() {
        val feedOnly = OnboardingSettingsRows(offersPublicProfile = false, offersFeedTab = true)
        val choice = OnboardingSettingsChoice(opensProfile = false, addsFeedTab = false)
        assertTrue(showsPublicProfile(feedOnly, choice, profilePublicNow = true))
        assertFalse(showsFeedTab(feedOnly, choice, feedTabEnabledNow = false))
        assertFalse(showsPublicProfile(OnboardingSettingsRows.Everything, choice, profilePublicNow = true))
    }

    @Test
    fun `a feed already in the bar stays in the picture whatever its switch says`() {
        val choice = OnboardingSettingsChoice(addsFeedTab = false)
        assertTrue(showsFeedTab(OnboardingSettingsRows.Everything, choice, feedTabEnabledNow = true))
    }
}
