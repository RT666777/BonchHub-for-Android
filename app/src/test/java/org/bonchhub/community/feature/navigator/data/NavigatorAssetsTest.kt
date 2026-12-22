package org.bonchhub.community.feature.navigator.data

import org.bonchhub.community.feature.navigator.domain.BuildingMap
import org.bonchhub.community.feature.navigator.domain.Campus
import org.bonchhub.community.feature.navigator.domain.MapMetrics
import org.bonchhub.community.feature.navigator.domain.MapNodeId
import org.bonchhub.community.feature.navigator.domain.MapPlace
import org.bonchhub.community.feature.navigator.domain.MapPoint
import org.bonchhub.community.feature.navigator.domain.MapSearchIndex
import org.bonchhub.community.feature.navigator.domain.NodeKind
import org.bonchhub.community.feature.navigator.domain.NavigatorShortcut
import org.bonchhub.community.feature.navigator.domain.PlaceDirectory
import org.bonchhub.community.feature.navigator.domain.PlaceGroup
import org.bonchhub.community.feature.navigator.domain.PlaceHours
import org.bonchhub.community.feature.navigator.domain.Floor
import org.bonchhub.community.feature.navigator.domain.Route
import org.bonchhub.community.feature.navigator.domain.RouteFinder
import org.bonchhub.community.feature.navigator.domain.RouteOptions
import org.bonchhub.community.feature.navigator.domain.RouteSegmentExit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDateTime

class NavigatorAssetsTest {
    private val map: BuildingMap = graph
    private val places: PlaceDirectory = directory
    private val finder = RouteFinder(map)
    private val search = MapSearchIndex(places)

    private fun place(id: String): MapPlace = checkNotNull(places.place(MapNodeId(id))) { "нет места $id" }

    private fun route(from: String, to: String, options: RouteOptions = RouteOptions()): Route? =
        finder.route(MapNodeId(from), MapNodeId(to), options).routeOrNull

    @Test
    fun `the metres per plan unit in the code are the asset's own`() {
        val stated = Json.parseToJsonElement(asset("b22_graph.json")).jsonObject["metersPerUnit"]!!.jsonPrimitive.float
        assertEquals(stated, MapMetrics.METERS_PER_UNIT, 1e-4f)
    }

    @Test
    fun `the building has an entrance and its whole catalogue of places`() {
        assertNotNull(map.entrance)
        assertTrue("${places.places.size} мест", places.places.size > 600)
        assertEquals(Floor.entries.toList(), map.floors)
    }

    @Test
    fun `every numbered room has an outline and a label`() {
        val rooms = places.places.filter { it.roomNumber != null }
        val missing = rooms.filter { it.outline == null || it.label == null }.map { it.id }
        assertTrue("$missing", missing.isEmpty())
    }

    @Test
    fun `from the entrance every place is reachable in every mode`() {
        for (mode in RouteOptions.Mode.entries) {
            for (avoidsOutdoor in listOf(false, true)) {
                val options = RouteOptions(mode, avoidsOutdoor)
                val missing = places.places
                    .filter { it.id != map.entranceId }
                    .filter { route(map.entranceId.value, it.id.value, options) == null }
                    .map { it.id.value }
                assertTrue("$options: ${missing.size} ${missing.take(6)}", missing.isEmpty())
            }
        }
    }

    @Test
    fun `a route keeps to its mode`() {
        val sample = places.places.filterIndexed { index, _ -> index % 37 == 0 }
        val violations = mutableSetOf<String>()
        sample.forEachIndexed { index, from ->
            val to = sample[(index * 7 + 3) % sample.size]
            if (from.id == to.id) return@forEachIndexed
            for (mode in RouteOptions.Mode.entries) {
                for (avoidsOutdoor in listOf(false, true)) {
                    val options = RouteOptions(mode, avoidsOutdoor)
                    val found = route(from.id.value, to.id.value, options) ?: continue
                    for (segment in found.segments) {
                        if (segment.exit is RouteSegmentExit.Elevator && mode == RouteOptions.Mode.STAIRS) violations += "лифт в режиме лестниц"
                        if (segment.exit is RouteSegmentExit.Stairs && mode == RouteOptions.Mode.ELEVATOR) violations += "лестница в режиме лифта"
                        if (avoidsOutdoor && segment.goesOutdoors) violations += "двор при «не через двор»"
                    }
                }
            }
        }
        assertTrue("$violations", violations.isEmpty())
    }

    @Test
    fun `a climb through several floors is one step, by lift`() {
        val byElevator = checkNotNull(route("k1-100", "k1-504", RouteOptions(RouteOptions.Mode.ELEVATOR)))
        assertEquals(byElevator.segments.map { it.floor }.toString(), 2, byElevator.segments.size)
        assertEquals(Floor.FIFTH, (byElevator.segments.first().exit as RouteSegmentExit.Elevator).to)
    }

    @Test
    fun `a climb through several floors is one step, by the stairs`() {
        val byStairs = checkNotNull(route("k1-100", "k1-504", RouteOptions(RouteOptions.Mode.STAIRS)))
        assertEquals(2, byStairs.segments.size)
        assertEquals(Floor.FIFTH, (byStairs.segments.first().exit as RouteSegmentExit.Stairs).to)
    }

    @Test
    fun `legs join in one vertical and each exit leads to the next leg's floor`() {
        val sample = places.places.filterIndexed { index, _ -> index % 37 == 0 }
        val broken = mutableListOf<String>()
        sample.forEachIndexed { index, from ->
            val to = sample[(index * 5 + 1) % sample.size]
            if (from.id == to.id) return@forEachIndexed
            val found = route(from.id.value, to.id.value) ?: return@forEachIndexed
            assertTrue(found.segments.none { it.nodes.isEmpty() })
            found.segments.zipWithNext { a, b ->
                val end = a.nodes.last().point
                val start = b.nodes.first().point
                if (end.distanceTo(start) > 40f) broken += "${from.id}→${to.id} ${a.floor}→${b.floor}"
                if (a.exit.targetFloor != b.floor) broken += "выход ведёт не на следующий этаж"
            }
        }
        assertTrue("${broken.take(4)}", broken.isEmpty())
    }

    @Test
    fun `minutes and metres are plausible`() {
        val sameFloor = checkNotNull(route("k1-100", "k1-117"))
        assertTrue("${sameFloor.minutes} мин", sameFloor.minutes in 1..5)
        assertEquals(1, sameFloor.segments.size)

        val far = checkNotNull(route(map.entranceId.value, "k2-604"))
        assertTrue("${far.minutes} мин, ${far.walkingMeters} м", far.minutes in 2..15)
    }

    private fun firstPlace(query: String): String? = search.search(query).places.firstOrNull()?.place?.id?.value

    @Test
    fun `a room is found by its number and wing in every spelling`() {
        assertEquals("k1-401", firstPlace("401/1"))
        assertEquals("k2-401", firstPlace("ауд 401/2"))
        assertEquals("k2-401", firstPlace("Ауд. 401/2"))
    }

    @Test
    fun `a question finds the places that answer it`() {
        val food = search.search("поесть").places
        assertTrue(food.isNotEmpty() && food.all { it.place.group == PlaceGroup.FOOD })
        assertTrue(search.search("туалет").places.any { it.place.node.kind is NodeKind.Restroom })
        assertNotNull(firstPlace("коворкинг"))
    }

    @Test
    fun `an alias finds its place`() {
        assertEquals("k1-102", firstPlace("медпункт"))
    }

    @Test
    fun `every word of the query has to start a word of the place`() {
        val hits = search.search("деканат иксс").places.take(3)
        assertEquals(hits.map { it.place.id }.toString(), PlaceGroup.DEANERY, hits.firstOrNull()?.place?.group)
        assertTrue(search.search("столовая ёлка").isEmpty)
    }

    @Test
    fun `a member of staff is found by name`() {
        assertEquals("k1-117", search.search("пак виктор").people.firstOrNull()?.place?.id?.value)
    }

    @Test
    fun `a touch in the middle of a room selects it, on its own floor only`() {
        val council = place("k1-119")
        assertEquals(council.id, places.hitTest(council.center, Floor.FIRST, tolerance = 10f)?.id)
        assertTrue(places.hitTest(council.center, Floor.SECOND, tolerance = 10f)?.id != council.id)
        assertNull(places.hitTest(MapPoint(5f, 5f), Floor.FIRST, tolerance = 10f))
    }

    @Test
    fun `a touch beside a lift selects the lift`() {
        val elevator = places.places.first { it.node.kind is NodeKind.Elevator }
        val near = MapPoint(elevator.anchor.x + 3f, elevator.anchor.y + 3f)
        val hit = places.hitTest(near, elevator.floor, tolerance = 12f)
        assertTrue("$hit", hit?.id == elevator.id || hit?.outline != null)
    }

    @Test
    fun `the medical office's hours say open, closed, and when it opens`() {
        val hours = place("k1-102").info.hours
        assertEquals(PlaceHours.Status.Open(until = 15 * 60), hours.status(LocalDateTime.of(2026, 9, 14, 12, 0)))
        assertEquals(PlaceHours.Status.Closed(opensAt = null), hours.status(LocalDateTime.of(2026, 9, 13, 12, 0)))
        assertEquals(PlaceHours.Status.Closed(opensAt = 10 * 60), hours.status(LocalDateTime.of(2026, 9, 14, 8, 0)))
    }

    @Test
    fun `hours without days never claim open or closed`() {
        val unspecified = places.places.first { place ->
            !place.info.hours.isEmpty && place.info.hours.opening.any { it.weekdays == null }
        }
        assertNull(unspecified.info.hours.status(LocalDateTime.of(2026, 9, 13, 12, 0)))
    }

    @Test
    fun `the nearest restroom is found along the corridors`() {
        val (node, cost) = checkNotNull(finder.nearest(MapNodeId("k1-100")) { it.kind is NodeKind.Restroom })
        assertTrue("${MapMetrics.displayMeters(cost)} м", MapMetrics.displayMeters(cost) < 150)
        assertEquals(Floor.FIRST, node.floor)
    }

    @Test
    fun `the popular selection holds only places with a name`() {
        assertTrue(places.popular.isNotEmpty())
        assertTrue(places.popular.all { it.name != null })
    }

    @Test
    fun `a named room keeps its number where the plan writes it`() {
        assertEquals("119/1", place("k1-119").roomNumberText)
        assertEquals("401/1", place("k1-401").roomNumberText)
    }

    private val college = collegeGraph
    private val collegePlaces = collegeDirectory
    private val collegeFinder = RouteFinder(collegeGraph)

    @Test
    fun `each asset knows its own building`() {
        assertEquals(Campus.BOLSHEVIKOV, map.campus)
        assertEquals(Campus.MOIKA, college.campus)
        assertTrue(map.hasElevators && map.hasOutdoorPaths)
    }

    @Test
    fun `the college has five floors and an entrance`() {
        assertEquals(
            listOf(Floor.FIRST, Floor.SECOND, Floor.THIRD, Floor.FOURTH, Floor.FIFTH),
            college.floors,
        )
        assertNotNull(college.entrance)
    }

    @Test
    fun `the college has neither lifts nor a courtyard`() {
        assertFalse(college.hasElevators)
        assertFalse(college.hasOutdoorPaths)
    }

    @Test
    fun `the two buildings hold no place in common`() {
        assertTrue(collegePlaces.places.map { it.id }.intersect(places.places.mapTo(HashSet()) { it.id }).isEmpty())
    }

    @Test
    fun `the college's catalogue is more than two hundred and fifty rooms`() {
        val rooms = collegePlaces.places.count { it.roomNumber != null }
        assertTrue("$rooms аудиторий", rooms > 250)
    }

    @Test
    fun `every numbered room of the college has an outline`() {
        val rooms = collegePlaces.places.filter { it.roomNumber != null }
        val unlabelled = rooms.filter { it.label == null }.map { it.id.value }
        val noOutline = rooms.filter { it.outline == null }.map { it.id.value }
        assertEquals(listOf("kt-446"), unlabelled)
        assertTrue("$noOutline", noOutline.isEmpty())
    }

    @Test
    fun `a college room has no wing`() {
        val withWing = collegePlaces.places
            .filter { it.roomNumber != null }
            .filter { (it.node.kind as NodeKind.Room).wing != null }
            .map { it.id.value }
        assertTrue("$withWing", withWing.isEmpty())
    }

    @Test
    fun `from the college's entrance every place is reachable by the stairs`() {
        val missing = collegePlaces.places
            .filter { it.id != college.entranceId }
            .filter { collegeFinder.route(college.entranceId, it.id, RouteOptions()).routeOrNull == null }
            .map { it.id.value }
        assertTrue("${missing.size} ${missing.take(6)}", missing.isEmpty())
    }

    @Test
    fun `a college room is numbered without a wing and found by that number`() {
        val room = collegePlaces.place(MapNodeId("kt-413a"))
        assertEquals("413а", room?.roomNumberText)
        val hit = MapSearchIndex(collegePlaces).search("413а").places.firstOrNull()?.place?.id?.value
        assertEquals("kt-413a", hit)
    }

    @Test
    fun `the college offers no tile for what it does not have`() {
        val tiles = NavigatorShortcut.of(collegePlaces)
        assertTrue("$tiles", NavigatorShortcut.Group(PlaceGroup.FOOD) !in tiles)
        assertTrue("$tiles", NavigatorShortcut.Elevators !in tiles)
        assertTrue("$tiles", NavigatorShortcut.Group(PlaceGroup.DEANERY) in tiles)
        assertTrue(NavigatorShortcut.Elevators in NavigatorShortcut.of(places))
    }

    companion object {
        private fun asset(name: String): String = File("src/main/assets/navigator/$name").readText()

        val graph: BuildingMap by lazy { BuildingMapLoader.parse(asset("b22_graph.json"), Campus.BOLSHEVIKOV) }
        val directory: PlaceDirectory by lazy { PlaceDirectoryLoader.parse(asset("b22_places.json"), graph) }

        val collegeGraph: BuildingMap by lazy { BuildingMapLoader.parse(asset("m61_graph.json"), Campus.MOIKA) }
        val collegeDirectory: PlaceDirectory by lazy { PlaceDirectoryLoader.parse(asset("m61_places.json"), collegeGraph) }
    }
}
