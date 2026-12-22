package org.bonchhub.community.feature.roadmap.ui

import androidx.annotation.DrawableRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.roadmap.domain.RoadmapTopic

@DrawableRes
fun roadmapGlyph(symbol: String): Int = when (symbol) {
    "person.2", "person.3", "person.2.fill", "person.3.fill" -> R.drawable.ic_people
    "person.crop.rectangle", "person.text.rectangle" -> R.drawable.ic_badge
    "building.columns" -> R.drawable.ic_account_balance
    "photo.on.rectangle", "photo.on.rectangle.angled", "photo.stack" -> R.drawable.ic_photo_library
    "bubble.left.and.bubble.right" -> R.drawable.ic_forum
    "calendar.badge.clock" -> R.drawable.ic_schedule
    "calendar.badge.checkmark" -> R.drawable.ic_event_available
    "chart.bar.doc.horizontal" -> R.drawable.ic_summarize
    "mappin.and.ellipse" -> R.drawable.ic_pin_drop
    "location.north", "location.north.fill" -> R.drawable.ic_explore
    else -> when (symbol.substringBefore('.')) {
        "checklist", "list", "checkmark" -> R.drawable.ic_checklist
        "person" -> R.drawable.ic_person
        "building" -> R.drawable.ic_apartment
        "number", "numbersign" -> R.drawable.ic_numbers
        "graduationcap" -> R.drawable.ic_school
        "photo" -> R.drawable.ic_image
        "camera" -> R.drawable.ic_photo_camera
        "safari", "compass" -> R.drawable.ic_explore
        "text", "bubble", "message" -> R.drawable.ic_chat
        "calendar" -> R.drawable.ic_calendar_month
        "clock" -> R.drawable.ic_schedule
        "map" -> R.drawable.ic_map
        "mappin" -> R.drawable.ic_pin_drop
        "location" -> R.drawable.ic_location_on
        "chart" -> R.drawable.ic_bar_chart
        "rosette", "medal" -> R.drawable.ic_military_tech
        "trophy" -> R.drawable.ic_trophy
        "tag" -> R.drawable.ic_local_offer
        "wifi" -> R.drawable.ic_wifi
        "star" -> R.drawable.ic_star
        "circle" -> R.drawable.ic_dot
        "folder", "tray" -> R.drawable.ic_folder
        "face" -> R.drawable.ic_add_reaction
        "arrowshape" -> R.drawable.ic_reply
        "bell" -> R.drawable.ic_notifications_active
        "link" -> R.drawable.ic_link
        "lightbulb" -> R.drawable.ic_lightbulb
        "doc" -> R.drawable.ic_description
        "book", "books" -> R.drawable.ic_menu_book
        "paintpalette", "paintbrush" -> R.drawable.ic_palette
        "square" -> R.drawable.ic_widgets
        "globe" -> R.drawable.ic_language
        "qrcode" -> R.drawable.ic_qr_code
        "at" -> R.drawable.ic_alternate_email
        "paperclip" -> R.drawable.ic_attach_file
        "hand" -> R.drawable.ic_thumb_up
        "flag" -> R.drawable.ic_flag
        "pin" -> R.drawable.ic_push_pin
        "iphone", "laptopcomputer" -> R.drawable.ic_devices
        "newspaper" -> R.drawable.ic_newspaper_filled
        "slider", "dial" -> R.drawable.ic_tune
        else -> R.drawable.ic_auto_awesome
    }
}

@Composable
@ReadOnlyComposable
internal fun roadmapTopicColors(topic: RoadmapTopic): AccentColors = with(LocalAccentPalette.current) {
    when (topic) {
        RoadmapTopic.SCHEDULE -> blue
        RoadmapTopic.NAVIGATOR -> purple
        RoadmapTopic.MESSENGER -> pink
        RoadmapTopic.PROFILE -> orange
        RoadmapTopic.TEACHERS -> teal
        RoadmapTopic.STUDY -> indigo
        RoadmapTopic.OTHER -> AccentColors(
            accent = MaterialTheme.colorScheme.onSurfaceVariant,
            container = MaterialTheme.colorScheme.surfaceContainerHighest,
            onContainer = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
