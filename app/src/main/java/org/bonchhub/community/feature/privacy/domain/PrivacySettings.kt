package org.bonchhub.community.feature.privacy.domain

import androidx.compose.runtime.Immutable

@Immutable
data class PrivacySettings(
    val isProfilePublic: Boolean,
    val isListedInLeaderboards: Boolean,
)
