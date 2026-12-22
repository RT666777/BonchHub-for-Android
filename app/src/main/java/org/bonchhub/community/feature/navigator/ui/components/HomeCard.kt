package org.bonchhub.community.feature.navigator.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchHeaderAction
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSearchField
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.bonchListSection
import org.bonchhub.community.feature.navigator.domain.CampusContent
import org.bonchhub.community.feature.navigator.domain.EndpointRole
import org.bonchhub.community.feature.navigator.domain.MapPlace
import org.bonchhub.community.feature.navigator.domain.MapSearchHit
import org.bonchhub.community.feature.navigator.ui.NavigatorIntents
import org.bonchhub.community.feature.navigator.ui.NavigatorUiState
import org.bonchhub.community.feature.navigator.ui.PlaceListQuery
import org.bonchhub.community.feature.navigator.ui.PlaceNaming
import org.bonchhub.community.feature.navigator.ui.placesFor
import org.bonchhub.community.feature.navigator.ui.shortcutColors
import org.bonchhub.community.feature.navigator.ui.shortcutGlyph
import java.time.format.DateTimeFormatter

@Composable
internal fun HomeCard(
    state: NavigatorUiState,
    content: CampusContent,
    pickingRole: EndpointRole?,
    searchState: TextFieldState,
    naming: PlaceNaming,
    intents: NavigatorIntents,
    maxHeight: Dp,
    bottomInset: Dp,
    onRestingHeight: (Dp) -> Unit,
    isSearchFocused: Boolean,
    onSearchFocusChanged: (Boolean) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val query = state.searchQuery.trim()
    val isSearching = searchState.text.isNotBlank()

    if (pickingRole != null) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            focusRequester.requestFocus()
        }
    }

    val choose: (MapPlace) -> Unit = { place ->
        focusManager.clearFocus()
        if (pickingRole != null) intents.onChooseEndpoint(place.id, pickingRole) else intents.onSelectPlace(place.id)
    }

    val strings = HomeStrings(
        favorites = stringResource(R.string.navigator_section_favorites),
        recents = stringResource(R.string.navigator_section_recents),
        clearRecents = stringResource(R.string.navigator_clear_recents),
        popular = stringResource(R.string.navigator_section_popular),
        floor = stringResource(R.string.navigator_section_floor, state.visibleFloor.number),
        places = stringResource(R.string.navigator_section_places),
        people = stringResource(R.string.navigator_section_people),
        noResultsTitle = stringResource(R.string.navigator_no_results_title),
        noResultsBody = stringResource(R.string.navigator_no_results_body, query),
        floorDirectory = stringResource(R.string.navigator_floor_directory, state.visibleFloor.number),
        pickOnMap = stringResource(R.string.navigator_pick_on_map),
        pickOnMapHint = stringResource(R.string.navigator_pick_on_map_hint),
        entrance = stringResource(R.string.navigator_place_entrance),
        entranceDetail = content.map.entrance?.let(naming::location).orEmpty(),
        lessonRoom = stringResource(R.string.navigator_lesson_room),
        lessonRoomDetail = state.lessonContext.current
            ?.let { "${it.lesson.cleanSubject} · ${naming.title(it.place)}" }
            ?: stringResource(R.string.navigator_lesson_room_fallback),
    )
    val icons = HomeIcons(
        touch = BonchIcons.TouchApp,
        door = BonchIcons.DoorOpen,
        lesson = BonchIcons.School,
        person = Icons.Default.Person,
        search = Icons.Default.Search,
    )
    val floorCount = placesFor(PlaceListQuery.FloorDirectory(state.visibleFloor), content).size
    val floorCountLabel = pluralStringResource(R.plurals.navigator_places_count, floorCount, floorCount)

    NavigatorCardLayout(
        maxHeight = maxHeight,
        bottomInset = bottomInset,
        onRestingHeight = onRestingHeight,
        fillsHeight = pickingRole != null || isSearchFocused || isSearching,
        peek = {
            if (pickingRole != null) {
                CardHeader(
                    title = stringResource(if (pickingRole == EndpointRole.ORIGIN) R.string.navigator_origin else R.string.navigator_destination),
                    subtitle = stringResource(
                        if (pickingRole == EndpointRole.ORIGIN) R.string.navigator_origin_subtitle else R.string.navigator_destination_subtitle,
                    ),
                    onClose = intents::onCloseTopCard,
                )
            }
            BonchSearchField(
                state = searchState,
                placeholder = stringResource(R.string.navigator_search_hint),
                modifier = Modifier
                    .focusRequester(focusRequester)
                    .onFocusChanged { onSearchFocusChanged(it.isFocused) },
            )
            if (pickingRole == null && !isSearching) {
                TileStrip(
                    tiles = state.shortcuts.map { shortcut ->
                        StripTile(
                            key = shortcut.toString(),
                            glyph = shortcutGlyph(shortcut),
                            colors = shortcutColors(shortcut),
                            title = naming.shortcutTitle(shortcut),
                            onClick = {
                                focusManager.clearFocus()
                                intents.onOpenShortcut(shortcut)
                            },
                        )
                    },
                )
                state.lessonContext.next?.let { next ->
                    Box(Modifier.padding(start = SheetPadding, end = SheetPadding, top = 12.dp)) {
                        NextLessonRow(
                            time = next.start.format(LessonTimeFormat),
                            detail = listOf(next.lesson.cleanSubject, naming.title(next.place), naming.floor(next.place.floor.number))
                                .filter(String::isNotBlank)
                                .joinToString(" · "),
                            onClick = { intents.onSelectPlace(next.place.id) },
                            onRoute = intents::onRouteToNextLesson,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        },
        body = {
            if (isSearching) {
                searchResults(state, naming, strings, icons, choose)
            } else {
                if (pickingRole != null) {
                    pickActions(state, pickingRole, strings, icons, intents)
                }
                defaultSections(state, content, pickingRole, naming, strings, choose, intents, floorCountLabel)
            }
        },
    )
}

private class HomeStrings(
    val favorites: String,
    val recents: String,
    val clearRecents: String,
    val popular: String,
    val floor: String,
    val places: String,
    val people: String,
    val noResultsTitle: String,
    val noResultsBody: String,
    val floorDirectory: String,
    val pickOnMap: String,
    val pickOnMapHint: String,
    val entrance: String,
    val entranceDetail: String,
    val lessonRoom: String,
    val lessonRoomDetail: String,
)

private class HomeIcons(
    val touch: ImageVector,
    val door: ImageVector,
    val lesson: ImageVector,
    val person: ImageVector,
    val search: ImageVector,
)

private fun LazyListScope.pickActions(
    state: NavigatorUiState,
    role: EndpointRole,
    strings: HomeStrings,
    icons: HomeIcons,
    intents: NavigatorIntents,
) {
    val actions = buildList {
        add(Triple(icons.touch, strings.pickOnMap to strings.pickOnMapHint) { intents.onBeginPickingOnMap(role) })
        add(Triple(icons.door, strings.entrance to strings.entranceDetail) { intents.onChooseEntrance(role) })
        if (state.lessonContext.current != null) {
            add(Triple(icons.lesson, strings.lessonRoom to strings.lessonRoomDetail) { intents.onChooseCurrentLesson(role) })
        }
    }
    bonchListSection(items = actions, sectionKey = "pick", key = { it.second.first }) { (icon, text, action), shape ->
        ActionRow(icon = icon, title = text.first, detail = text.second, shape = shape, onClick = action)
    }
}

private fun LazyListScope.defaultSections(
    state: NavigatorUiState,
    content: CampusContent,
    pickingRole: EndpointRole?,
    naming: PlaceNaming,
    strings: HomeStrings,
    choose: (MapPlace) -> Unit,
    intents: NavigatorIntents,
    floorCountLabel: String,
) {
    val places = content.places
    val favorites = state.favoritePlaceIds.mapNotNull(places::place)
    placeSection(favorites, "favorites", strings.favorites, naming, choose)

    val recents = state.recentPlaceIds.mapNotNull(places::place).take(RECENTS_SHOWN)
    if (recents.isNotEmpty()) {
        item(key = "recents-header", contentType = "section-header") {
            BonchSectionHeader(strings.recents, action = BonchHeaderAction(strings.clearRecents, intents::onClearRecents))
        }
        placeSection(recents, "recents", null, naming, choose)
    }

    placeSection(places.popular, "popular", strings.popular, naming, choose)

    if (pickingRole == null) {
        val named = places.placesOn(state.visibleFloor)
            .filter { it.name != null }
            .sortedBy { naming.title(it) }
            .take(FLOOR_NAMED_SHOWN)
        placeSection(named, "floor-${state.visibleFloor}", strings.floor, naming, choose, lastIsJoined = true)
        item(key = "floor-directory-${state.visibleFloor}", contentType = "directory") {
            BonchListRow(
                shape = if (named.isEmpty()) {
                    BonchListDefaults.RowShape
                } else {
                    BonchListDefaults.rowShape(index = 1, count = 2)
                },
                onClick = intents::onOpenFloorDirectory,
                modifier = Modifier.padding(top = if (named.isEmpty()) 0.dp else BonchListDefaults.RowSpacing),
            ) {
                BonchRowText(title = strings.floorDirectory, titleColor = MaterialTheme.colorScheme.primary)
                Text(
                    text = floorCountLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun LazyListScope.searchResults(
    state: NavigatorUiState,
    naming: PlaceNaming,
    strings: HomeStrings,
    icons: HomeIcons,
    choose: (MapPlace) -> Unit,
) {
    val results = state.searchResults
    if (results.isEmpty) {
        item(key = "no-results", contentType = "empty") {
            BonchListRow(shape = BonchListDefaults.RowShape) {
                BonchRowIcon(
                    icon = icons.search,
                    container = MaterialTheme.colorScheme.surfaceContainerHighest,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
                BonchRowText(title = strings.noResultsTitle, subtitle = strings.noResultsBody, titleMaxLines = 1)
            }
        }
        return
    }
    placeSection(results.places.map(MapSearchHit.Place::place), "results", strings.places, naming, choose)
    if (results.people.isNotEmpty()) {
        bonchListSection(
            items = results.people,
            sectionKey = "people",
            key = { it.key },
            header = strings.people,
        ) { hit, shape ->
            BonchListRow(shape = shape, onClick = { choose(hit.place) }) {
                BonchRowIcon(
                    icon = icons.person,
                    container = MaterialTheme.colorScheme.surfaceContainerHighest,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
                BonchRowText(
                    title = hit.person.name,
                    subtitle = listOfNotNull(hit.person.position, naming.title(hit.place)).joinToString(" · "),
                )
            }
        }
    }
}

private fun LazyListScope.placeSection(
    places: List<MapPlace>,
    sectionKey: String,
    header: String?,
    naming: PlaceNaming,
    onClick: (MapPlace) -> Unit,
    lastIsJoined: Boolean = false,
) {
    if (places.isEmpty()) return
    val count = if (lastIsJoined) places.size + 1 else places.size
    if (header != null) {
        item(key = "$sectionKey-header", contentType = "section-header") { BonchSectionHeader(header) }
    }
    places.forEachIndexed { index, place ->
        item(key = "$sectionKey-${place.id.value}", contentType = "place") {
            PlaceRow(
                place = place,
                title = naming.title(place),
                detail = naming.rowDetail(place),
                shape = BonchListDefaults.rowShape(index, count),
                onClick = { onClick(place) },
                modifier = if (index < places.lastIndex) Modifier.padding(bottom = BonchListDefaults.RowSpacing) else Modifier,
            )
        }
    }
}

@Composable
private fun NextLessonRow(time: String, detail: String, onClick: () -> Unit, onRoute: () -> Unit) {
    BonchListRow(
        shape = BonchListDefaults.RowShape,
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
    ) {
        BonchRowIcon(
            icon = BonchIcons.School,
            container = MaterialTheme.colorScheme.primary,
            tint = MaterialTheme.colorScheme.onPrimary,
        )
        Spacer(Modifier.width(12.dp))
        BonchRowText(
            title = stringResource(R.string.navigator_next_lesson, time),
            subtitle = detail,
            titleColor = MaterialTheme.colorScheme.onPrimaryContainer,
            subtitleColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = onRoute,
            contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
        ) {
            Text(stringResource(R.string.navigator_route_action))
        }
    }
}

private const val RECENTS_SHOWN = 5

private const val FLOOR_NAMED_SHOWN = 6

private val LessonTimeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
