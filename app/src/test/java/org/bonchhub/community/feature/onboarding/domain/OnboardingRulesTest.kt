package org.bonchhub.community.feature.onboarding.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingRulesTest {
    private val page = OnboardingFeaturePage(
        titleRes = 1,
        subtitleRes = 2,
        screenshotRes = 3,
        glyph = OnboardingGlyph.HEART,
        accent = OnboardingAccent.PINK,
    )
    private val intro = OnboardingIntro(titleRes = 4, subtitleRes = 5, continueRes = 6, notes = emptyList())
    private val settings = OnboardingSettingsPage(titleRes = 7, zoom = 1.45f, anchor = ZoomAnchor(0.5f, 1f), saveRes = 8)
    private val release = OnboardingRelease(key = "2", intro = intro, pages = listOf(page, page), settings = settings)

    @Test
    fun `a clean install and an install from before onboarding both see the release`() {
        assertTrue(shouldPresentOnboarding(release, seenKey = null))
    }

    @Test
    fun `an earlier release seen is not this one seen`() {
        assertTrue(shouldPresentOnboarding(release, seenKey = "1"))
    }

    @Test
    fun `the release completed is not shown again`() {
        assertFalse(shouldPresentOnboarding(release, seenKey = "2"))
    }

    @Test
    fun `a release with no pages of its own is never shown, even to a clean install`() {
        assertFalse(shouldPresentOnboarding(release.copy(pages = emptyList()), seenKey = null))
    }

    @Test
    fun `the intro leads, the pages follow, the settings close only when offered`() {
        val offered = onboardingSlides(release, offersSettings = true)
        assertEquals(
            listOf(OnboardingSlide.Intro::class, OnboardingSlide.Feature::class, OnboardingSlide.Feature::class, OnboardingSlide.Settings::class),
            offered.map { it::class },
        )
        assertEquals(3, onboardingSlides(release, offersSettings = false).size)
    }

    @Test
    fun `a release without a settings page has none to offer`() {
        val slides = onboardingSlides(release.copy(settings = null), offersSettings = true)
        assertTrue(slides.none { it is OnboardingSlide.Settings })
    }

    @Test
    fun `only a frame zoomed at its bottom edge fades the top of the window`() {
        assertTrue(OnboardingSlide.Settings(settings).fadesTop)
        assertFalse(OnboardingSlide.Feature(page.copy(zoom = 1.4f, anchor = ZoomAnchor(0.5f, 0.1f))).fadesTop)
        assertFalse(OnboardingSlide.Feature(page.copy(zoom = 1f, anchor = ZoomAnchor(0.5f, 1f))).fadesTop)
    }

    @Test
    fun `the current release has pages, a key, and no zoom below the whole phone`() {
        assertTrue(CurrentOnboardingRelease.pages.isNotEmpty())
        assertTrue(CurrentOnboardingRelease.key.isNotBlank())
        assertTrue(CurrentOnboardingRelease.pages.all { it.zoom >= 1f })
    }
}
