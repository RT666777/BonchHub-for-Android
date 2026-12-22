package org.bonchhub.community.feature.navigator.domain

import kotlin.math.abs

sealed interface RoutePlan {
    data class Found(val route: Route) : RoutePlan
    data class Failed(val failure: RoutingFailure) : RoutePlan

    val routeOrNull: Route? get() = (this as? Found)?.route
}

class RouteFinder(private val map: BuildingMap) {
    fun route(from: MapNodeId, to: MapNodeId, options: RouteOptions = RouteOptions()): RoutePlan {
        val start = map.indexOf(from) ?: return RoutePlan.Failed(RoutingFailure.UnknownEndpoint(from))
        val goal = map.indexOf(to) ?: return RoutePlan.Failed(RoutingFailure.UnknownEndpoint(to))
        if (start == goal) return RoutePlan.Failed(RoutingFailure.SameNode)

        return search(start, goal, options)
            ?.let { (steps, cost) -> RoutePlan.Found(Route.of(steps, cost, options)) }
            ?: RoutePlan.Failed(RoutingFailure.Unreachable(options))
    }

    fun nearest(
        from: MapNodeId,
        options: RouteOptions = RouteOptions(),
        maximumCost: Float = Float.MAX_VALUE,
        matches: (MapNode) -> Boolean,
    ): Pair<MapNode, Float>? {
        val start = map.indexOf(from) ?: return null
        val count = map.nodes.size
        val costSoFar = FloatArray(count) { Float.MAX_VALUE }
        val closed = BooleanArray(count)
        costSoFar[start] = 0f
        val frontier = MinHeap(count / 4 + 1)
        frontier.push(start, 0f)

        while (true) {
            val current = frontier.pop() ?: return null
            if (closed[current]) continue
            closed[current] = true
            val cost = costSoFar[current]
            if (cost > maximumCost) return null
            if (current != start && matches(map.node(current))) return map.node(current) to cost

            for (edge in map.adjacency[current]) {
                if (closed[edge.target] || !options.allows(edge.kind)) continue
                val candidate = cost + edge.weight
                if (candidate >= costSoFar[edge.target]) continue
                costSoFar[edge.target] = candidate
                frontier.push(edge.target, candidate)
            }
        }
    }

    private fun search(start: Int, goal: Int, options: RouteOptions): Pair<List<RouteStep>, Float>? {
        val count = map.nodes.size
        val costSoFar = FloatArray(count) { Float.MAX_VALUE }
        val cameFrom = IntArray(count) { -1 }
        val cameVia = arrayOfNulls<MapEdgeKind>(count)
        val closed = BooleanArray(count)

        costSoFar[start] = 0f
        val frontier = MinHeap(initialCapacity = count / 4 + 1)
        frontier.push(start, heuristic(start, goal))

        while (true) {
            val current = frontier.pop() ?: break
            if (current == goal) return reconstruct(goal, cameFrom, cameVia) to costSoFar[goal]
            if (closed[current]) continue
            closed[current] = true

            for (edge in map.adjacency[current]) {
                if (closed[edge.target] || !options.allows(edge.kind)) continue
                val candidate = costSoFar[current] + edge.weight
                if (candidate >= costSoFar[edge.target]) continue
                costSoFar[edge.target] = candidate
                cameFrom[edge.target] = current
                cameVia[edge.target] = edge.kind
                frontier.push(edge.target, candidate + heuristic(edge.target, goal))
            }
        }

        return null
    }

    private fun heuristic(index: Int, goal: Int): Float {
        val a = map.node(index)
        val b = map.node(goal)
        val floors = abs(a.floor.number - b.floor.number)
        return a.point.distanceTo(b.point) + floors * map.floorChangeWeight
    }

    private fun reconstruct(goal: Int, cameFrom: IntArray, cameVia: Array<MapEdgeKind?>): List<RouteStep> {
        val path = ArrayDeque<RouteStep>()
        var current = goal
        path.addFirst(RouteStep(map.node(current), cameVia[current]))
        while (cameFrom[current] >= 0) {
            current = cameFrom[current]
            path.addFirst(RouteStep(map.node(current), cameVia[current]))
        }
        return path.toList()
    }
}

private class MinHeap(initialCapacity: Int) {
    private var nodes = IntArray(initialCapacity.coerceAtLeast(16))
    private var priorities = FloatArray(nodes.size)
    private var size = 0

    fun push(node: Int, priority: Float) {
        if (size == nodes.size) grow()
        nodes[size] = node
        priorities[size] = priority
        var child = size
        size++
        while (child > 0) {
            val parent = (child - 1) / 2
            if (priorities[child] >= priorities[parent]) break
            swap(child, parent)
            child = parent
        }
    }

    fun pop(): Int? {
        if (size == 0) return null
        val top = nodes[0]
        size--
        swap(0, size)

        var parent = 0
        while (true) {
            val left = parent * 2 + 1
            val right = left + 1
            var smallest = parent
            if (left < size && priorities[left] < priorities[smallest]) smallest = left
            if (right < size && priorities[right] < priorities[smallest]) smallest = right
            if (smallest == parent) break
            swap(parent, smallest)
            parent = smallest
        }

        return top
    }

    private fun swap(a: Int, b: Int) {
        val node = nodes[a]
        nodes[a] = nodes[b]
        nodes[b] = node
        val priority = priorities[a]
        priorities[a] = priorities[b]
        priorities[b] = priority
    }

    private fun grow() {
        nodes = nodes.copyOf(nodes.size * 2)
        priorities = priorities.copyOf(priorities.size * 2)
    }
}
