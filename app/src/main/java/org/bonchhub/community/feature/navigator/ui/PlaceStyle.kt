package org.bonchhub.community.feature.navigator.ui

import androidx.annotation.DrawableRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.luminance
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.AccentPalette
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.navigator.domain.AmenityKind
import org.bonchhub.community.feature.navigator.domain.MapPlace
import org.bonchhub.community.feature.navigator.domain.NavigatorShortcut
import org.bonchhub.community.feature.navigator.domain.NodeKind
import org.bonchhub.community.feature.navigator.domain.PlaceGroup
import org.bonchhub.community.feature.navigator.domain.RestroomKind
import org.bonchhub.community.feature.navigator.ui.canvas.Lab
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@DrawableRes
fun placeGlyph(place: MapPlace): Int {
    place.amenity?.let { return amenityGlyph(it.kind.symbol) }
    return when (val kind = place.node.kind) {
        is NodeKind.Restroom -> when (kind.kind) {
            RestroomKind.MAN -> R.drawable.ic_man
            RestroomKind.WOMAN -> R.drawable.ic_woman
            RestroomKind.INV -> R.drawable.ic_accessible
            RestroomKind.ANY -> R.drawable.ic_wc
        }
        is NodeKind.Elevator -> R.drawable.ic_elevator
        is NodeKind.Stairs -> R.drawable.ic_stairs
        NodeKind.Entrance -> R.drawable.ic_door_open
        else -> groupGlyph(place.group)
    }
}

@DrawableRes
fun groupGlyph(group: PlaceGroup): Int = when (group) {
    PlaceGroup.FOOD -> R.drawable.ic_restaurant
    PlaceGroup.RESTROOM -> R.drawable.ic_wc
    PlaceGroup.COWORKING -> R.drawable.ic_laptop_mac
    PlaceGroup.LIBRARY -> R.drawable.ic_local_library
    PlaceGroup.CLASSROOM -> R.drawable.ic_meeting_room
    PlaceGroup.TRANSIT -> R.drawable.ic_swap_vert
    PlaceGroup.SPORT -> R.drawable.ic_directions_run
    PlaceGroup.STUDENT -> R.drawable.ic_groups
    PlaceGroup.STUDENT_OFFICE -> R.drawable.ic_badge
    PlaceGroup.LAB -> R.drawable.ic_science
    PlaceGroup.MUSEUM -> R.drawable.ic_museum
    PlaceGroup.DEPARTMENT -> R.drawable.ic_school
    PlaceGroup.DEANERY -> R.drawable.ic_account_balance
    PlaceGroup.ADMINISTRATION -> R.drawable.ic_work
    PlaceGroup.ENTRANCE -> R.drawable.ic_door_open
    PlaceGroup.OTHER -> R.drawable.ic_door_front
}

@DrawableRes
fun shortcutGlyph(shortcut: NavigatorShortcut): Int = when (shortcut) {
    is NavigatorShortcut.Group -> groupGlyph(shortcut.group)
    NavigatorShortcut.Elevators -> R.drawable.ic_elevator
    is NavigatorShortcut.AmenityType -> amenityGlyph(shortcut.kind.symbol)
}

@DrawableRes
fun amenityGlyph(symbol: String): Int = when (symbol.substringBefore('.')) {
    "drop", "waterbottle" -> R.drawable.ic_water_drop
    "takeoutbag", "carrot", "birthday" -> R.drawable.ic_fastfood
    "cup", "mug" -> R.drawable.ic_local_cafe
    "fork" -> R.drawable.ic_restaurant
    "printer", "doc", "scanner" -> R.drawable.ic_print
    "banknote", "creditcard", "dollarsign", "rublesign" -> R.drawable.ic_payments
    "microwave", "oven", "heater" -> R.drawable.ic_microwave
    "toilet" -> R.drawable.ic_wc
    "books", "book" -> R.drawable.ic_local_library
    "laptopcomputer", "desktopcomputer" -> R.drawable.ic_laptop_mac
    "figure" -> R.drawable.ic_accessible
    else -> R.drawable.ic_location_on
}

@Composable
@ReadOnlyComposable
fun placeColors(place: MapPlace): AccentColors {
    place.amenity?.let { amenity ->
        return if (amenity.status.isAvailable) amenityColors(amenity.kind) else neutralColors()
    }
    val category = place.category
    if (category != null && category.paintsRooms && place.group.prefersCategoryTint) {
        return tonedColors(category.color)
    }
    return groupColors(place.group)
}

@Composable
@ReadOnlyComposable
fun amenityColors(kind: AmenityKind): AccentColors = tonedColors(kind.color)

@Composable
@ReadOnlyComposable
fun shortcutColors(shortcut: NavigatorShortcut): AccentColors = when (shortcut) {
    is NavigatorShortcut.Group -> groupColors(shortcut.group)
    NavigatorShortcut.Elevators -> neutralColors()
    is NavigatorShortcut.AmenityType -> amenityColors(shortcut.kind)
}

@Composable
@ReadOnlyComposable
fun groupColors(group: PlaceGroup): AccentColors {
    val palette = LocalAccentPalette.current
    return palette.familyOf(group) ?: neutralColors()
}

private fun AccentPalette.familyOf(group: PlaceGroup): AccentColors? = when (group) {
    PlaceGroup.FOOD -> orange
    PlaceGroup.RESTROOM -> teal
    PlaceGroup.COWORKING -> blue
    PlaceGroup.LIBRARY, PlaceGroup.MUSEUM -> indigo
    PlaceGroup.SPORT -> red
    PlaceGroup.STUDENT -> pink
    PlaceGroup.STUDENT_OFFICE -> cyan
    PlaceGroup.LAB, PlaceGroup.DEPARTMENT -> purple
    PlaceGroup.DEANERY -> green
    PlaceGroup.CLASSROOM, PlaceGroup.TRANSIT, PlaceGroup.ADMINISTRATION,
    PlaceGroup.ENTRANCE, PlaceGroup.OTHER -> null
}

private val PlaceGroup.prefersCategoryTint: Boolean
    get() = when (this) {
        PlaceGroup.DEPARTMENT, PlaceGroup.DEANERY, PlaceGroup.ADMINISTRATION, PlaceGroup.LAB,
        PlaceGroup.STUDENT, PlaceGroup.STUDENT_OFFICE, PlaceGroup.MUSEUM, PlaceGroup.SPORT,
        -> true
        else -> false
    }

@Composable
@ReadOnlyComposable
fun neutralColors(): AccentColors = AccentColors(
    accent = MaterialTheme.colorScheme.onSurfaceVariant,
    container = MaterialTheme.colorScheme.surfaceContainerHighest,
    onContainer = MaterialTheme.colorScheme.onSurface,
)

@Composable
@ReadOnlyComposable
fun tonedColors(rgb: Int): AccentColors {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return if (isDark) {
        AccentColors(
            accent = tone(rgb, 80f, 40f),
            container = tone(rgb, 30f, 30f),
            onContainer = tone(rgb, 90f, 20f),
        )
    } else {
        AccentColors(
            accent = tone(rgb, 40f, 48f),
            container = tone(rgb, 90f, 20f),
            onContainer = tone(rgb, 10f, 30f),
        )
    }
}

private fun tone(rgb: Int, lightness: Float, maximumChroma: Float): androidx.compose.ui.graphics.Color {
    val lab = Lab.ofArgb(rgb)
    val chroma = minOf(hypot(lab.a, lab.b), maximumChroma)
    val hue = atan2(lab.b, lab.a)
    return Lab(lightness, cos(hue) * chroma, sin(hue) * chroma).toColor()
}
