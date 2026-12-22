package org.bonchhub.community.feature.onboarding.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.onboarding.domain.OnboardingAccent
import org.bonchhub.community.feature.onboarding.domain.OnboardingGlyph

@Immutable
data class OnboardingTab(
    val name: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val isFeed: Boolean,
    val isProfile: Boolean,
)

internal val OnboardingGlyph.icon: ImageVector
    @Composable get() = when (this) {
        OnboardingGlyph.HEART, OnboardingGlyph.FREE -> Icons.Filled.Favorite
        OnboardingGlyph.MEGAPHONE -> BonchIcons.Campaign
        OnboardingGlyph.GROUP_CHAT -> BonchIcons.Forum
        OnboardingGlyph.CALENDAR -> BonchIcons.EventAvailable
        OnboardingGlyph.EXAM -> BonchIcons.School
        OnboardingGlyph.BUG -> BonchIcons.Lightbulb
    }

internal val OnboardingAccent.colors: AccentColors
    @Composable get() = with(LocalAccentPalette.current) {
        when (this@colors) {
            OnboardingAccent.BLUE -> blue
            OnboardingAccent.INDIGO -> indigo
            OnboardingAccent.PURPLE -> purple
            OnboardingAccent.PINK -> pink
            OnboardingAccent.RED -> red
            OnboardingAccent.ORANGE -> orange
            OnboardingAccent.GREEN -> green
            OnboardingAccent.TEAL -> teal
            OnboardingAccent.CYAN -> cyan
        }
    }
