package org.bonchhub.community.feature.navigator.data

import org.bonchhub.community.feature.navigator.domain.Amenity
import org.bonchhub.community.feature.navigator.domain.AmenityStatus
import org.bonchhub.community.feature.navigator.domain.CampusContent
import org.bonchhub.community.feature.navigator.domain.CampusContentComposer
import org.bonchhub.community.feature.navigator.domain.Floor
import org.bonchhub.community.feature.navigator.domain.MapNodeId
import org.bonchhub.community.feature.navigator.domain.NavigatorShortcut
import org.bonchhub.community.feature.navigator.domain.PlaceGroup
import org.bonchhub.community.feature.navigator.domain.RouteFinder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigatorOverlayTest {
    private val map = NavigatorAssetsTest.graph
    private val places = NavigatorAssetsTest.directory
    private val corridor = checkNotNull(map.node(MapNodeId("4:1")))

    private fun document(
        version: Int = 1,
        revision: Int = 7,
        points: List<String>,
        places: List<String> = emptyList(),
        kinds: String = DEFAULT_KINDS,
    ) = """
        {"version":$version,"campus":"b22","revision":$revision,"updatedAt":1758300000,
         "kinds":[$kinds],"points":[${points.joinToString(",")}],"places":[${places.joinToString(",")}]}
    """.trimIndent()

    private val cooler = """{"id":1,"kind":"cooler","floor":4,"x":${corridor.point.x + 18},"y":${corridor.point.y + 6}}"""

    private fun compose(raw: String): CampusContent =
        CampusContentComposer.compose(map, places, NavigatorOverlayWire.parse(raw))

    @Test
    fun `a point from the server becomes a place on its floor`() {
        val content = compose(document(points = listOf(cooler)))
        val place = checkNotNull(content.places.place(Amenity.nodeIdOf(1)))

        assertEquals(places.places.size + 1, content.places.places.size)
        assertEquals(Floor.FOURTH, place.floor)
        assertEquals("Кулер", place.amenity?.kind?.title)
        assertEquals(7L, content.overlayRevision)
    }

    @Test
    fun `a route is built to the point, and exactly one node is added to the graph`() {
        val content = compose(document(points = listOf(cooler)))
        assertEquals(map.nodes.size + 1, content.map.nodes.size)
        val route = RouteFinder(content.map).route(map.entranceId, Amenity.nodeIdOf(1)).routeOrNull
        assertNotNull(route)
    }

    @Test
    fun `existing nodes keep their indices`() {
        val content = compose(document(points = listOf(cooler)))
        for (index in map.nodes.indices step 97) {
            assertEquals(map.nodes[index].id, content.map.nodes[index].id)
        }
    }

    @Test
    fun `an anchor hint naming a node this build lacks does not lose the point`() {
        val hinted = """{"id":1,"kind":"cooler","floor":4,"x":${corridor.point.x + 18},"y":${corridor.point.y + 6},"anchor":"9:999"}"""
        assertNotNull(compose(document(points = listOf(hinted))).places.place(Amenity.nodeIdOf(1)))
    }

    @Test
    fun `a point that does not fit the assets is skipped`() {
        val points = listOf(
            """{"id":2,"kind":"cooler","floor":4,"x":5,"y":5}""",
            """{"id":3,"kind":"cooler","floor":4,"x":99999,"y":10}""",
            """{"id":4,"kind":"cooler","floor":12,"x":${corridor.point.x},"y":${corridor.point.y}}""",
            """{"id":5,"kind":"teleport","floor":4,"x":${corridor.point.x},"y":${corridor.point.y}}""",
        )
        val content = compose(document(points = points))
        assertEquals(places.places.size, content.places.places.size)
        assertEquals(map.nodes.size, content.map.nodes.size)
    }

    @Test
    fun `a point is found by its type's title and words, and joins its group`() {
        val vending = """{"id":6,"kind":"vending_food","floor":4,"x":${corridor.point.x + 10},"y":${corridor.point.y}}"""
        val content = compose(document(points = listOf(cooler, vending)))
        assertEquals("point:1", content.searchIndex.search("кулер").places.first().place.id.value)
        assertTrue(content.searchIndex.search("попить").places.any { it.place.id.value == "point:1" })
        val food = content.places.place(Amenity.nodeIdOf(6))
        assertEquals(PlaceGroup.FOOD, food?.group)
        assertTrue(NavigatorShortcut.Group(PlaceGroup.FOOD).matches(food!!))
    }

    @Test
    fun `only a type with a point in the building becomes a tile`() {
        val content = compose(document(points = listOf(cooler)))
        val tiles = NavigatorShortcut.of(content.places).filterIsInstance<NavigatorShortcut.AmenityType>()
        assertEquals(listOf("cooler"), tiles.map { it.kind.key })
    }

    @Test
    fun `out of order is read, and an unknown status reads as working`() {
        val broken = """{"id":1,"kind":"cooler","floor":4,"x":${corridor.point.x + 18},"y":${corridor.point.y},"status":"outOfOrder","statusNote":"нет стаканчиков"}"""
        val strange = """{"id":2,"kind":"cooler","floor":4,"x":${corridor.point.x + 20},"y":${corridor.point.y},"status":"sleeping"}"""
        val content = compose(document(points = listOf(broken, strange)))
        assertEquals(AmenityStatus.OUT_OF_ORDER, content.places.place(Amenity.nodeIdOf(1))?.amenity?.status)
        assertEquals("нет стаканчиков", content.places.place(Amenity.nodeIdOf(1))?.amenity?.statusNote)
        assertEquals(AmenityStatus.OK, content.places.place(Amenity.nodeIdOf(2))?.amenity?.status)
    }

    @Test
    fun `a change to a room renames it, regroups it and is searchable, without touching its geometry`() {
        val before = checkNotNull(places.place(MapNodeId("k1-401")))
        val change = """{"id":"k1-401","name":"Деканат ИКСС","group":"deanery","description":"Переехал из 403","aliases":["деканат иксс"],"contacts":{"phone":"+7 812 000-00-00"}}"""
        val content = compose(document(points = emptyList(), places = listOf(change)))
        val after = checkNotNull(content.places.place(MapNodeId("k1-401")))

        assertEquals("Деканат ИКСС", after.name)
        assertEquals(PlaceGroup.DEANERY, after.group)
        assertEquals("Переехал из 403", after.info.description)
        assertEquals("+7 812 000-00-00", after.info.contacts.phone)
        assertEquals(before.label, after.label)
        assertEquals(before.outline?.bounds, after.outline?.bounds)
        assertTrue(content.searchIndex.search("деканат иксс").places.any { it.place.id.value == "k1-401" })
    }

    @Test
    fun `an empty string removes what the asset had, and hidden removes the room`() {
        val named = places.places.first { it.name != null && it.info.description != null }
        val clearing = """{"id":"${named.id.value}","name":"","description":""}"""
        val hiding = """{"id":"k1-401","hidden":true}"""
        val content = compose(document(points = emptyList(), places = listOf(clearing, hiding)))

        val cleared = checkNotNull(content.places.place(named.id))
        assertNull(cleared.name)
        assertNull(cleared.info.description)
        assertNull(content.places.place(MapNodeId("k1-401")))
        assertTrue(content.searchIndex.search("401/1").places.none { it.place.id.value == "k1-401" })
    }

    @Test
    fun `a change to a room this build does not have is ignored`() {
        val content = compose(document(points = emptyList(), places = listOf("""{"id":"k9-999","name":"Нет такой"}""")))
        assertEquals(places.places.size, content.places.places.size)
    }

    @Test
    fun `a document of an unknown version is not read at all`() {
        assertThrows(UnsupportedOverlayException::class.java) {
            NavigatorOverlayWire.parse(document(version = 2, points = listOf(cooler)))
        }
    }

    @Test
    fun `a touch right on a point selects it even inside a room's outline`() {
        val room = checkNotNull(places.place(MapNodeId("k1-401")))
        val inside = room.center
        val point = """{"id":9,"kind":"cooler","floor":${room.floor.number},"x":${inside.x},"y":${inside.y}}"""
        val content = compose(document(points = listOf(point)))
        if (content.places.place(Amenity.nodeIdOf(9)) == null) return
        assertEquals("point:9", content.places.hitTest(inside, room.floor, tolerance = 20f)?.id?.value)
        val aside = org.bonchhub.community.feature.navigator.domain.MapPoint(inside.x + 15f, inside.y)
        assertEquals("k1-401", content.places.hitTest(aside, room.floor, tolerance = 20f)?.id?.value)
    }

    private companion object {
        const val DEFAULT_KINDS = """
            {"key":"cooler","title":"Кулер","pluralTitle":"Кулеры","symbol":"drop.fill","color":"#2E9BD6",
             "keywords":["вода","попить"],"featured":true,"sort":10},
            {"key":"vending_food","title":"Вендинг с едой","pluralTitle":"Автоматы с едой",
             "symbol":"takeoutbag.and.cup.and.straw.fill","color":"#E08A2E","group":"food",
             "keywords":["автомат","снеки"],"featured":true,"sort":20}
        """
    }
}
