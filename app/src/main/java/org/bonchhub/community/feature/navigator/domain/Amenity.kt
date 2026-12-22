package org.bonchhub.community.feature.navigator.domain

data class AmenityKind(
    val key: String,
    val title: String,
    val pluralTitle: String,
    val symbol: String,
    val color: Int,
    val group: PlaceGroup?,
    val keywords: List<String>,
    val isFeatured: Boolean,
    val sort: Int,
)

enum class AmenityStatus(val key: String) {
    OK("ok"),
    OUT_OF_ORDER("outOfOrder"),
    CLOSED("closed"),
    ;

    val isAvailable: Boolean get() = this == OK

    companion object {
        fun of(key: String?): AmenityStatus = entries.firstOrNull { it.key == key } ?: OK
    }
}

data class Amenity(
    val id: Int,
    val kind: AmenityKind,
    val floor: Floor,
    val point: MapPoint,
    val title: String?,
    val details: String?,
    val status: AmenityStatus,
    val statusNote: String?,
    val anchor: MapNodeId?,
    val hours: PlaceHours,
) {
    val nodeId: MapNodeId get() = nodeIdOf(id)

    companion object {
        private const val PREFIX = "point:"

        fun nodeIdOf(id: Int): MapNodeId = MapNodeId("$PREFIX$id")

        fun idOf(node: MapNodeId): Int? =
            node.value.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)?.toIntOrNull()
    }
}

data class PlaceOverride(
    val placeId: MapNodeId,
    val name: String?,
    val group: PlaceGroup?,
    val details: String?,
    val aliases: List<String>?,
    val hours: PlaceHours?,
    val contacts: PlaceContacts?,
    val isHidden: Boolean,
)

data class NavigatorOverlay(
    val revision: Long,
    val kinds: List<AmenityKind>,
    val amenities: List<Amenity>,
    val overrides: Map<MapNodeId, PlaceOverride>,
) {
    val isEmpty: Boolean get() = amenities.isEmpty() && overrides.isEmpty()

    companion object {
        val Empty = NavigatorOverlay(revision = 0, kinds = emptyList(), amenities = emptyList(), overrides = emptyMap())
    }
}
