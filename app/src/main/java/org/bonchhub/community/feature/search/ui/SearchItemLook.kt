package org.bonchhub.community.feature.search.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.menu.ui.MenuEntry
import org.bonchhub.community.feature.menu.ui.accent
import org.bonchhub.community.feature.menu.ui.icon
import org.bonchhub.community.feature.search.domain.SearchItem
import org.bonchhub.community.feature.search.domain.SearchKind

internal class SearchLook(val icon: ImageVector, val colors: AccentColors)

@Composable
internal fun searchLookOf(item: SearchItem): SearchLook {
    val target = searchDestinationOf(item) as? SearchTarget.InMenu
    val entry = target?.pages?.singleOrNull()?.let { page -> MenuEntry.entries.firstOrNull { it.route == page } }
    if (entry != null && item.kind == SearchKind.SECTION) return SearchLook(entry.icon(), entry.accent())
    return SearchLook(sfSymbolIcon(item.icon), accentOf(item.color))
}

@Composable
private fun accentOf(name: String?): AccentColors = with(LocalAccentPalette.current) {
    when (name) {
        "red" -> red
        "orange", "yellow", "brown" -> orange
        "green" -> green
        "mint", "teal" -> teal
        "cyan" -> cyan
        "blue", "accent" -> blue
        "indigo" -> indigo
        "purple" -> purple
        "pink" -> pink
        else -> AccentColors(
            accent = MaterialTheme.colorScheme.onSurfaceVariant,
            container = MaterialTheme.colorScheme.surfaceContainerHighest,
            onContainer = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun sfSymbolIcon(name: String?): ImageVector = when (name) {
    "alarm", "timer", "calendar.badge.clock" -> BonchIcons.Schedule
    "arrow.triangle.2.circlepath" -> BonchIcons.Sync
    "arrowshape.turn.up.left.fill" -> BonchIcons.Reply
    "at" -> BonchIcons.AlternateEmail
    "bell.badge.fill" -> BonchIcons.NotificationsActive
    "bell.fill" -> Icons.Default.Notifications
    "book.closed.fill", "book.fill" -> BonchIcons.MenuBook
    "bubble.left.and.bubble.right.fill" -> BonchIcons.Forum
    "bubble.left.fill", "text.bubble.fill" -> BonchIcons.Chat
    "building.columns.fill" -> BonchIcons.AccountBalance
    "calendar" -> Icons.Default.DateRange
    "chart.bar.doc.horizontal.fill", "chart.bar.xaxis" -> BonchIcons.BarChart
    "checklist", "list.bullet.clipboard.fill" -> BonchIcons.Checklist
    "checkmark.circle.badge.questionmark.fill" -> BonchIcons.FactCheck
    "checkmark.seal.fill" -> BonchIcons.Verified
    "checkmark.circle.fill" -> BonchIcons.CheckCircle
    "circle" -> BonchIcons.RadioUnchecked
    "doc.text.fill", "list.bullet.rectangle.portrait", "list.bullet.rectangle.portrait.fill" -> BonchIcons.Description
    "envelope.fill" -> BonchIcons.Mail
    "eye.fill" -> BonchIcons.Visibility
    "folder.fill" -> BonchIcons.Folder
    "gearshape.fill" -> Icons.Default.Settings
    "graduationcap.fill" -> BonchIcons.School
    "hand.raised.fill" -> Icons.Default.Lock
    "lock.fill" -> BonchIcons.Visibility
    "heart.fill" -> Icons.Default.Favorite
    "info.bubble", "lightbulb.max.fill" -> BonchIcons.Lightbulb
    "info.circle" -> Icons.Default.Info
    "iphone.gen3" -> BonchIcons.Smartphone
    "iphone.radiowaves.left.and.right" -> BonchIcons.Vibration
    "link" -> BonchIcons.Link
    "list.number" -> BonchIcons.FormatListNumbered
    "map.fill" -> BonchIcons.Map
    "megaphone.fill" -> BonchIcons.Campaign
    "note.text" -> BonchIcons.Notes
    "pencil", "square.and.pencil" -> Icons.Default.Edit
    "person.2.fill" -> BonchIcons.People
    "person.3.fill" -> BonchIcons.Groups
    "person.3.sequence.fill" -> BonchIcons.Group
    "person.badge.plus" -> BonchIcons.PersonAdd
    "person.crop.circle.fill" -> Icons.Default.AccountCircle
    "person.text.rectangle.fill" -> BonchIcons.CoPresent
    "plus.circle.fill" -> Icons.Default.AddCircle
    "point.topleft.down.to.point.bottomright.curvepath" -> BonchIcons.Route
    "qrcode" -> BonchIcons.QrCode
    "rectangle.portrait.and.arrow.right" -> BonchIcons.Logout
    "rosette" -> BonchIcons.Trophy
    "sparkles" -> BonchIcons.Palette
    "square.dashed.inset.filled", "square.grid.2x2.fill" -> BonchIcons.Widgets
    "trash.fill" -> Icons.Default.Delete
    "xmark.circle.fill" -> BonchIcons.Cancel
    "person.fill" -> Icons.Default.Person
    else -> Icons.Default.Search
}
