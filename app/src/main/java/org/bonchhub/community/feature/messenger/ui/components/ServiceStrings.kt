package org.bonchhub.community.feature.messenger.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import org.bonchhub.community.R
import org.bonchhub.community.feature.messenger.domain.ServiceStrings

@Composable
fun rememberServiceStrings(): ServiceStrings {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration) {
        val r = context.resources
        ServiceStrings(
            you = r.getString(R.string.group_service_you),
            youAccusative = r.getString(R.string.group_service_you_accusative),
            and = r.getString(R.string.group_service_and),
            neutralCreated = r.getString(R.string.group_service_neutral_created),
            neutralAddedOne = r.getString(R.string.group_service_neutral_added_one),
            neutralAddedMany = r.getString(R.string.group_service_neutral_added_many),
            neutralRemoved = r.getString(R.string.group_service_neutral_removed),
            neutralLeft = r.getString(R.string.group_service_neutral_left),
            neutralTitleChanged = r.getString(R.string.group_service_neutral_title_changed),
            neutralTitleChangedTo = r.getString(R.string.group_service_neutral_title_changed_to),
            neutralAvatarChanged = r.getString(R.string.group_service_neutral_avatar_changed),
            neutralAvatarRemoved = r.getString(R.string.group_service_neutral_avatar_removed),
            neutralUnknown = r.getString(R.string.group_service_neutral_unknown),
            createdByMe = r.getString(R.string.group_service_created_by_me),
            createdByMeTitled = r.getString(R.string.group_service_created_by_me_titled),
            createdBy = r.getString(R.string.group_service_created_by),
            createdByTitled = r.getString(R.string.group_service_created_by_titled),
            addedByMe = r.getString(R.string.group_service_added_by_me),
            addedBy = r.getString(R.string.group_service_added_by),
            removedByMe = r.getString(R.string.group_service_removed_by_me),
            removedBy = r.getString(R.string.group_service_removed_by),
            leftMe = r.getString(R.string.group_service_left_me),
            left = r.getString(R.string.group_service_left),
            renamedByMe = r.getString(R.string.group_service_renamed_by_me),
            renamedBy = r.getString(R.string.group_service_renamed_by),
            avatarChangedByMe = r.getString(R.string.group_service_avatar_changed_by_me),
            avatarChangedBy = r.getString(R.string.group_service_avatar_changed_by),
            avatarRemovedByMe = r.getString(R.string.group_service_avatar_removed_by_me),
            avatarRemovedBy = r.getString(R.string.group_service_avatar_removed_by),
        )
    }
}
