package org.bonchhub.community.feature.onboarding.domain

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.R

val CurrentOnboardingRelease = OnboardingRelease(
    key = "1",
    intro = OnboardingIntro(
        titleRes = R.string.onboarding_intro_title,
        subtitleRes = R.string.onboarding_intro_subtitle,
        continueRes = R.string.onboarding_intro_continue,
        notes = listOf(
            OnboardingNote(
                glyph = OnboardingGlyph.FREE,
                accent = OnboardingAccent.PINK,
                titleRes = R.string.onboarding_note_free_title,
                textRes = R.string.onboarding_note_free_text,
            ),
            OnboardingNote(
                glyph = OnboardingGlyph.BUG,
                accent = OnboardingAccent.ORANGE,
                titleRes = R.string.onboarding_note_bug_title,
                textRes = R.string.onboarding_note_bug_text,
            ),
        ),
    ),
    pages = datingPages() + listOf(
        OnboardingFeaturePage(
            titleRes = R.string.onboarding_group_title,
            subtitleRes = R.string.onboarding_group_subtitle,
            screenshotRes = R.drawable.onboarding_group,
            glyph = OnboardingGlyph.MEGAPHONE,
            accent = OnboardingAccent.PURPLE,
            zoom = 1.4f,
            anchor = ZoomAnchor(0.5f, 0.1f),
        ),
        OnboardingFeaturePage(
            titleRes = R.string.onboarding_group_chat_title,
            subtitleRes = R.string.onboarding_group_chat_subtitle,
            screenshotRes = R.drawable.onboarding_group_chat,
            glyph = OnboardingGlyph.GROUP_CHAT,
            accent = OnboardingAccent.BLUE,
        ),
        OnboardingFeaturePage(
            titleRes = R.string.onboarding_exams_title,
            subtitleRes = R.string.onboarding_exams_subtitle,
            screenshotRes = R.drawable.onboarding_exams,
            glyph = OnboardingGlyph.EXAM,
            accent = OnboardingAccent.ORANGE,
            zoom = 1.3f,
            anchor = ZoomAnchor(0.5f, 0.1f),
        ),
        OnboardingFeaturePage(
            titleRes = R.string.onboarding_calendar_title,
            subtitleRes = R.string.onboarding_calendar_subtitle,
            screenshotRes = R.drawable.onboarding_calendar,
            glyph = OnboardingGlyph.CALENDAR,
            accent = OnboardingAccent.RED,
            zoom = 1.3f,
            anchor = ZoomAnchor(0.5f, 0.1f),
        ),
    ),
    settings = OnboardingSettingsPage(
        titleRes = R.string.onboarding_settings_title,
        zoom = 1.45f,
        anchor = ZoomAnchor(0.5f, 1f),
        saveRes = R.string.onboarding_settings_save,
    ),
)

private fun datingPages(): List<OnboardingFeaturePage> =
    if (!BuildConfig.DATING_ENABLED) {
        emptyList()
    } else {
        listOf(
            OnboardingFeaturePage(
                titleRes = R.string.onboarding_dating_title,
                subtitleRes = R.string.onboarding_dating_subtitle,
                screenshotRes = R.drawable.onboarding_dating,
                glyph = OnboardingGlyph.HEART,
                accent = OnboardingAccent.PINK,
            ),
        )
    }
