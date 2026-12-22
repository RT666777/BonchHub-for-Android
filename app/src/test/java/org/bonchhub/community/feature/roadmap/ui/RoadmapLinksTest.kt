package org.bonchhub.community.feature.roadmap.ui

import org.bonchhub.community.R
import org.bonchhub.community.feature.roadmap.data.RoadmapDocumentDto
import org.bonchhub.community.feature.roadmap.domain.BundledRoadmap
import org.bonchhub.community.navigation.AppLink
import org.bonchhub.community.navigation.AppLinkTab
import org.bonchhub.community.navigation.TasksDestination
import org.bonchhub.community.testing.wireFixture
import org.bonchhub.community.testing.wireJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoadmapLinksTest {
    @Test
    fun `a screen this build has is opened in the app`() {
        assertEquals(
            RoadmapLinkTarget.InApp(AppLink.InTab(AppLinkTab.MENU, listOf(TasksDestination))),
            roadmapLinkTarget("bonchhub://menu/tasks"),
        )
    }

    @Test
    fun `a screen only iOS has leaves the item plain instead of landing on the menu`() {
        assertNull(roadmapLinkTarget("bonchhub://menu/nowhere"))
    }

    @Test
    fun `every screen the built-in roadmap links to but Wi-Fi is one this build opens`() {
        val links = BundledRoadmap.milestones.flatMap { it.items }.mapNotNull { it.link }
        links.filterNot { it == "bonchhub://menu/nowhere" }.forEach { link ->
            assertEquals(link, true, roadmapLinkTarget(link) is RoadmapLinkTarget.InApp)
        }
    }

    @Test
    fun `only https leaves the app`() {
        assertEquals(RoadmapLinkTarget.Web("https://sut.ru"), roadmapLinkTarget(" https://sut.ru "))
        assertNull(roadmapLinkTarget("http://sut.ru"))
        assertNull(roadmapLinkTarget("https://"))
        assertNull(roadmapLinkTarget("javascript:alert(1)"))
        assertNull(roadmapLinkTarget(""))
        assertNull(roadmapLinkTarget(null))
    }

    @Test
    fun `every glyph the roadmaps name has a symbol of its own`() {
        val captured = wireJson.decodeFromString(RoadmapDocumentDto.serializer(), wireFixture("roadmap.json"))
        val symbols = BundledRoadmap.milestones.flatMap { it.items }.map { it.symbol } +
            captured.milestones.flatMap { it.items }.map { it.symbol }

        symbols.distinct().forEach { symbol ->
            assertNotEquals(symbol, R.drawable.ic_auto_awesome, roadmapGlyph(symbol))
        }
    }

    @Test
    fun `a name never heard of draws sparkles rather than nothing`() {
        assertEquals(R.drawable.ic_auto_awesome, roadmapGlyph("hare.fill"))
        assertEquals(R.drawable.ic_auto_awesome, roadmapGlyph(""))
    }
}
