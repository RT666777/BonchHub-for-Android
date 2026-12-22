package org.bonchhub.community.feature.navigator.domain

class PlaceDirectory(val places: List<MapPlace>) {
    private val byId: Map<MapNodeId, MapPlace> = places.associateBy(MapPlace::id)
    private val byFloor: Map<Floor, List<MapPlace>> = places.groupBy(MapPlace::floor)

    val amenityKinds: List<AmenityKind> = places
        .mapNotNull { it.amenity?.kind }
        .distinctBy(AmenityKind::key)
        .sortedWith(compareBy(AmenityKind::sort, AmenityKind::key))

    fun place(id: MapNodeId): MapPlace? = byId[id]

    fun placesOn(floor: Floor): List<MapPlace> = byFloor[floor].orEmpty()

    fun hitTest(point: MapPoint, floor: Floor, tolerance: Float): MapPlace? {
        val candidates = placesOn(floor)

        fun nearestWithoutOutline(limit: Float): MapPlace? = candidates
            .asSequence()
            .filter { it.outline == null }
            .map { it to it.anchor.distanceTo(point) }
            .filter { (_, distance) -> distance <= limit }
            .minByOrNull { (_, distance) -> distance }
            ?.first

        nearestWithoutOutline(tolerance * DIRECT_HIT_FRACTION)?.let { return it }

        candidates
            .filter { it.outline?.contains(point) == true }
            .minByOrNull { it.outline!!.area }
            ?.let { return it }

        return nearestWithoutOutline(tolerance)
    }

    fun landmark(place: MapPlace): MapPlace? = placesOn(place.floor)
        .asSequence()
        .filter { it.id != place.id && it.roomNumber != null }
        .map { it to it.anchor.distanceTo(place.anchor) }
        .filter { (_, distance) -> distance <= LANDMARK_RADIUS }
        .minByOrNull { (_, distance) -> distance }
        ?.first

    val popular: List<MapPlace> by lazy {
        POPULAR_ORDER.flatMap { (group, limit) ->
            places
                .filter { it.group == group && it.name != null }
                .sortedWith(compareBy<MapPlace> { it.floor.number }.thenBy { it.id.value })
                .distinctBy { it.name }
                .take(limit)
        }
    }

    private companion object {
        const val DIRECT_HIT_FRACTION = 0.55f

        const val LANDMARK_RADIUS = 220f

        val POPULAR_ORDER = listOf(
            PlaceGroup.FOOD to 3,
            PlaceGroup.COWORKING to 2,
            PlaceGroup.LIBRARY to 2,
            PlaceGroup.STUDENT_OFFICE to 2,
            PlaceGroup.STUDENT to 2,
            PlaceGroup.DEANERY to 2,
            PlaceGroup.SPORT to 1,
            PlaceGroup.MUSEUM to 1,
        )
    }
}
