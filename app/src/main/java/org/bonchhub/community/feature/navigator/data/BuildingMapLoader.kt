package org.bonchhub.community.feature.navigator.data

import org.bonchhub.community.feature.navigator.domain.BuildingMap
import org.bonchhub.community.feature.navigator.domain.Campus
import org.bonchhub.community.feature.navigator.domain.Floor
import org.bonchhub.community.feature.navigator.domain.MapEdge
import org.bonchhub.community.feature.navigator.domain.MapEdgeKind
import org.bonchhub.community.feature.navigator.domain.MapNode
import org.bonchhub.community.feature.navigator.domain.MapNodeId
import org.bonchhub.community.feature.navigator.domain.MapPoint
import org.bonchhub.community.feature.navigator.domain.MapRect
import org.bonchhub.community.feature.navigator.domain.NodeKind
import org.bonchhub.community.feature.navigator.domain.RestroomKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class MapAssetException(message: String) : Exception(message)

object BuildingMapLoader {
    const val SUPPORTED_VERSION = 3

    internal val json = Json { ignoreUnknownKeys = true }

    fun parse(raw: String, campus: Campus): BuildingMap = json.decodeFromString<GraphDto>(raw).toDomain(campus)
}

@Serializable
private class GraphDto(
    val version: Int,
    val title: String = "",
    val planSize: SizeDto,
    val contentBounds: RectDto,
    val floors: List<Int>,
    val floorChangeWeight: Float,
    val entrance: String,
    val nodes: List<NodeDto>,
    val edges: List<List<String>> = emptyList(),
    val outdoorEdges: List<List<String>> = emptyList(),
    val transitions: List<TransitionDto> = emptyList(),
) {
    fun toDomain(campus: Campus): BuildingMap {
        if (version != BuildingMapLoader.SUPPORTED_VERSION) {
            throw MapAssetException(
                "Схема корпуса в формате v$version, а приложение понимает только v${BuildingMapLoader.SUPPORTED_VERSION}.",
            )
        }

        val mapNodes = nodes.map(NodeDto::toDomain)
        val indexById = HashMap<MapNodeId, Int>(mapNodes.size)
        mapNodes.forEachIndexed { index, node -> indexById[node.id] = index }

        fun indexOf(id: String): Int = indexById[MapNodeId(id)]
            ?: throw MapAssetException("Разметка ссылается на несуществующий узел $id.")

        val adjacency = Array(mapNodes.size) { mutableListOf<MapEdge>() }
        fun link(a: Int, b: Int, weight: Float, kind: MapEdgeKind) {
            adjacency[a] += MapEdge(b, weight, kind)
            adjacency[b] += MapEdge(a, weight, kind)
        }

        for ((pairs, kind) in listOf(edges to MapEdgeKind.Walk, outdoorEdges to MapEdgeKind.Outdoor)) {
            for (pair in pairs) {
                if (pair.size != 2) continue
                val a = indexOf(pair[0])
                val b = indexOf(pair[1])
                link(a, b, mapNodes[a].point.distanceTo(mapNodes[b].point), kind)
            }
        }

        for (transition in transitions) {
            val kind = when (transition.kind) {
                "stairs" -> MapEdgeKind.Stairs(transition.shaft)
                "elevator" -> MapEdgeKind.Elevator(transition.shaft)
                "boarding" -> MapEdgeKind.Boarding(transition.shaft)
                else -> continue
            }
            link(indexOf(transition.from), indexOf(transition.to), transition.weight, kind)
        }

        return BuildingMap(
            campus = campus,
            hasElevators = adjacency.any { edges ->
                edges.any { it.kind is MapEdgeKind.Elevator || it.kind is MapEdgeKind.Boarding }
            },
            hasOutdoorPaths = adjacency.any { edges -> edges.any { it.kind == MapEdgeKind.Outdoor } },
            title = title,
            planSize = MapPoint(planSize.width, planSize.height),
            contentBounds = MapRect(
                left = contentBounds.x,
                top = contentBounds.y,
                right = contentBounds.x + contentBounds.width,
                bottom = contentBounds.y + contentBounds.height,
            ),
            floors = floors.map(::floorOf).sortedBy(Floor::number),
            floorChangeWeight = floorChangeWeight,
            entranceId = MapNodeId(entrance),
            nodes = mapNodes,
            adjacency = Array(adjacency.size) { adjacency[it].toTypedArray() },
        )
    }
}

private fun floorOf(number: Int): Floor = Floor.of(number)
    ?: throw MapAssetException("В разметке этаж $number, плана которого в сборке нет.")

@Serializable
private class SizeDto(val width: Float, val height: Float)

@Serializable
private class RectDto(val x: Float, val y: Float, val width: Float, val height: Float)

@Serializable
private class NodeDto(
    val id: String,
    val floor: Int,
    val x: Float,
    val y: Float,
    val kind: String = "waypoint",
    val wing: Int? = null,
    val number: String? = null,
    val shaft: String? = null,
    val restroom: String? = null,
) {
    fun toDomain(): MapNode = MapNode(
        id = MapNodeId(id),
        floor = floorOf(floor),
        point = MapPoint(x, y),
        kind = when (kind) {
            "room" -> number?.let { NodeKind.Room(wing, it) } ?: NodeKind.Waypoint
            "restroom" -> NodeKind.Restroom(RestroomKind.of(restroom), wing)
            "elevator" -> shaft?.let(NodeKind::Elevator) ?: NodeKind.Waypoint
            "stairs" -> shaft?.let(NodeKind::Stairs) ?: NodeKind.Waypoint
            "entrance" -> NodeKind.Entrance
            "poi" -> NodeKind.Poi
            else -> NodeKind.Waypoint
        },
    )
}

@Serializable
private class TransitionDto(
    val kind: String,
    val shaft: String,
    val from: String,
    val to: String,
    val weight: Float,
)
