package org.bonchhub.community.feature.navigator.ui

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import org.bonchhub.community.R
import org.bonchhub.community.feature.navigator.domain.AmenityStatus
import org.bonchhub.community.feature.navigator.domain.EndpointSource
import org.bonchhub.community.feature.navigator.domain.MapNode
import org.bonchhub.community.feature.navigator.domain.MapPlace
import org.bonchhub.community.feature.navigator.domain.NavigatorEndpoint
import org.bonchhub.community.feature.navigator.domain.NavigatorShortcut
import org.bonchhub.community.feature.navigator.domain.NodeKind
import org.bonchhub.community.feature.navigator.domain.PlaceDirectory
import org.bonchhub.community.feature.navigator.domain.PlaceGroup
import org.bonchhub.community.feature.navigator.domain.RestroomKind
import org.bonchhub.community.feature.navigator.domain.RouteOptions
import org.bonchhub.community.feature.navigator.domain.RouteSegment
import org.bonchhub.community.feature.navigator.domain.RouteSegmentExit
import org.bonchhub.community.feature.navigator.domain.RoutingFailure
import org.bonchhub.community.feature.navigator.domain.numberText
import org.bonchhub.community.feature.navigator.domain.shaftNumber

@Stable
class PlaceNaming(private val resources: Resources) {
    fun title(place: MapPlace): String {
        place.name?.let { return it }
        place.amenity?.let { return it.kind.title }
        if (place.node.kind is NodeKind.Room) place.roomNumberText?.let { return room(it) }
        return title(place.node)
    }

    fun title(node: MapNode): String = when (val kind = node.kind) {
        is NodeKind.Room -> room(kind.numberText)
        is NodeKind.Restroom -> resources.getString(kind.kind.titleRes)
        is NodeKind.Elevator -> shaftNumber(kind.shaft)
            ?.let { resources.getString(R.string.navigator_place_elevator, it) }
            ?: resources.getString(R.string.navigator_place_elevator_plain)
        is NodeKind.Stairs -> resources.getString(R.string.navigator_place_stairs)
        NodeKind.Entrance -> resources.getString(R.string.navigator_place_entrance)
        NodeKind.Poi -> resources.getString(R.string.navigator_place_poi)
        is NodeKind.Amenity, NodeKind.Waypoint -> resources.getString(R.string.navigator_place_point)
    }

    fun subtitle(place: MapPlace): String? {
        when (place.node.kind) {
            is NodeKind.Restroom, is NodeKind.Elevator, is NodeKind.Stairs, NodeKind.Entrance,
            NodeKind.Waypoint -> return null
            is NodeKind.Amenity -> return place.amenity?.kind?.title?.takeIf { place.name != null }
            is NodeKind.Room, NodeKind.Poi -> Unit
        }
        val title = title(place)
        place.category?.title
            ?.takeIf { it !in GENERIC_CATEGORY_TITLES && !it.equals(title, ignoreCase = true) }
            ?.let { return it }
        if (place.group != PlaceGroup.OTHER) {
            val group = groupTitle(place.group)
            if (!group.equals(title, ignoreCase = true)) return group
        }
        return null
    }

    fun location(place: MapPlace): String {
        if (place.amenity != null) return floor(place.floor.number)
        return buildList {
            if (place.name != null) place.roomNumberText?.let { add(room(it)) }
            add(floor(place.floor.number))
            if (place.roomNumber == null) place.wing?.let { add(resources.getString(R.string.navigator_wing, it)) }
        }.joinToString(SEPARATOR)
    }

    fun location(node: MapNode): String = buildList {
        add(floor(node.floor.number))
        when (val kind = node.kind) {
            is NodeKind.Room -> kind.wing?.let { add(resources.getString(R.string.navigator_wing, it)) }
            is NodeKind.Restroom -> kind.wing?.let { add(resources.getString(R.string.navigator_wing, it)) }
            else -> Unit
        }
    }.joinToString(SEPARATOR)

    fun rowDetail(place: MapPlace): String =
        listOfNotNull(subtitle(place), location(place)).joinToString(SEPARATOR)

    fun listDetail(place: MapPlace, directory: PlaceDirectory): String {
        val parts = mutableListOf<String>()
        subtitle(place)?.let(parts::add)
        if (place.name != null) place.roomNumberText?.let(parts::add)
        if (parts.isEmpty()) {
            place.wing?.let { parts += resources.getString(R.string.navigator_wing, it) }
            directory.landmark(place)?.roomNumberText?.let {
                parts += resources.getString(R.string.navigator_near_room, it)
            }
        }
        return parts.joinToString(SEPARATOR)
    }

    fun endpointTitle(endpoint: NavigatorEndpoint, directory: PlaceDirectory): String =
        directory.place(endpoint.node.id)?.let(::title) ?: title(endpoint.node)

    fun endpointDetail(endpoint: NavigatorEndpoint, directory: PlaceDirectory): String {
        val location = directory.place(endpoint.node.id)?.let(::location) ?: location(endpoint.node)
        return when (endpoint.source) {
            EndpointSource.DEFAULT_ENTRANCE -> resources.getString(R.string.navigator_endpoint_default, location)
            EndpointSource.CURRENT_LESSON -> resources.getString(R.string.navigator_endpoint_lesson, location)
            EndpointSource.PLACE, EndpointSource.PICKED_ON_MAP -> location
        }
    }

    fun groupTitle(group: PlaceGroup): String = resources.getString(group.titleRes)

    fun shortcutTitle(shortcut: NavigatorShortcut): String = when (shortcut) {
        is NavigatorShortcut.Group -> resources.getString(shortcut.group.pluralTitleRes)
        NavigatorShortcut.Elevators -> resources.getString(R.string.navigator_shortcut_elevators)
        is NavigatorShortcut.AmenityType -> shortcut.kind.pluralTitle
    }

    fun statusTitle(status: AmenityStatus): String? = when (status) {
        AmenityStatus.OK -> null
        AmenityStatus.OUT_OF_ORDER -> resources.getString(R.string.navigator_status_out_of_order)
        AmenityStatus.CLOSED -> resources.getString(R.string.navigator_status_closed)
    }

    fun instruction(segment: RouteSegment, directory: PlaceDirectory): String {
        val target = when (val exit = segment.exit) {
            is RouteSegmentExit.Stairs -> resources.getString(
                if (exit.to.number > segment.floor.number) {
                    R.string.navigator_target_stairs_up
                } else {
                    R.string.navigator_target_stairs_down
                },
                exit.to.number,
            )
            is RouteSegmentExit.Elevator -> {
                val up = exit.to.number > segment.floor.number
                val number = shaftNumber(exit.shaft)
                if (number != null) {
                    resources.getString(
                        if (up) R.string.navigator_target_elevator_up else R.string.navigator_target_elevator_down,
                        number,
                        exit.to.number,
                    )
                } else {
                    resources.getString(
                        if (up) {
                            R.string.navigator_target_elevator_plain_up
                        } else {
                            R.string.navigator_target_elevator_plain_down
                        },
                        exit.to.number,
                    )
                }
            }
            RouteSegmentExit.Arrival -> {
                val last = segment.nodes.lastOrNull()
                val name = last?.let { node -> directory.place(node.id)?.let(::title) ?: title(node) }.orEmpty()
                resources.getString(R.string.navigator_target_arrival, name)
            }
        }
        return resources.getString(
            if (segment.goesOutdoors) R.string.navigator_step_walk_courtyard else R.string.navigator_step_walk,
            target,
        )
    }

    fun stepDistance(segment: RouteSegment): String? {
        if (segment.length <= MINIMUM_STEP_LENGTH) return null
        return resources.getString(
            R.string.navigator_step_distance,
            org.bonchhub.community.feature.navigator.domain.MapMetrics.displayMeters(segment.length),
        )
    }

    fun failure(failure: RoutingFailure): String = when (failure) {
        RoutingFailure.SameNode -> resources.getString(R.string.navigator_route_failed_same)
        is RoutingFailure.UnknownEndpoint -> resources.getString(R.string.navigator_route_failed_unknown)
        is RoutingFailure.Unreachable -> {
            val limits = buildList {
                when (failure.options.mode) {
                    RouteOptions.Mode.OPTIMAL -> Unit
                    RouteOptions.Mode.STAIRS -> add(resources.getString(R.string.navigator_limit_stairs))
                    RouteOptions.Mode.ELEVATOR -> add(resources.getString(R.string.navigator_limit_elevator))
                }
                if (failure.options.avoidsOutdoor) add(resources.getString(R.string.navigator_limit_outdoor))
            }
            when (limits.size) {
                0 -> resources.getString(R.string.navigator_route_failed_unreachable)
                1 -> resources.getString(R.string.navigator_route_failed_unreachable_limited, limits[0])
                else -> resources.getString(
                    R.string.navigator_route_failed_unreachable_limited,
                    resources.getString(R.string.navigator_limit_join, limits[0], limits[1]),
                )
            }
        }
    }

    fun shareText(place: MapPlace, buildingTitle: String): String =
        resources.getString(R.string.navigator_share_text, title(place), location(place), buildingTitle)

    fun floor(number: Int): String = resources.getString(R.string.navigator_floor, number)

    private fun room(number: String): String = resources.getString(R.string.navigator_place_room, number)

    private companion object {
        const val SEPARATOR = " · "

        const val MINIMUM_STEP_LENGTH = 20f

        val GENERIC_CATEGORY_TITLES = setOf("Помещение", "Лестница / Лифт", "Туалет")
    }
}

@Composable
fun rememberPlaceNaming(): PlaceNaming {
    val resources = LocalResources.current
    return remember(resources) { PlaceNaming(resources) }
}

private val RestroomKind.titleRes: Int
    get() = when (this) {
        RestroomKind.ANY -> R.string.navigator_place_restroom
        RestroomKind.MAN -> R.string.navigator_place_restroom_man
        RestroomKind.WOMAN -> R.string.navigator_place_restroom_woman
        RestroomKind.INV -> R.string.navigator_place_restroom_inv
    }

private val PlaceGroup.titleRes: Int
    get() = when (this) {
        PlaceGroup.FOOD -> R.string.navigator_group_food
        PlaceGroup.RESTROOM -> R.string.navigator_group_restroom
        PlaceGroup.COWORKING -> R.string.navigator_group_coworking
        PlaceGroup.LIBRARY -> R.string.navigator_group_library
        PlaceGroup.CLASSROOM -> R.string.navigator_group_classroom
        PlaceGroup.TRANSIT -> R.string.navigator_group_transit
        PlaceGroup.SPORT -> R.string.navigator_group_sport
        PlaceGroup.STUDENT -> R.string.navigator_group_student
        PlaceGroup.STUDENT_OFFICE -> R.string.navigator_group_student_office
        PlaceGroup.LAB -> R.string.navigator_group_lab
        PlaceGroup.MUSEUM -> R.string.navigator_group_museum
        PlaceGroup.DEPARTMENT -> R.string.navigator_group_department
        PlaceGroup.DEANERY -> R.string.navigator_group_deanery
        PlaceGroup.ADMINISTRATION -> R.string.navigator_group_administration
        PlaceGroup.ENTRANCE -> R.string.navigator_group_entrance
        PlaceGroup.OTHER -> R.string.navigator_group_other
    }

private val PlaceGroup.pluralTitleRes: Int
    get() = when (this) {
        PlaceGroup.FOOD -> R.string.navigator_groups_food
        PlaceGroup.RESTROOM -> R.string.navigator_groups_restroom
        PlaceGroup.COWORKING -> R.string.navigator_groups_coworking
        PlaceGroup.LIBRARY -> R.string.navigator_groups_library
        PlaceGroup.CLASSROOM -> R.string.navigator_groups_classroom
        PlaceGroup.TRANSIT -> R.string.navigator_groups_transit
        PlaceGroup.SPORT -> R.string.navigator_groups_sport
        PlaceGroup.STUDENT -> R.string.navigator_groups_student
        PlaceGroup.STUDENT_OFFICE -> R.string.navigator_groups_student_office
        PlaceGroup.LAB -> R.string.navigator_groups_lab
        PlaceGroup.MUSEUM -> R.string.navigator_groups_museum
        PlaceGroup.DEPARTMENT -> R.string.navigator_groups_department
        PlaceGroup.DEANERY -> R.string.navigator_groups_deanery
        PlaceGroup.ADMINISTRATION -> R.string.navigator_groups_administration
        PlaceGroup.ENTRANCE -> R.string.navigator_groups_entrance
        PlaceGroup.OTHER -> R.string.navigator_groups_other
    }
