package org.bonchhub.community.feature.users.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BadgeSheet
import org.bonchhub.community.core.media.StatusEmoji

@Composable
fun StatusBadgeSheet(
    emoji: StatusEmoji,
    roleName: String?,
    onDismiss: () -> Unit,
) {
    BadgeSheet(
        emoji = emoji,
        title = roleName ?: stringResource(R.string.users_badge_status_title),
        body = stringResource(
            if (roleName != null) R.string.users_badge_role_body else R.string.users_badge_status_body,
        ),
        onDismiss = onDismiss,
    )
}
