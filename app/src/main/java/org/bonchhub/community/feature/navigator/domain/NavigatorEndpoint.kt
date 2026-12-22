package org.bonchhub.community.feature.navigator.domain

import androidx.compose.runtime.Immutable

enum class EndpointRole {
    ORIGIN,

    DESTINATION,
    ;

    val other: EndpointRole get() = if (this == ORIGIN) DESTINATION else ORIGIN
}

enum class EndpointSource {
    PLACE,

    PICKED_ON_MAP,

    DEFAULT_ENTRANCE,

    CURRENT_LESSON,
}

@Immutable
data class NavigatorEndpoint(
    val node: MapNode,
    val source: EndpointSource,
) {
    val floor: Floor get() = node.floor
    val point: MapPoint get() = node.point
}

@Immutable
sealed interface NavigatorShortcut {
    data class Group(val group: PlaceGroup) : NavigatorShortcut

    data object Elevators : NavigatorShortcut

    data class AmenityType(val kind: AmenityKind) : NavigatorShortcut

    fun matches(place: MapPlace): Boolean = when (this) {
        is Group -> place.group == group
        Elevators -> place.node.kind is NodeKind.Elevator
        is AmenityType -> place.amenity?.kind?.key == kind.key
    }

    companion object {
        private val LEADING: List<NavigatorShortcut> = listOf(Group(PlaceGroup.FOOD), Group(PlaceGroup.RESTROOM))
        private val TRAILING: List<NavigatorShortcut> = listOf(
            Group(PlaceGroup.COWORKING),
            Group(PlaceGroup.LIBRARY),
            Group(PlaceGroup.DEANERY),
            Group(PlaceGroup.DEPARTMENT),
            Group(PlaceGroup.STUDENT_OFFICE),
            Group(PlaceGroup.STUDENT),
            Group(PlaceGroup.SPORT),
            Elevators,
        )

        fun of(directory: PlaceDirectory): List<NavigatorShortcut> =
            (LEADING + directory.amenityKinds.filter(AmenityKind::isFeatured).map(::AmenityType) + TRAILING)
                .filter { shortcut -> directory.places.any(shortcut::matches) }
    }
}

@Immutable
data class NearbyPlace(
    val place: MapPlace,
    val meters: Int,
    val isOnSameFloor: Boolean,
)

fun nearbyPlaces(place: MapPlace, directory: PlaceDirectory, finder: RouteFinder): List<NearbyPlace> {
    val questions = buildList<Pair<PlaceGroup, (MapNode) -> Boolean>> {
        add(PlaceGroup.RESTROOM to { node -> node.kind is NodeKind.Restroom })
        add(PlaceGroup.FOOD to { node -> directory.place(node.id)?.group == PlaceGroup.FOOD })
        if (place.node.kind !is NodeKind.Elevator && place.node.kind !is NodeKind.Stairs) {
            add(PlaceGroup.TRANSIT to { node -> node.kind is NodeKind.Elevator })
        }
    }
    return questions.mapNotNull { (group, matches) ->
        if (place.group == group) return@mapNotNull null
        val (node, cost) = finder.nearest(place.id, maximumCost = NEARBY_MAXIMUM_COST, matches = matches)
            ?: return@mapNotNull null
        val target = directory.place(node.id) ?: return@mapNotNull null
        NearbyPlace(
            place = target,
            meters = MapMetrics.displayMeters(cost),
            isOnSameFloor = target.floor == place.floor,
        )
    }
}

private const val NEARBY_MAXIMUM_COST = 6_000f
