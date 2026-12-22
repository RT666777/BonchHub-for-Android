package org.bonchhub.community.feature.onboarding.domain

import androidx.compose.runtime.Immutable

@Immutable
data class OnboardingSettingsFacts(
    val signedIn: Boolean,
    val feedTabEnabled: Boolean,
    val profilePublic: Boolean?,
)

fun offersSettingsPage(facts: OnboardingSettingsFacts): Boolean =
    facts.signedIn && (!facts.feedTabEnabled || facts.profilePublic != true)

@Immutable
data class OnboardingSettingsRows(
    val offersPublicProfile: Boolean,
    val offersFeedTab: Boolean,
) {
    companion object {
        val Everything = OnboardingSettingsRows(offersPublicProfile = true, offersFeedTab = true)
    }
}

fun settingsRowsOf(feedTabEnabledAtPresentation: Boolean, profilePublicNow: Boolean?): OnboardingSettingsRows {
    val feed = !feedTabEnabledAtPresentation
    return OnboardingSettingsRows(
        offersPublicProfile = profilePublicNow != true || !feed,
        offersFeedTab = feed,
    )
}

@Immutable
data class OnboardingSettingsChoice(
    val opensProfile: Boolean = true,
    val addsFeedTab: Boolean = true,
)

@Immutable
data class OnboardingSettingsWrites(
    val enableFeedTab: Boolean,
    val openProfile: Boolean,
) {
    val changesAnything: Boolean get() = enableFeedTab || openProfile
}

fun settingsWritesOf(
    rows: OnboardingSettingsRows,
    choice: OnboardingSettingsChoice,
    feedTabEnabledNow: Boolean,
    profilePublicNow: Boolean?,
): OnboardingSettingsWrites = OnboardingSettingsWrites(
    enableFeedTab = rows.offersFeedTab && choice.addsFeedTab && !feedTabEnabledNow,
    openProfile = rows.offersPublicProfile && choice.opensProfile && profilePublicNow != true,
)

fun showsPublicProfile(rows: OnboardingSettingsRows, choice: OnboardingSettingsChoice, profilePublicNow: Boolean?): Boolean =
    if (rows.offersPublicProfile) choice.opensProfile else profilePublicNow == true

fun showsFeedTab(rows: OnboardingSettingsRows, choice: OnboardingSettingsChoice, feedTabEnabledNow: Boolean): Boolean =
    if (rows.offersFeedTab) choice.addsFeedTab || feedTabEnabledNow else feedTabEnabledNow
