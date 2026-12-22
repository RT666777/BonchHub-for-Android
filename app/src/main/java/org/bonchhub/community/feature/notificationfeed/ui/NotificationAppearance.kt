package org.bonchhub.community.feature.notificationfeed.ui

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.notificationfeed.domain.NotificationCategory
import org.bonchhub.community.feature.notificationfeed.domain.NotificationKind

data class NotificationLook(val icon: ImageVector, val accent: AccentColors?)

@Composable
fun notificationLook(kind: String): NotificationLook {
    val palette = LocalAccentPalette.current
    return when (kind) {
        NotificationKind.SCHEDULE_CHANGE -> NotificationLook(BonchIcons.Sync, palette.orange)
        NotificationKind.AUTO_MARK -> NotificationLook(Icons.Default.CheckCircle, palette.teal)
        NotificationKind.LK_ZACHETKA -> NotificationLook(BonchIcons.Description, palette.red)
        NotificationKind.LK_ATTESTATION -> NotificationLook(BonchIcons.FactCheck, palette.pink)
        NotificationKind.LK_ELECTIVES -> NotificationLook(BonchIcons.TouchApp, palette.indigo)
        NotificationKind.LK_TEACHER_SURVEY -> NotificationLook(BonchIcons.HowToReg, palette.orange)
        NotificationKind.LK_DIARY -> NotificationLook(BonchIcons.Grade, palette.purple)
        NotificationKind.LK_ABSENCE -> NotificationLook(BonchIcons.Cancel, palette.red)
        NotificationKind.LK_MESSAGE -> NotificationLook(BonchIcons.Mail, palette.teal)
        NotificationKind.LK_GROUP_FILES -> NotificationLook(BonchIcons.Folder, palette.blue)
        NotificationKind.REVIEW_COMMENT -> NotificationLook(BonchIcons.Forum, palette.cyan)
        NotificationKind.WALL_POST -> NotificationLook(Icons.Default.Edit, palette.orange)
        NotificationKind.WALL_COMMENT -> NotificationLook(BonchIcons.ChatBubbleOutline, palette.teal)
        NotificationKind.FEED_REPLY -> NotificationLook(BonchIcons.Reply, palette.blue)
        NotificationKind.SOCIAL_REQUEST -> NotificationLook(BonchIcons.PersonAdd, palette.green)
        NotificationKind.SOCIAL_FRIEND -> NotificationLook(BonchIcons.Group, palette.green)
        NotificationKind.SUGGESTION_STATUS, NotificationKind.SUGGESTION ->
            NotificationLook(BonchIcons.Lightbulb, palette.orange)
        NotificationKind.AWARD -> NotificationLook(BonchIcons.Trophy, palette.pink)
        NotificationKind.ROOM_PHOTO_REPORT -> NotificationLook(Icons.Default.Warning, palette.red)
        NotificationKind.GROUP_ANNOUNCEMENT -> NotificationLook(BonchIcons.Campaign, palette.indigo)
        NotificationKind.GROUP_HOMEWORK, NotificationKind.GROUP_HOMEWORK_DIGEST ->
            NotificationLook(BonchIcons.MenuBook, palette.indigo)
        NotificationKind.GROUP_PROPOSAL, NotificationKind.GROUP_PROPOSAL_RESOLVED ->
            NotificationLook(BonchIcons.Groups, palette.indigo)
        else -> NotificationLook(BonchIcons.Notifications, null)
    }
}

@Composable
fun categoryAccent(category: NotificationCategory?): AccentColors {
    val palette = LocalAccentPalette.current
    return when (category) {
        null -> AccentColors(
            accent = MaterialTheme.colorScheme.primary,
            container = MaterialTheme.colorScheme.primaryContainer,
            onContainer = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        NotificationCategory.SCHEDULE -> palette.orange
        NotificationCategory.STUDY -> palette.purple
        NotificationCategory.MESSAGES -> palette.green
        NotificationCategory.APP -> palette.pink
    }
}

@Composable
fun categoryIcon(category: NotificationCategory?): ImageVector = when (category) {
    null -> BonchIcons.Notifications
    NotificationCategory.SCHEDULE -> Icons.Default.DateRange
    NotificationCategory.STUDY -> BonchIcons.School
    NotificationCategory.MESSAGES -> BonchIcons.Chat
    NotificationCategory.APP -> BonchIcons.Smartphone
}

@StringRes
fun categoryTitle(category: NotificationCategory?): Int = when (category) {
    null -> R.string.notification_feed_filter_all
    NotificationCategory.SCHEDULE -> R.string.notification_feed_filter_schedule
    NotificationCategory.STUDY -> R.string.notification_feed_filter_study
    NotificationCategory.MESSAGES -> R.string.notification_feed_filter_messages
    NotificationCategory.APP -> R.string.notification_feed_filter_app
}
