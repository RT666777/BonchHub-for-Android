package org.bonchhub.community.feature.roadmap.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RoadmapTimelineTest {
    @Test
    fun `nothing cached, or the server's revision 0, shows the copy built into the app`() {
        assertSame(BundledRoadmap, shownRoadmap(null))
        assertSame(BundledRoadmap, shownRoadmap(Roadmap(revision = 0, milestones = emptyList())))

        val server = Roadmap(revision = 3, milestones = listOf(milestone("v2", RoadmapStage.PLANNED)))
        assertSame(server, shownRoadmap(server))
    }

    @Test
    fun `only the newest release is open, the older ones fold into a line`() {
        val timeline = roadmapTimeline(BundledRoadmap)
        val byId = timeline.associateBy { it.milestone.id }

        assertTrue(byId.getValue("v1-8").isLatestRelease)
        assertFalse(byId.getValue("v1-8").isCollapsible)
        assertEquals(listOf("v1-7", "v1-6", "v1-5"), timeline.filter { it.isCollapsible }.map { it.milestone.id })
        assertFalse(byId.getValue("planned").isCollapsible)
        assertFalse(byId.getValue("v1-9").isCollapsible)
    }

    @Test
    fun `an old release with nothing in it is not offered as something to open`() {
        val timeline = roadmapTimeline(
            Roadmap(
                revision = 1,
                milestones = listOf(
                    milestone("v2", RoadmapStage.RELEASED, items = 1),
                    milestone("v1", RoadmapStage.RELEASED, items = 0),
                ),
            ),
        )

        assertFalse(timeline[1].isCollapsible)
        assertFalse(timeline[1].isLatestRelease)
    }

    @Test
    fun `the line is dashed on the road to the plans and solid after it`() {
        val timeline = roadmapTimeline(BundledRoadmap)

        assertNull("nothing arrives at the first dot", timeline[0].railAbove)
        assertEquals(RoadmapRail.DASHED, timeline[0].railBelow)
        assertEquals(RoadmapRail.DASHED, timeline[1].railAbove)
        assertEquals(RoadmapRail.SOLID, timeline[1].railBelow)
        assertEquals(RoadmapRail.SOLID, timeline[2].railAbove)
        assertTrue(timeline.last().isLast)
        assertEquals(1, timeline.count { it.isLast })
    }

    @Test
    fun `a road with no release has no current one`() {
        val timeline = roadmapTimeline(
            Roadmap(revision = 1, milestones = listOf(milestone("v1", RoadmapStage.IN_PROGRESS, items = 2))),
        )

        assertFalse(timeline.single().isLatestRelease)
    }

    @Test
    fun `the percentage is held to the bar whatever the document says`() {
        assertEquals(100, milestone("a", RoadmapStage.IN_PROGRESS).copy(progress = 140).progressPercent)
        assertEquals(0, milestone("a", RoadmapStage.IN_PROGRESS).copy(progress = -5).progressPercent)
        assertEquals(0, milestone("a", RoadmapStage.IN_PROGRESS).copy(progress = null).progressPercent)
    }

    @Test
    fun `stages and topics are read the way the server writes them`() {
        assertEquals(RoadmapStage.IN_PROGRESS, RoadmapStage.ofWire("in_progress"))
        assertEquals(RoadmapStage.RELEASED, RoadmapStage.ofWire("released"))
        assertEquals(RoadmapStage.PLANNED, RoadmapStage.ofWire(null))
        assertEquals(RoadmapTopic.NAVIGATOR, RoadmapTopic.ofWire("navigator"))
        assertEquals(RoadmapTopic.OTHER, RoadmapTopic.ofWire(null))
    }

    private fun milestone(id: String, stage: RoadmapStage, items: Int = 1) = RoadmapMilestone(
        id = id,
        title = id,
        stage = stage,
        items = List(items) { RoadmapItem("$id-$it", "star", RoadmapTopic.OTHER, "Пункт $it", "") },
    )
}
