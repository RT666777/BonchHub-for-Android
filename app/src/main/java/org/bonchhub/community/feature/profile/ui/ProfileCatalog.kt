package org.bonchhub.community.feature.profile.ui

import androidx.annotation.StringRes
import org.bonchhub.community.R
import org.bonchhub.community.navigation.ProfileAppDestination
import org.bonchhub.community.navigation.ProfileCalendarDestination
import org.bonchhub.community.navigation.ProfileDeleteAccountDestination
import org.bonchhub.community.navigation.ProfileEditDestination
import org.bonchhub.community.navigation.ProfileMySuggestionsDestination
import org.bonchhub.community.navigation.ProfileNotificationsDestination
import org.bonchhub.community.navigation.ProfilePrivacyDestination
import org.bonchhub.community.navigation.ProfileRoadmapDestination
import org.bonchhub.community.navigation.ProfileSessionsDestination
import org.bonchhub.community.navigation.ProfileSuggestionDestination

enum class ProfileSection(
    @param:StringRes val titleRes: Int,
    val entries: List<ProfileEntry>,
) {
    SETTINGS(
        titleRes = R.string.profile_section_settings,
        entries = listOf(
            ProfileEntry.NOTIFICATIONS,
            ProfileEntry.CALENDAR,
            ProfileEntry.PRIVACY,
            ProfileEntry.APP,
        ),
    ),

    FEEDBACK(
        titleRes = R.string.profile_section_feedback,
        entries = listOf(
            ProfileEntry.SUGGESTION,
            ProfileEntry.MY_SUGGESTIONS,
            ProfileEntry.ROADMAP,
        ),
    ),

    ACCOUNT(
        titleRes = R.string.profile_section_account,
        entries = listOf(
            ProfileEntry.SESSIONS,
            ProfileEntry.SIGN_OUT,
            ProfileEntry.DELETE_ACCOUNT,
        ),
    ),
}

enum class ProfileEntry(
    val route: Any?,
    @param:StringRes val titleRes: Int,
    @param:StringRes val subtitleRes: Int,
    @param:StringRes val pendingBodyRes: Int? = null,
) {
    NOTIFICATIONS(
        route = ProfileNotificationsDestination,
        titleRes = R.string.profile_notifications,
        subtitleRes = R.string.profile_notifications_subtitle,
    ),
    CALENDAR(
        route = ProfileCalendarDestination,
        titleRes = R.string.profile_calendar,
        subtitleRes = R.string.profile_calendar_subtitle,
    ),
    PRIVACY(
        route = ProfilePrivacyDestination,
        titleRes = R.string.profile_privacy,
        subtitleRes = R.string.profile_privacy_subtitle,
    ),
    APP(
        route = ProfileAppDestination,
        titleRes = R.string.profile_app,
        subtitleRes = R.string.profile_app_subtitle,
    ),

    SUGGESTION(
        route = ProfileSuggestionDestination,
        titleRes = R.string.suggestion_title,
        subtitleRes = R.string.suggestion_subtitle,
    ),

    MY_SUGGESTIONS(
        route = ProfileMySuggestionsDestination,
        titleRes = R.string.my_suggestions_title,
        subtitleRes = R.string.my_suggestions_subtitle,
    ),
    ROADMAP(
        route = ProfileRoadmapDestination,
        titleRes = R.string.roadmap_title,
        subtitleRes = R.string.roadmap_subtitle,
    ),
    SESSIONS(
        route = ProfileSessionsDestination,
        titleRes = R.string.profile_sessions,
        subtitleRes = R.string.profile_sessions_subtitle,
        pendingBodyRes = R.string.profile_sessions_pending,
    ),
    SIGN_OUT(
        route = null,
        titleRes = R.string.profile_sign_out,
        subtitleRes = R.string.profile_sign_out_subtitle,
    ),

    DELETE_ACCOUNT(
        route = ProfileDeleteAccountDestination,
        titleRes = R.string.profile_delete_account,
        subtitleRes = R.string.profile_delete_account_subtitle,
        pendingBodyRes = R.string.profile_delete_account_pending,
    ),

    EDIT(
        route = ProfileEditDestination,
        titleRes = R.string.profile_edit,
        subtitleRes = R.string.profile_edit_subtitle,
    ),
    ;

    val isPending: Boolean get() = pendingBodyRes != null
}
