package org.bonchhub.community.feature.navigator.data

import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.PathParser
import org.bonchhub.community.feature.navigator.domain.Floor
import org.bonchhub.community.feature.navigator.domain.MapNodeId
import org.bonchhub.community.feature.navigator.domain.MapPlace
import org.bonchhub.community.feature.navigator.domain.MapPoint
import org.bonchhub.community.feature.navigator.domain.PlaceCategory
import org.bonchhub.community.feature.navigator.domain.PlaceLabel
import kotlinx.serialization.Serializable

class FloorPlanShape(
    val path: Path,
    val bounds: RectF,
    val fill: Int?,
    val stroke: Int?,
    val strokeWidth: Float,
)

class FloorPlanRoom(
    val id: MapNodeId,
    val path: Path?,
    val bounds: RectF,
    val category: PlaceCategory?,
    val label: PlaceLabel?,
    val logo: FloorPlanLogo?,
)

class FloorPlanLogo(
    val light: Bitmap,
    val dark: Bitmap,
    val center: MapPoint,
    val height: Float,
)

class FloorPlan(
    val floor: Floor,
    val width: Float,
    val height: Float,
    val shapes: List<FloorPlanShape>,
    val rooms: List<FloorPlanRoom>,
)

object FloorPlanLoader {
    private const val DEFAULT_LABEL_SIZE = 15.4f

    fun parse(
        floor: Floor,
        raw: String,
        places: List<MapPlace>,
        logo: (asset: String) -> Bitmap?,
    ): FloorPlan {
        val dto = BuildingMapLoader.json.decodeFromString<PlanDto>(raw)

        val shapes = dto.groups.mapNotNull { group ->
            if (group.fill == null && group.stroke == null) return@mapNotNull null
            val path = pathOf(group.d)
                ?: throw MapAssetException("План ${floor.number} этажа содержит путь, который не удалось разобрать.")
            if (group.evenOdd == true) path.fillType = Path.FillType.EVEN_ODD
            FloorPlanShape(
                path = path,
                bounds = RectF().also { path.computeBounds(it, true) },
                fill = parseRgb(group.fill),
                stroke = parseRgb(group.stroke),
                strokeWidth = group.strokeWidth,
            )
        }

        val rooms = places
            .filter { it.outline != null || it.logo != null }
            .map { place ->
                val path = place.outline?.pathData?.let(::pathOf)
                val bounds = RectF().also { rect ->
                    if (path != null) {
                        path.computeBounds(rect, true)
                    } else {
                        rect.set(place.center.x, place.center.y, place.center.x, place.center.y)
                    }
                }
                FloorPlanRoom(
                    id = place.id,
                    path = path,
                    bounds = bounds,
                    category = place.category?.takeIf(PlaceCategory::paintsRooms),
                    label = place.label,
                    logo = place.logo?.let { source ->
                        val light = logo(source.lightAsset) ?: return@let null
                        val dark = logo(source.darkAsset) ?: return@let null
                        FloorPlanLogo(
                            light = light,
                            dark = dark,
                            center = place.label?.point ?: place.center,
                            height = (place.label?.size ?: DEFAULT_LABEL_SIZE) * source.scale,
                        )
                    },
                )
            }

        return FloorPlan(
            floor = floor,
            width = dto.viewport.width,
            height = dto.viewport.height,
            shapes = shapes,
            rooms = rooms,
        )
    }

    private fun pathOf(data: String): Path? = runCatching { PathParser.createPathFromPathData(data) }.getOrNull()
}

@Serializable
private class PlanDto(
    val viewport: ViewportDto,
    val groups: List<GroupDto> = emptyList(),
)

@Serializable
private class ViewportDto(val width: Float, val height: Float)

@Serializable
private class GroupDto(
    val fill: String? = null,
    val stroke: String? = null,
    val strokeWidth: Float = 0f,
    val evenOdd: Boolean? = null,
    val d: String = "",
)
