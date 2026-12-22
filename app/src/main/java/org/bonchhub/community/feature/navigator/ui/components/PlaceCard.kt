package org.bonchhub.community.feature.navigator.ui.components

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.lesson.domain.RoomPhoto
import org.bonchhub.community.feature.lesson.ui.components.PhotoStrip
import org.bonchhub.community.feature.lesson.ui.components.RoomPhotoViewer
import org.bonchhub.community.feature.navigator.domain.AmenityStatus
import org.bonchhub.community.feature.navigator.domain.MapPlace
import org.bonchhub.community.feature.navigator.domain.NearbyPlace
import org.bonchhub.community.feature.navigator.domain.PlaceGroup
import org.bonchhub.community.feature.navigator.domain.PlaceHours
import org.bonchhub.community.feature.navigator.domain.PlacePerson
import org.bonchhub.community.feature.navigator.ui.NavigatorIntents
import org.bonchhub.community.feature.navigator.ui.PlaceNaming
import org.bonchhub.community.feature.navigator.ui.placeColors
import org.bonchhub.community.feature.navigator.ui.placeGlyph
import java.time.LocalDateTime

@Composable
internal fun PlaceCard(
    place: MapPlace,
    isFavorite: Boolean,
    nearby: List<NearbyPlace>,
    photos: List<RoomPhoto>?,
    now: LocalDateTime,
    buildingTitle: String,
    naming: PlaceNaming,
    intents: NavigatorIntents,
    maxHeight: Dp,
    bottomInset: Dp,
    onRestingHeight: (Dp) -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var showsMore by remember { mutableStateOf(false) }
    var openedPerson by remember { mutableStateOf<PlacePerson?>(null) }
    var openedPhoto by rememberSaveable { mutableIntStateOf(-1) }

    val open: (String) -> Unit = { uri -> runCatching { uriHandler.openUri(uri) } }

    val facts = placeFacts(place, naming, now)
    val hours = hoursLines(place.info.hours)
    val nearbyTiles = nearby.map { item ->
        StripTile(
            key = item.place.id.value,
            glyph = placeGlyph(item.place),
            colors = placeColors(item.place),
            title = if (item.place.group == PlaceGroup.TRANSIT) {
                stringResource(R.string.navigator_place_elevator_plain)
            } else {
                naming.groupTitle(item.place.group)
            },
            detail = if (item.isOnSameFloor) {
                stringResource(R.string.navigator_nearby_meters, item.meters)
            } else {
                naming.floor(item.place.floor.number)
            },
            onClick = { intents.onSelectPlace(item.place.id) },
        )
    }
    val texts = PlaceTexts(
        nearby = stringResource(R.string.navigator_section_nearby),
        photos = stringResource(R.string.navigator_section_photos),
        aliases = stringResource(R.string.navigator_aliases),
        hours = stringResource(R.string.navigator_section_hours),
        contacts = stringResource(R.string.navigator_section_contacts),
        people = stringResource(R.string.navigator_section_people_here),
        phone = stringResource(R.string.navigator_contact_phone),
        email = stringResource(R.string.navigator_contact_email),
        telegram = stringResource(R.string.navigator_contact_telegram),
        website = stringResource(R.string.navigator_contact_website),
        personHours = place.info.people.associate { person ->
            person.name to person.hours?.let { stringResource(R.string.navigator_person_hours, it) }
        },
    )
    val glyphs = PlaceGlyphs(
        warning = BonchIcons.Warning,
        phone = BonchIcons.Call,
        email = Icons.Default.Email,
        telegram = BonchIcons.Send,
        website = BonchIcons.Language,
        person = Icons.Default.Person,
    )
    val warningColor = LocalAccentPalette.current.orange.accent
    val aliases = aliasesText(place, naming)

    NavigatorCardLayout(
        maxHeight = maxHeight,
        bottomInset = bottomInset,
        onRestingHeight = onRestingHeight,
        peek = {
            CardHeader(title = naming.title(place), subtitle = naming.subtitle(place), onClose = intents::onCloseTopCard)
            PlaceActions(
                isFavorite = isFavorite,
                onRoute = { intents.onRouteTo(place.id) },
                onFavorite = { intents.onToggleFavorite(place.id) },
                onMore = { showsMore = true },
            )
            FactsRow(facts)
        },
        body = {
            if (nearbyTiles.isNotEmpty()) {
                item(key = "nearby-header") { BonchSectionHeader(texts.nearby) }
                item(key = "nearby") { TileStrip(nearbyTiles, Modifier.bleed(SheetPadding)) }
            }
            val shownPhotos = photos.orEmpty()
            if (shownPhotos.isNotEmpty()) {
                item(key = "photos-header") { BonchSectionHeader(texts.photos) }
                item(key = "photos") {
                    PhotoStrip(
                        photos = shownPhotos,
                        canAdd = false,
                        isUploading = false,
                        onAdd = {},
                        onOpen = { openedPhoto = it },
                    )
                }
            }
            aboutSection(place, aliases, texts, glyphs, warningColor)
            hoursSection(hours, texts)
            contactsSection(place, texts, glyphs, open)
            peopleSection(place, texts, glyphs) { openedPerson = it }
        },
    )

    if (showsMore) {
        CoversNavigatorSheet()
        BonchActionSheet(
            actions = listOf(
                BonchAction(icon = BonchIcons.Directions, label = stringResource(R.string.navigator_route_from)) {
                    showsMore = false
                    intents.onRouteFrom(place.id)
                },
                BonchAction(icon = BonchIcons.Share, label = stringResource(R.string.navigator_share)) {
                    showsMore = false
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, naming.shareText(place, buildingTitle))
                    context.startActivity(Intent.createChooser(send, null))
                },
            ),
            title = naming.title(place),
            onDismiss = { showsMore = false },
        )
    }

    openedPerson?.let { person ->
        val actions = buildList {
            person.phones.forEach { phone ->
                dialUri(phone)?.let { uri ->
                    add(BonchAction(icon = BonchIcons.Call, label = stringResource(R.string.navigator_person_call, phone)) {
                        openedPerson = null
                        open(uri)
                    })
                }
            }
            person.email?.let { email ->
                add(BonchAction(icon = Icons.Default.Email, label = stringResource(R.string.navigator_person_write, email)) {
                    openedPerson = null
                    open("mailto:$email")
                })
            }
            person.page?.let { page ->
                add(BonchAction(icon = BonchIcons.Language, label = stringResource(R.string.navigator_person_page)) {
                    openedPerson = null
                    open(page)
                })
            }
        }
        CoversNavigatorSheet()
        BonchActionSheet(actions = actions, title = person.name, subtitle = person.position, onDismiss = { openedPerson = null })
    }

    if (openedPhoto >= 0 && !photos.isNullOrEmpty()) {
        RoomPhotoViewer(
            photos = photos,
            initialIndex = openedPhoto.coerceIn(photos.indices),
            onDismiss = { openedPhoto = -1 },
        )
    }
}

private class PlaceTexts(
    val nearby: String,
    val photos: String,
    val aliases: String,
    val hours: String,
    val contacts: String,
    val people: String,
    val phone: String,
    val email: String,
    val telegram: String,
    val website: String,
    val personHours: Map<String, String?>,
)

private class PlaceGlyphs(
    val warning: ImageVector,
    val phone: ImageVector,
    val email: ImageVector,
    val telegram: ImageVector,
    val website: ImageVector,
    val person: ImageVector,
)

@Composable
private fun PlaceActions(isFavorite: Boolean, onRoute: () -> Unit, onFavorite: () -> Unit, onMore: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = SheetPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            onClick = onRoute,
            modifier = Modifier.weight(1f),
            contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
        ) {
            Icon(BonchIcons.Directions, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.navigator_route_action))
        }
        FilledTonalIconButton(onClick = onFavorite) {
            Icon(
                imageVector = if (isFavorite) BonchIcons.Star else BonchIcons.StarOutline,
                contentDescription = stringResource(if (isFavorite) R.string.navigator_favorite_remove else R.string.navigator_favorite_add),
            )
        }
        FilledTonalIconButton(onClick = onMore) {
            Icon(BonchIcons.MoreHoriz, contentDescription = stringResource(R.string.navigator_more))
        }
    }
}

private class Fact(val title: String, val value: String, val color: Color?)

@Composable
private fun FactsRow(facts: List<Fact>) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = SheetPadding + 4.dp, end = SheetPadding, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        for (fact in facts) {
            Column {
                Text(
                    text = fact.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = fact.value,
                    style = MaterialTheme.typography.titleMedium,
                    color = fact.color ?: MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun placeFacts(place: MapPlace, naming: PlaceNaming, now: LocalDateTime): List<Fact> {
    val accents = LocalAccentPalette.current
    val error = MaterialTheme.colorScheme.error
    return buildList {
        place.roomNumberText?.let { add(Fact(stringResource(R.string.navigator_fact_room), it, null)) }
        add(Fact(stringResource(R.string.navigator_fact_floor), place.floor.number.toString(), null))
        if (place.roomNumber == null) {
            place.wing?.let { add(Fact(stringResource(R.string.navigator_fact_wing), it.toString(), null)) }
        }
        place.amenity?.status?.let { status ->
            naming.statusTitle(status)?.let {
                add(Fact(stringResource(R.string.navigator_fact_state), it, if (status == AmenityStatus.OUT_OF_ORDER) error else accents.orange.accent))
            }
        }
        when (val status = place.info.hours.status(now)) {
            is PlaceHours.Status.Open -> add(
                Fact(stringResource(R.string.navigator_fact_open), stringResource(R.string.navigator_fact_until, clock(status.until)), accents.green.accent),
            )
            is PlaceHours.Status.OnBreak -> add(
                Fact(stringResource(R.string.navigator_fact_break), stringResource(R.string.navigator_fact_until, clock(status.until)), accents.orange.accent),
            )
            is PlaceHours.Status.Closed -> add(
                Fact(
                    stringResource(R.string.navigator_fact_closed),
                    status.opensAt?.let { stringResource(R.string.navigator_fact_opens_at, clock(it)) }
                        ?: stringResource(R.string.navigator_fact_closed_today),
                    error,
                ),
            )
            null -> Unit
        }
    }
}

private fun clock(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

private fun range(interval: PlaceHours.Interval): String = "${clock(interval.start)}–${clock(interval.end)}"

@Composable
private fun hoursLines(hours: PlaceHours): List<Pair<String, String>> = buildList {
    val opening = hours.opening.joinToString(", ", transform = ::range)
    if (opening.isNotEmpty()) {
        val days = when (hours.commonWeekdays) {
            PlaceHours.WORKDAYS -> stringResource(R.string.navigator_hours_workdays)
            PlaceHours.WORKDAYS_AND_SATURDAY -> stringResource(R.string.navigator_hours_workdays_saturday)
            PlaceHours.EVERY_DAY -> stringResource(R.string.navigator_hours_every_day)
            else -> stringResource(R.string.navigator_hours_open)
        }
        add(days to opening)
    }
    val reception = stringResource(R.string.navigator_hours_reception)
    hours.reception.forEach { add(reception to range(it)) }
    val pause = stringResource(R.string.navigator_hours_break)
    hours.breaks.forEach { add(pause to range(it)) }
}

private fun aliasesText(place: MapPlace, naming: PlaceNaming): String {
    val title = naming.title(place).lowercase()
    val description = place.info.description.orEmpty().lowercase()
    return place.info.aliases
        .filter { it.lowercase() != title && !description.contains(it.lowercase()) }
        .joinToString(", ")
}

private fun LazyListScope.aboutSection(
    place: MapPlace,
    aliases: String,
    texts: PlaceTexts,
    glyphs: PlaceGlyphs,
    warningColor: Color,
) {
    val rows = buildList<@Composable (androidx.compose.ui.graphics.Shape) -> Unit> {
        place.amenity?.statusNote?.let { note ->
            add { shape ->
                BonchListRow(shape = shape) {
                    RowGlyph(glyphs.warning, warningColor)
                    Spacer(Modifier.width(16.dp))
                    BonchRowText(title = note, titleColor = MaterialTheme.colorScheme.onSurfaceVariant, titleMaxLines = Int.MAX_VALUE)
                }
            }
        }
        place.info.description?.let { description ->
            add { shape ->
                BonchListRow(shape = shape) { BonchRowText(title = description, titleMaxLines = Int.MAX_VALUE) }
            }
        }
        if (aliases.isNotEmpty()) {
            add { shape ->
                BonchListRow(shape = shape) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = texts.aliases,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(text = aliases, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
    if (rows.isEmpty()) return
    item(key = "about-gap") { Spacer(Modifier.height(20.dp)) }
    rows.forEachIndexed { index, row ->
        item(key = "about-$index") {
            Column(Modifier.padding(bottom = if (index < rows.lastIndex) BonchListDefaults.RowSpacing else 0.dp)) {
                row(BonchListDefaults.rowShape(index, rows.size))
            }
        }
    }
}

private fun LazyListScope.hoursSection(lines: List<Pair<String, String>>, texts: PlaceTexts) {
    if (lines.isEmpty()) return
    item(key = "hours-header") { BonchSectionHeader(texts.hours) }
    lines.forEachIndexed { index, (title, value) ->
        item(key = "hours-$index") {
            Column(Modifier.padding(bottom = if (index < lines.lastIndex) BonchListDefaults.RowSpacing else 0.dp)) {
                BonchListRow(shape = BonchListDefaults.rowShape(index, lines.size)) {
                    BonchRowText(title = title)
                    Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun LazyListScope.contactsSection(
    place: MapPlace,
    texts: PlaceTexts,
    glyphs: PlaceGlyphs,
    open: (String) -> Unit,
) {
    val contacts = place.info.contacts
    val rows = buildList {
        contacts.phone?.let { phone -> dialUri(phone)?.let { add(Triple(glyphs.phone, phone to texts.phone, it)) } }
        contacts.email?.let { add(Triple(glyphs.email, it to texts.email, "mailto:$it")) }
        contacts.telegram?.let { handle ->
            val uri = if (handle.startsWith("http")) handle else "https://t.me/${handle.trimStart('@')}"
            add(Triple(glyphs.telegram, handle to texts.telegram, uri))
        }
        contacts.website?.let { site ->
            val host = runCatching { java.net.URI(site).host }.getOrNull() ?: site
            add(Triple(glyphs.website, host to texts.website, site))
        }
    }
    if (rows.isEmpty()) return
    item(key = "contacts-header") { BonchSectionHeader(texts.contacts) }
    rows.forEachIndexed { index, (glyph, text, uri) ->
        item(key = "contact-$index") {
            Column(Modifier.padding(bottom = if (index < rows.lastIndex) BonchListDefaults.RowSpacing else 0.dp)) {
                BonchListRow(shape = BonchListDefaults.rowShape(index, rows.size), onClick = { open(uri) }) {
                    BonchRowIcon(
                        icon = glyph,
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Spacer(Modifier.width(12.dp))
                    BonchRowText(title = text.first, subtitle = text.second, titleColor = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

private fun LazyListScope.peopleSection(
    place: MapPlace,
    texts: PlaceTexts,
    glyphs: PlaceGlyphs,
    onOpen: (PlacePerson) -> Unit,
) {
    val people = place.info.people
    if (people.isEmpty()) return
    item(key = "people-header") { BonchSectionHeader(texts.people) }
    people.forEachIndexed { index, person ->
        item(key = "person-$index") {
            Column(Modifier.padding(bottom = if (index < people.lastIndex) BonchListDefaults.RowSpacing else 0.dp)) {
                BonchListRow(
                    shape = BonchListDefaults.rowShape(index, people.size),
                    onClick = { onOpen(person) }.takeUnless { person.isUnreachable },
                ) {
                    BonchRowIcon(
                        icon = glyphs.person,
                        container = MaterialTheme.colorScheme.surfaceContainerHighest,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(12.dp))
                    BonchRowText(
                        title = person.name,
                        subtitle = listOfNotNull(person.position, texts.personHours[person.name])
                            .joinToString("\n")
                            .ifEmpty { null },
                    )
                }
            }
        }
    }
}

internal fun dialUri(text: String): String? {
    val parts = text.lowercase().split("доб")
    val main = parts[0].filter { it.isDigit() || it == '+' }
    if (main.count(Char::isDigit) < 7) return null
    val extension = parts.getOrNull(1)?.filter(Char::isDigit).orEmpty()
    return "tel:$main" + if (extension.isEmpty()) "" else ",$extension"
}
