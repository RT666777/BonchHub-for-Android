package org.bonchhub.community.feature.onboarding.domain

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable

@Immutable
data class OnboardingRelease(
    val key: String,
    val intro: OnboardingIntro?,
    val pages: List<OnboardingFeaturePage>,
    val settings: OnboardingSettingsPage?,
)

@Immutable
data class OnboardingFeaturePage(
    @param:StringRes val titleRes: Int,
    @param:StringRes val subtitleRes: Int,
    @param:DrawableRes val screenshotRes: Int,
    val glyph: OnboardingGlyph,
    val accent: OnboardingAccent,
    val zoom: Float = 1f,
    val anchor: ZoomAnchor = ZoomAnchor.Center,
)

@Immutable
data class OnboardingIntro(
    @param:StringRes val titleRes: Int,
    @param:StringRes val subtitleRes: Int,
    @param:StringRes val continueRes: Int,
    val notes: List<OnboardingNote>,
)

@Immutable
data class OnboardingNote(
    val glyph: OnboardingGlyph,
    val accent: OnboardingAccent,
    @param:StringRes val titleRes: Int,
    @param:StringRes val textRes: Int,
)

@Immutable
data class OnboardingSettingsPage(
    @param:StringRes val titleRes: Int,
    val zoom: Float,
    val anchor: ZoomAnchor,
    @param:StringRes val saveRes: Int,
)

@Immutable
data class ZoomAnchor(val x: Float, val y: Float) {
    companion object {
        val Center = ZoomAnchor(0.5f, 0.5f)
    }
}

enum class OnboardingGlyph { HEART, MEGAPHONE, GROUP_CHAT, CALENDAR, EXAM, FREE, BUG }

enum class OnboardingAccent { BLUE, INDIGO, PURPLE, PINK, RED, ORANGE, GREEN, TEAL, CYAN }

@Immutable
sealed interface OnboardingSlide {
    val zoom: Float
    val anchor: ZoomAnchor

    data class Intro(val page: OnboardingIntro) : OnboardingSlide {
        override val zoom get() = 1f
        override val anchor get() = ZoomAnchor.Center
    }

    data class Feature(val page: OnboardingFeaturePage) : OnboardingSlide {
        override val zoom get() = page.zoom
        override val anchor get() = page.anchor
    }

    data class Settings(val page: OnboardingSettingsPage) : OnboardingSlide {
        override val zoom get() = page.zoom
        override val anchor get() = page.anchor
    }
}

val OnboardingSlide.fadesTop: Boolean
    get() = zoom > 1f && anchor.y > 0.5f

fun onboardingSlides(release: OnboardingRelease, offersSettings: Boolean): List<OnboardingSlide> = buildList {
    release.intro?.let { add(OnboardingSlide.Intro(it)) }
    release.pages.forEach { add(OnboardingSlide.Feature(it)) }
    if (offersSettings) release.settings?.let { add(OnboardingSlide.Settings(it)) }
}

fun shouldPresentOnboarding(release: OnboardingRelease, seenKey: String?): Boolean =
    release.pages.isNotEmpty() && seenKey != release.key
