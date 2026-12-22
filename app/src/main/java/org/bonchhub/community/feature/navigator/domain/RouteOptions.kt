package org.bonchhub.community.feature.navigator.domain

import androidx.compose.runtime.Immutable

@Immutable
data class RouteOptions(
    val mode: Mode = Mode.OPTIMAL,
    val avoidsOutdoor: Boolean = false,
) {
    enum class Mode(val key: String) {
        OPTIMAL("optimal"),
        STAIRS("stairs"),
        ELEVATOR("elevator"),
        ;

        companion object {
            fun of(key: String?): Mode = entries.firstOrNull { it.key == key } ?: OPTIMAL
        }
    }

    fun allows(kind: MapEdgeKind): Boolean = when (kind) {
        MapEdgeKind.Walk -> true
        MapEdgeKind.Outdoor -> !avoidsOutdoor
        is MapEdgeKind.Stairs -> mode != Mode.ELEVATOR
        is MapEdgeKind.Elevator, is MapEdgeKind.Boarding -> mode != Mode.STAIRS
    }
}
