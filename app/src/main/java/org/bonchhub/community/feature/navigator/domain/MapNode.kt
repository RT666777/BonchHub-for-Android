package org.bonchhub.community.feature.navigator.domain

@JvmInline
value class MapNodeId(val value: String) {
    override fun toString(): String = value
}

enum class RestroomKind {
    ANY,
    MAN,
    WOMAN,

    INV,
    ;

    companion object {
        fun of(raw: String?): RestroomKind =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ANY
    }
}

sealed interface NodeKind {
    data object Waypoint : NodeKind

    data class Room(val wing: Int?, val number: String) : NodeKind

    data class Restroom(val kind: RestroomKind, val wing: Int?) : NodeKind

    data class Elevator(val shaft: String) : NodeKind

    data class Stairs(val shaft: String) : NodeKind

    data object Entrance : NodeKind

    data object Poi : NodeKind

    data class Amenity(val kind: String) : NodeKind
}

data class MapPoint(val x: Float, val y: Float) {
    fun distanceTo(other: MapPoint): Float = kotlin.math.hypot(other.x - x, other.y - y)
}

data class MapRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val center: MapPoint get() = MapPoint((left + right) / 2f, (top + bottom) / 2f)
    val isEmpty: Boolean get() = width <= 0f || height <= 0f

    fun contains(point: MapPoint): Boolean =
        point.x >= left && point.x <= right && point.y >= top && point.y <= bottom

    fun inset(by: Float): MapRect = MapRect(left + by, top + by, right - by, bottom - by)

    companion object {
        fun around(point: MapPoint): MapRect = MapRect(point.x, point.y, point.x, point.y)
    }
}

data class MapNode(
    val id: MapNodeId,
    val floor: Floor,
    val point: MapPoint,
    val kind: NodeKind,
) {
    val isAddressable: Boolean get() = kind !is NodeKind.Waypoint

    val elevatorNumber: String? get() = (kind as? NodeKind.Elevator)?.shaft?.let(::shaftNumber)
}

fun shaftNumber(shaft: String): String? = shaft.dropWhile { !it.isDigit() }.takeIf(String::isNotEmpty)
