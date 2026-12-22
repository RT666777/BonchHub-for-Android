package org.bonchhub.community.feature.navigator.domain

sealed interface MapEdgeKind {
    data object Walk : MapEdgeKind

    data object Outdoor : MapEdgeKind

    data class Stairs(val shaft: String) : MapEdgeKind

    data class Elevator(val shaft: String) : MapEdgeKind

    data class Boarding(val shaft: String) : MapEdgeKind

    val isVertical: Boolean get() = this is Stairs || this is Elevator
}

class MapEdge(
    val target: Int,
    val weight: Float,
    val kind: MapEdgeKind,
)

class BuildingMap(
    val campus: Campus,
    val hasElevators: Boolean,
    val hasOutdoorPaths: Boolean,
    val title: String,
    val planSize: MapPoint,
    val contentBounds: MapRect,
    val floors: List<Floor>,
    val floorChangeWeight: Float,
    val entranceId: MapNodeId,
    val nodes: List<MapNode>,
    val adjacency: Array<Array<MapEdge>>,
) {
    private val indexById: Map<MapNodeId, Int> =
        HashMap<MapNodeId, Int>(nodes.size).apply {
            nodes.forEachIndexed { index, node -> put(node.id, index) }
        }

    val planBounds: MapRect get() = MapRect(0f, 0f, planSize.x, planSize.y)

    val entrance: MapNode? get() = node(entranceId)

    fun indexOf(id: MapNodeId): Int? = indexById[id]

    fun node(index: Int): MapNode = nodes[index]

    fun node(id: MapNodeId): MapNode? = indexById[id]?.let(nodes::get)

    class Attachment(
        val node: MapNode,
        val anchor: MapNodeId,
    )

    fun adding(attachments: List<Attachment>): BuildingMap {
        if (attachments.isEmpty()) return this

        val newNodes = nodes.toMutableList()
        val newAdjacency = adjacency.map { it.toMutableList() }.toMutableList()
        val added = HashSet<MapNodeId>()

        for (attachment in attachments) {
            val id = attachment.node.id
            if (id in indexById || id in added) continue
            val anchorIndex = indexById[attachment.anchor] ?: continue
            if (nodes[anchorIndex].floor != attachment.node.floor) continue

            val index = newNodes.size
            val weight = nodes[anchorIndex].point.distanceTo(attachment.node.point)
            newNodes += attachment.node
            newAdjacency += mutableListOf(MapEdge(anchorIndex, weight, MapEdgeKind.Walk))
            newAdjacency[anchorIndex] += MapEdge(index, weight, MapEdgeKind.Walk)
            added += id
        }

        if (added.isEmpty()) return this
        return BuildingMap(
            campus = campus,
            hasElevators = hasElevators,
            hasOutdoorPaths = hasOutdoorPaths,
            title = title,
            planSize = planSize,
            contentBounds = contentBounds,
            floors = floors,
            floorChangeWeight = floorChangeWeight,
            entranceId = entranceId,
            nodes = newNodes,
            adjacency = Array(newAdjacency.size) { newAdjacency[it].toTypedArray() },
        )
    }

    fun nearestWalkableNode(
        to: MapPoint,
        on: Floor,
        maximumDistance: Float = NEAREST_NODE_RADIUS,
    ): MapNode? {
        var best: MapNode? = null
        var bestDistance = Float.MAX_VALUE
        nodes.forEachIndexed { index, node ->
            if (node.floor != on) return@forEachIndexed
            if (adjacency[index].none { it.kind == MapEdgeKind.Walk }) return@forEachIndexed
            val distance = node.point.distanceTo(to)
            if (distance <= maximumDistance && distance < bestDistance) {
                best = node
                bestDistance = distance
            }
        }
        return best
    }

    private companion object {
        const val NEAREST_NODE_RADIUS = 90f
    }
}
