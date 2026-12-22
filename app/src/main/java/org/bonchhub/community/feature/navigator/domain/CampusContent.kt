package org.bonchhub.community.feature.navigator.domain

class CampusContent(
    val map: BuildingMap,
    val places: PlaceDirectory,
    val searchIndex: MapSearchIndex,
    val overlayRevision: Long,
)

object CampusContentComposer {
    const val MAXIMUM_ANCHOR_DISTANCE = 160f

    fun compose(map: BuildingMap, places: PlaceDirectory, overlay: NavigatorOverlay): CampusContent {
        val overridden = applyOverrides(overlay.overrides, places)

        val attachments = ArrayList<BuildingMap.Attachment>(overlay.amenities.size)
        val amenityPlaces = ArrayList<MapPlace>(overlay.amenities.size)
        for (amenity in overlay.amenities) {
            if (amenity.floor !in map.floors || !map.planBounds.contains(amenity.point)) continue
            val anchor = anchorOf(amenity, map) ?: continue
            val node = MapNode(
                id = amenity.nodeId,
                floor = amenity.floor,
                point = amenity.point,
                kind = NodeKind.Amenity(amenity.kind.key),
            )
            attachments += BuildingMap.Attachment(node, anchor.id)
            amenityPlaces += placeOf(amenity, node)
        }

        val composedMap = map.adding(attachments)
        val placed = amenityPlaces.filter { composedMap.indexOf(it.id) != null }
        val directory = PlaceDirectory(overridden + placed)

        return CampusContent(
            map = composedMap,
            places = directory,
            searchIndex = MapSearchIndex(directory),
            overlayRevision = overlay.revision,
        )
    }

    private fun anchorOf(amenity: Amenity, map: BuildingMap): MapNode? {
        val hinted = amenity.anchor?.let(map::node)
        if (hinted != null && hinted.floor == amenity.floor &&
            hinted.point.distanceTo(amenity.point) <= MAXIMUM_ANCHOR_DISTANCE
        ) {
            return hinted
        }
        return map.nearestWalkableNode(amenity.point, amenity.floor, MAXIMUM_ANCHOR_DISTANCE)
    }

    private fun placeOf(amenity: Amenity, node: MapNode): MapPlace = MapPlace(
        node = node,
        group = amenity.kind.group ?: PlaceGroup.OTHER,
        category = null,
        name = amenity.title,
        wing = null,
        outline = null,
        label = null,
        logo = null,
        info = PlaceInfo(description = amenity.details, hours = amenity.hours),
        amenity = amenity,
    )

    private fun applyOverrides(
        overrides: Map<MapNodeId, PlaceOverride>,
        places: PlaceDirectory,
    ): List<MapPlace> {
        if (overrides.isEmpty()) return places.places
        return places.places.mapNotNull { place ->
            val override = overrides[place.id] ?: return@mapNotNull place
            if (override.isHidden) null else place.applying(override)
        }
    }

    private fun MapPlace.applying(override: PlaceOverride): MapPlace = copy(
        group = override.group ?: group,
        name = overridden(override.name, name),
        info = info.copy(
            description = overridden(override.details, info.description),
            aliases = override.aliases ?: info.aliases,
            hours = override.hours ?: info.hours,
            contacts = override.contacts ?: info.contacts,
        ),
    )

    private fun overridden(value: String?, asset: String?): String? = when {
        value == null -> asset
        value.isEmpty() -> null
        else -> value
    }
}
