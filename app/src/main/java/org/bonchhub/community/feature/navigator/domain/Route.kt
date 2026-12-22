package org.bonchhub.community.feature.navigator.domain

import androidx.compose.runtime.Immutable
import kotlin.math.max
import kotlin.math.roundToInt

sealed interface RouteSegmentExit {
    data object Arrival : RouteSegmentExit

    data class Stairs(val shaft: String, val to: Floor) : RouteSegmentExit

    data class Elevator(val shaft: String, val to: Floor) : RouteSegmentExit

    val targetFloor: Floor?
        get() = when (this) {
            Arrival -> null
            is Stairs -> to
            is Elevator -> to
        }
}

@Immutable
data class RouteSegment(
    val floor: Floor,
    val nodes: List<MapNode>,
    val exit: RouteSegmentExit,
    val outdoorLegs: Set<Int>,
) {
    val points: List<MapPoint> get() = nodes.map(MapNode::point)

    val length: Float get() = points.zipWithNext { a, b -> a.distanceTo(b) }.sum()

    val goesOutdoors: Boolean get() = outdoorLegs.isNotEmpty()
}

class RouteStep(val node: MapNode, val via: MapEdgeKind?)

@Immutable
class Route(
    val nodes: List<MapNode>,
    val segments: List<RouteSegment>,
    val cost: Float,
    val options: RouteOptions,
) {
    val origin: MapNode? get() = nodes.firstOrNull()
    val destination: MapNode? get() = nodes.lastOrNull()

    val floors: List<Floor> get() = segments.map(RouteSegment::floor)

    val walkingLength: Float get() = segments.sumOf { it.length.toDouble() }.toFloat()

    val minutes: Int get() = MapMetrics.minutesOf(cost)

    val walkingMeters: Int get() = MapMetrics.displayMeters(walkingLength)

    val goesOutdoors: Boolean get() = segments.any(RouteSegment::goesOutdoors)

    override fun equals(other: Any?): Boolean =
        this === other || (other is Route && other.nodes == nodes && other.options == options)

    override fun hashCode(): Int = 31 * nodes.hashCode() + options.hashCode()

    companion object {
        fun of(steps: List<RouteStep>, cost: Float, options: RouteOptions): Route {
            val nodes = steps.map(RouteStep::node)
            if (steps.isEmpty()) return Route(nodes, emptyList(), cost, options)

            val result = mutableListOf<RouteSegment>()
            var current = mutableListOf(steps.first().node)
            var outdoor = mutableSetOf<Int>()
            var enteredVertically = false

            for (step in steps.drop(1)) {
                val previous = current.last()
                if (step.node.floor == previous.floor) {
                    if (step.via == MapEdgeKind.Outdoor) outdoor += current.size - 1
                    current += step.node
                    continue
                }

                val exit = when (val via = step.via) {
                    is MapEdgeKind.Elevator -> RouteSegmentExit.Elevator(via.shaft, step.node.floor)
                    is MapEdgeKind.Stairs -> RouteSegmentExit.Stairs(via.shaft, step.node.floor)
                    else -> RouteSegmentExit.Stairs("", step.node.floor)
                }

                val last = result.lastOrNull()
                if (enteredVertically && current.size == 1 && last != null) {
                    result[result.lastIndex] = last.copy(exit = exit)
                } else {
                    result += RouteSegment(previous.floor, current, exit, outdoor)
                }
                current = mutableListOf(step.node)
                outdoor = mutableSetOf()
                enteredVertically = true
            }

            result += RouteSegment(current.last().floor, current, RouteSegmentExit.Arrival, outdoor)
            return Route(nodes, result, cost, options)
        }
    }
}

sealed interface RoutingFailure {
    data object SameNode : RoutingFailure

    data class UnknownEndpoint(val id: MapNodeId) : RoutingFailure

    data class Unreachable(val options: RouteOptions) : RoutingFailure
}

object MapMetrics {
    const val METERS_PER_UNIT = 1f / 10.5f

    const val WALKING_METERS_PER_MINUTE = 70f

    fun unitsOf(meters: Float): Float = meters / METERS_PER_UNIT

    fun metersOf(units: Float): Float = units * METERS_PER_UNIT

    fun displayMeters(units: Float): Int = max(5, (metersOf(units) / 5f).roundToInt() * 5)

    fun minutesOf(cost: Float): Int = max(1, (metersOf(cost) / WALKING_METERS_PER_MINUTE).roundToInt())
}
