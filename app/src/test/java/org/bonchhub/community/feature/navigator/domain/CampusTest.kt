package org.bonchhub.community.feature.navigator.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CampusTest {
    @Test
    fun `a stored key comes back as its building`() {
        assertEquals(Campus.BOLSHEVIKOV, Campus.of("b22"))
        assertEquals(Campus.MOIKA, Campus.of("m61"))
    }

    @Test
    fun `a key this build does not know is no building rather than a guessed one`() {
        assertNull(Campus.of("x"))
        assertNull(Campus.of(null))
    }

    @Test
    fun `the server's overlay belongs to the university alone`() {
        assertTrue(Campus.BOLSHEVIKOV.hasServerOverlay)
        assertFalse(Campus.MOIKA.hasServerOverlay)
    }

    @Test
    fun `each building names its own assets`() {
        assertEquals("navigator/b22_graph.json", Campus.BOLSHEVIKOV.graphAsset)
        assertEquals("navigator/m61_places.json", Campus.MOIKA.placesAsset)
        assertEquals("navigator/m61_floor_3_plan.json", Campus.MOIKA.planAsset(Floor.THIRD))
    }
}
