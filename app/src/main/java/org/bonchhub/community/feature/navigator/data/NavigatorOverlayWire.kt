package org.bonchhub.community.feature.navigator.data

import org.bonchhub.community.feature.navigator.domain.Amenity
import org.bonchhub.community.feature.navigator.domain.AmenityKind
import org.bonchhub.community.feature.navigator.domain.AmenityStatus
import org.bonchhub.community.feature.navigator.domain.Floor
import org.bonchhub.community.feature.navigator.domain.MapNodeId
import org.bonchhub.community.feature.navigator.domain.MapPoint
import org.bonchhub.community.feature.navigator.domain.NavigatorOverlay
import org.bonchhub.community.feature.navigator.domain.PlaceGroup
import org.bonchhub.community.feature.navigator.domain.PlaceOverride
import kotlinx.serialization.Serializable

@Serializable
internal class NavigatorOverlayDto(
    val version: Int,
    val campus: String? = null,
    val revision: Long,
    val kinds: List<KindDto> = emptyList(),
    val points: List<PointDto> = emptyList(),
    val places: List<PlaceOverrideDto> = emptyList(),
) {
    @Serializable
    class KindDto(
        val key: String,
        val title: String,
        val pluralTitle: String? = null,
        val symbol: String = "",
        val color: String? = null,
        val group: String? = null,
        val keywords: List<String>? = null,
        val featured: Boolean? = null,
        val sort: Int? = null,
    )

    @Serializable
    class PointDto(
        val id: Int,
        val kind: String,
        val floor: Int,
        val x: Float,
        val y: Float,
        val title: String? = null,
        val description: String? = null,
        val status: String? = null,
        val statusNote: String? = null,
        val anchor: String? = null,
        val hours: List<WireHours>? = null,
    )

    @Serializable
    class PlaceOverrideDto(
        val id: String,
        val name: String? = null,
        val group: String? = null,
        val description: String? = null,
        val aliases: List<String>? = null,
        val hours: List<WireHours>? = null,
        val contacts: WireContacts? = null,
        val hidden: Boolean? = null,
    )
}

class UnsupportedOverlayException(version: Int) :
    Exception("Оверлей навигатора в формате v$version, а приложение понимает v${NavigatorOverlayWire.SUPPORTED_VERSION}.")

object NavigatorOverlayWire {
    const val SUPPORTED_VERSION = 1

    fun parse(raw: String): NavigatorOverlay {
        val document = BuildingMapLoader.json.decodeFromString<NavigatorOverlayDto>(raw)
        if (document.version != SUPPORTED_VERSION) throw UnsupportedOverlayException(document.version)

        val kinds = document.kinds.map(::kindOf)
        val kindsByKey = kinds.associateBy(AmenityKind::key)

        val amenities = document.points.mapNotNull { point ->
            val kind = kindsByKey[point.kind] ?: return@mapNotNull null
            val floor = Floor.of(point.floor) ?: return@mapNotNull null
            Amenity(
                id = point.id,
                kind = kind,
                floor = floor,
                point = MapPoint(point.x, point.y),
                title = point.title?.takeIf(String::isNotBlank),
                details = point.description?.takeIf(String::isNotBlank),
                status = AmenityStatus.of(point.status),
                statusNote = point.statusNote?.takeIf(String::isNotBlank),
                anchor = point.anchor?.let(::MapNodeId),
                hours = point.hours.toDomain(),
            )
        }

        val overrides = document.places.associate { place ->
            val id = MapNodeId(place.id)
            id to PlaceOverride(
                placeId = id,
                name = place.name,
                group = PlaceGroup.of(place.group),
                details = place.description,
                aliases = place.aliases,
                hours = place.hours?.toDomain(),
                contacts = place.contacts?.toDomain(),
                isHidden = place.hidden ?: false,
            )
        }

        return NavigatorOverlay(
            revision = document.revision,
            kinds = kinds,
            amenities = amenities,
            overrides = overrides,
        )
    }

    private fun kindOf(wire: NavigatorOverlayDto.KindDto) = AmenityKind(
        key = wire.key,
        title = wire.title,
        pluralTitle = wire.pluralTitle?.takeIf(String::isNotBlank) ?: wire.title,
        symbol = wire.symbol,
        color = parseRgb(wire.color) ?: 0x94A3B8,
        group = PlaceGroup.of(wire.group),
        keywords = wire.keywords.orEmpty(),
        isFeatured = wire.featured ?: false,
        sort = wire.sort ?: 100,
    )
}
