package org.bonchhub.community.feature.navigator.domain

import org.bonchhub.community.feature.navigator.ui.components.dialUri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceOutlineTest {
    private val room = checkNotNull(
        PlaceOutline.parse(
            "M1175 176H1120C1117.79 176 1116 177.791 1116 180V226C1116 228.209 1117.79 230 1120 230H1175" +
                "C1177.21 230 1179 228.209 1179 226V180C1179 177.791 1177.21 176 1175 176Z",
        ),
    )

    @Test
    fun `the bounds are the rectangle's`() {
        assertEquals(MapRect(1116f, 176f, 1179f, 230f), room.bounds)
    }

    @Test
    fun `a point inside is inside, and a rounded corner is not`() {
        assertTrue(room.contains(MapPoint(1147f, 203f)))
        assertFalse(room.contains(MapPoint(1116.3f, 176.3f)))
        assertFalse(room.contains(MapPoint(1200f, 203f)))
    }

    @Test
    fun `relative commands and implicit line-tos read the same shape`() {
        val relative = checkNotNull(PlaceOutline.parse("m10 10 h20 v20 h-20 z"))
        assertEquals(MapRect(10f, 10f, 30f, 30f), relative.bounds)
        assertTrue(relative.contains(MapPoint(20f, 20f)))
        val implicit = checkNotNull(PlaceOutline.parse("M0,0 10,0 10,10 0,10Z"))
        assertTrue(implicit.contains(MapPoint(5f, 5f)))
    }

    @Test
    fun `path data that encloses nothing is no outline`() {
        assertNull(PlaceOutline.parse("M0 0"))
        assertNull(PlaceOutline.parse(""))
        assertNull(PlaceOutline.parse("Z 12 12"))
    }

    @Test
    fun `an extension is dialled after a pause`() {
        assertEquals("tel:+78123263163,1001", dialUri("+7 (812) 326-31-63, доб. 1001"))
        assertEquals("tel:+78123051229,1278", dialUri("+7 (812) 305-12-29, доб. 12-78"))
        assertNull(dialUri("доб. 12"))
    }
}
