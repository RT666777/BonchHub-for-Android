package org.bonchhub.community.feature.navigator.data

import org.bonchhub.community.feature.navigator.domain.BuildingMap
import org.bonchhub.community.feature.navigator.domain.MapNodeId
import org.bonchhub.community.feature.navigator.domain.MapPlace
import org.bonchhub.community.feature.navigator.domain.MapPoint
import org.bonchhub.community.feature.navigator.domain.PlaceCategory
import org.bonchhub.community.feature.navigator.domain.PlaceContacts
import org.bonchhub.community.feature.navigator.domain.PlaceDirectory
import org.bonchhub.community.feature.navigator.domain.PlaceGroup
import org.bonchhub.community.feature.navigator.domain.PlaceHours
import org.bonchhub.community.feature.navigator.domain.PlaceInfo
import org.bonchhub.community.feature.navigator.domain.PlaceLabel
import org.bonchhub.community.feature.navigator.domain.PlaceLogo
import org.bonchhub.community.feature.navigator.domain.PlaceOutline
import org.bonchhub.community.feature.navigator.domain.PlacePerson
import kotlinx.serialization.Serializable

object PlaceDirectoryLoader {
    fun parse(raw: String, map: BuildingMap): PlaceDirectory {
        val dto = BuildingMapLoader.json.decodeFromString<PlacesDto>(raw)

        val categories = dto.categories.mapValues { (key, category) ->
            PlaceCategory(
                key = key,
                title = category.title,
                color = parseRgb(category.color) ?: NEUTRAL_CATEGORY_COLOR,
                paintsRooms = category.paint ?: false,
            )
        }

        val places = dto.places.map { entry ->
            val node = map.node(MapNodeId(entry.id))
                ?: throw MapAssetException("Место ${entry.id} ссылается на несуществующий узел.")
            MapPlace(
                node = node,
                group = PlaceGroup.of(entry.group) ?: PlaceGroup.OTHER,
                category = entry.category?.let(categories::get),
                name = entry.name,
                wing = entry.wing,
                outline = entry.outline?.let(PlaceOutline::parse),
                label = entry.label?.let {
                    PlaceLabel(text = it.text, point = MapPoint(it.x, it.y), size = it.size, isRotated = it.rotated)
                },
                logo = entry.logo?.let { PlaceLogo(lightAsset = it.light, darkAsset = it.dark, scale = it.scale) },
                info = PlaceInfo(
                    description = entry.description,
                    aliases = entry.aliases.orEmpty(),
                    hours = entry.hours.toDomain(),
                    contacts = entry.contacts.toDomain(),
                    people = entry.people.orEmpty().map { person ->
                        PlacePerson(
                            name = person.name,
                            position = person.position,
                            email = person.email,
                            phones = person.phones.orEmpty(),
                            hours = person.hours,
                            breakTime = person.breakTime,
                            page = person.url,
                        )
                    },
                ),
                amenity = null,
            )
        }
        return PlaceDirectory(places)
    }

    private const val NEUTRAL_CATEGORY_COLOR = 0x94A3B8
}

internal fun parseRgb(value: String?): Int? {
    val text = value?.removePrefix("#") ?: return null
    if (text.length != 6) return null
    return text.toIntOrNull(radix = 16)
}

@Serializable
internal class WireHours(
    val kind: String,
    val from: String,
    val to: String,
    val weekdays: List<Int>? = null,
)

@Serializable
internal class WireContacts(
    val phone: String? = null,
    val email: String? = null,
    val website: String? = null,
    val telegram: String? = null,
)

internal fun List<WireHours>?.toDomain(): PlaceHours = PlaceHours(
    orEmpty().mapNotNull { entry ->
        val kind = PlaceHours.Interval.Kind.entries.firstOrNull { it.key == entry.kind } ?: return@mapNotNull null
        val start = PlaceHours.minutesOf(entry.from) ?: return@mapNotNull null
        val end = PlaceHours.minutesOf(entry.to) ?: return@mapNotNull null
        if (end <= start) return@mapNotNull null
        PlaceHours.Interval(kind, start, end, entry.weekdays?.toSet())
    },
)

internal fun WireContacts?.toDomain(): PlaceContacts = PlaceContacts(
    phone = this?.phone?.takeIf(String::isNotBlank),
    email = this?.email?.takeIf(String::isNotBlank),
    website = this?.website?.takeIf(String::isNotBlank),
    telegram = this?.telegram?.takeIf(String::isNotBlank),
)

@Serializable
private class PlacesDto(
    val version: Int,
    val categories: Map<String, CategoryDto> = emptyMap(),
    val places: List<PlaceDto> = emptyList(),
)

@Serializable
private class CategoryDto(val title: String, val color: String? = null, val paint: Boolean? = null)

@Serializable
private class LabelDto(val text: String, val x: Float, val y: Float, val size: Float, val rotated: Boolean = false)

@Serializable
private class LogoDto(val light: String, val dark: String, val scale: Float = 1f)

@Serializable
private class PersonDto(
    val name: String,
    val position: String? = null,
    val email: String? = null,
    val phones: List<String>? = null,
    val hours: String? = null,
    @kotlinx.serialization.SerialName("break") val breakTime: String? = null,
    val url: String? = null,
)

@Serializable
private class PlaceDto(
    val id: String,
    val group: String,
    val category: String? = null,
    val name: String? = null,
    val wing: Int? = null,
    val outline: String? = null,
    val label: LabelDto? = null,
    val logo: LogoDto? = null,
    val description: String? = null,
    val aliases: List<String>? = null,
    val hours: List<WireHours>? = null,
    val contacts: WireContacts? = null,
    val people: List<PersonDto>? = null,
)
