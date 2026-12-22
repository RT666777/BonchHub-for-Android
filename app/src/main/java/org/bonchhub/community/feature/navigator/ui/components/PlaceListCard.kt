package org.bonchhub.community.feature.navigator.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.bonchListSection
import org.bonchhub.community.feature.navigator.domain.EndpointRole
import org.bonchhub.community.feature.navigator.domain.Floor
import org.bonchhub.community.feature.navigator.domain.MapPlace
import org.bonchhub.community.feature.navigator.domain.PlaceDirectory
import org.bonchhub.community.feature.navigator.ui.NavigatorIntents
import org.bonchhub.community.feature.navigator.ui.PlaceListQuery
import org.bonchhub.community.feature.navigator.ui.PlaceNaming

@Composable
internal fun PlaceListCard(
    query: PlaceListQuery,
    places: List<MapPlace>,
    visibleFloor: Floor,
    directory: PlaceDirectory,
    naming: PlaceNaming,
    intents: NavigatorIntents,
    maxHeight: Dp,
    bottomInset: Dp,
    onRestingHeight: (Dp) -> Unit,
) {
    val title = when (query) {
        is PlaceListQuery.Shortcut -> naming.shortcutTitle(query.shortcut)
        is PlaceListQuery.FloorDirectory -> stringResource(R.string.navigator_floor_directory_title, query.floor.number)
    }
    val subtitle = if (places.isEmpty()) {
        stringResource(R.string.navigator_list_empty)
    } else {
        pluralStringResource(R.plurals.navigator_places_count, places.size, places.size)
    }
    val byFloor = places.groupBy(MapPlace::floor)
    val floors = byFloor.keys.sortedWith(compareBy<Floor> { it != visibleFloor }.thenBy(Floor::number))
    val floorTitles = floors.associateWith { naming.floor(it.number) }

    NavigatorCardLayout(
        maxHeight = maxHeight,
        bottomInset = bottomInset,
        onRestingHeight = onRestingHeight,
        restingFraction = LIST_RESTING_FRACTION,
        peek = { CardHeader(title = title, subtitle = subtitle, onClose = intents::onCloseTopCard) },
        body = {
            for (floor in floors) {
                bonchListSection(
                    items = byFloor[floor].orEmpty(),
                    sectionKey = "floor-${floor.number}",
                    key = { it.id.value },
                    header = floorTitles.getValue(floor),
                ) { place, shape ->
                    PlaceRow(
                        place = place,
                        title = naming.title(place),
                        detail = naming.listDetail(place, directory),
                        shape = shape,
                        onClick = { intents.onSelectPlace(place.id) },
                    )
                }
            }
        },
    )
}

private const val LIST_RESTING_FRACTION = 0.5f

@Composable
internal fun PickOnMapCard(
    role: EndpointRole,
    missed: Boolean,
    onClose: () -> Unit,
    bottomInset: Dp,
    onRestingHeight: (Dp) -> Unit,
) {
    NavigatorCardLayout(
        maxHeight = Dp.Infinity,
        bottomInset = bottomInset,
        onRestingHeight = onRestingHeight,
        peek = {
            CardHeader(
                title = stringResource(
                    if (role == EndpointRole.ORIGIN) {
                        R.string.navigator_picking_origin_title
                    } else {
                        R.string.navigator_picking_destination_title
                    },
                ),
                subtitle = stringResource(if (missed) R.string.navigator_nothing_here else R.string.navigator_picking_body),
                subtitleColor = if (missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                onClose = onClose,
            )
            Spacer(Modifier.height(4.dp))
        },
        body = {},
    )
}
