package org.bonchhub.community.feature.navigator.data

import org.bonchhub.community.feature.navigator.data.NavigatorHistoryStore.Companion.RECENT_PLACE_LIMIT
import org.bonchhub.community.feature.navigator.data.NavigatorHistoryStore.Companion.decode
import org.bonchhub.community.feature.navigator.data.NavigatorHistoryStore.Companion.encode
import org.bonchhub.community.feature.navigator.data.NavigatorHistoryStore.Companion.recentPlacesAfter
import org.bonchhub.community.feature.navigator.domain.MapNodeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigatorHistoryTest {
    private fun ids(vararg values: String) = values.map(::MapNodeId)

    @Test
    fun `the place just chosen is first`() {
        val updated = recentPlacesAfter(ids("a", "b"), MapNodeId("c"))

        assertEquals(ids("c", "a", "b"), updated)
    }

    @Test
    fun `choosing a place again moves it rather than repeating it`() {
        val updated = recentPlacesAfter(ids("a", "b", "c"), MapNodeId("c"))

        assertEquals(ids("c", "a", "b"), updated)
    }

    @Test
    fun `the oldest falls off the end once the list is full`() {
        val full = (1..RECENT_PLACE_LIMIT).map { MapNodeId("room-$it") }

        val updated = recentPlacesAfter(full, MapNodeId("new"))

        assertEquals(RECENT_PLACE_LIMIT, updated.size)
        assertEquals(MapNodeId("new"), updated.first())
        assertTrue(MapNodeId("room-$RECENT_PLACE_LIMIT") !in updated)
    }

    @Test
    fun `an empty stored value is no places rather than one nameless one`() {
        assertEquals(emptyList<MapNodeId>(), decode(""))
    }

    @Test
    fun `what is written is what is read back`() {
        val places = ids("1:el", "2:wc", "k1-401")

        assertEquals(places, decode(encode(places)))
    }
}
