package org.bonchhub.community.feature.onboarding.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class OnboardingGeometryTest {
    @Test
    fun `a value between pages is the two neighbours mixed by the fraction`() {
        val zooms = listOf(1f, 1.4f, 1f)
        assertEquals(1.2f, valueAt(0.5f, zooms), 1e-4f)
        assertEquals(1.4f, valueAt(1f, zooms), 1e-4f)
        assertEquals(1.1f, valueAt(1.75f, zooms), 1e-4f)
    }

    @Test
    fun `past either end a value holds the end's`() {
        val zooms = listOf(1f, 1.4f)
        assertEquals(1f, valueAt(-0.3f, zooms), 0f)
        assertEquals(1.4f, valueAt(1.3f, zooms), 0f)
    }

    @Test
    fun `inside the pages a drag moves them one to one`() {
        assertEquals(1.5f, draggedPosition(1f, 0.5f, lastIndex = 3), 1e-4f)
    }

    @Test
    fun `past the ends a drag meets resistance`() {
        assertEquals(-0.03f, draggedPosition(0f, -0.1f, lastIndex = 3), 1e-4f)
        assertEquals(3.03f, draggedPosition(3f, 0.1f, lastIndex = 3), 1e-4f)
    }

    @Test
    fun `a slow release settles on the nearest page`() {
        assertEquals(2, settledPage(1.6f, startPage = 1, velocityPagesPerSecond = 0f, lastIndex = 4))
        assertEquals(1, settledPage(1.4f, startPage = 1, velocityPagesPerSecond = 0f, lastIndex = 4))
    }

    @Test
    fun `a fling goes to the neighbour in its direction however short the drag`() {
        assertEquals(2, settledPage(1.1f, startPage = 1, velocityPagesPerSecond = 2f, lastIndex = 4))
        assertEquals(0, settledPage(0.9f, startPage = 1, velocityPagesPerSecond = -2f, lastIndex = 4))
    }

    @Test
    fun `never more than a page from where the drag began, never off the ends`() {
        assertEquals(2, settledPage(2.9f, startPage = 1, velocityPagesPerSecond = 3f, lastIndex = 4))
        assertEquals(4, settledPage(4.2f, startPage = 4, velocityPagesPerSecond = 3f, lastIndex = 4))
        assertEquals(0, settledPage(-0.2f, startPage = 0, velocityPagesPerSecond = -3f, lastIndex = 4))
    }

    @Test
    fun `a caption is whole on its page and gone two thirds of the way to the next`() {
        assertEquals(1f, captionVisibility(2, 2f), 0f)
        assertEquals(0.25f, captionVisibility(2, 2.5f), 1e-4f)
        assertEquals(0f, captionVisibility(2, 2.7f), 0f)
    }
}
