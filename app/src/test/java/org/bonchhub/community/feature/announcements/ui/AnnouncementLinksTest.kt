package org.bonchhub.community.feature.announcements.ui

import org.bonchhub.community.navigation.AppLink
import org.bonchhub.community.navigation.AppLinkTab
import org.bonchhub.community.navigation.ScheduleChangesDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnnouncementLinksTest {
    @Test
    fun `a screen this build has is opened in the app`() {
        assertEquals(
            AnnouncementLinkTarget.InApp(AppLink.InTab(AppLinkTab.SCHEDULE, listOf(ScheduleChangesDestination))),
            announcementLinkTarget(" bonchhub://schedule/changes "),
        )
    }

    @Test
    fun `a screen of ours this build lacks leads nowhere rather than to the browser or the tab`() {
        assertNull(announcementLinkTarget("bonchhub://menu/nowhere"))
        assertNull(announcementLinkTarget("BonchHub://menu/nowhere"))
    }

    @Test
    fun `any other address with a scheme goes outside`() {
        assertEquals(AnnouncementLinkTarget.Web("https://www.sut.ru/news"), announcementLinkTarget("https://www.sut.ru/news"))
        assertEquals(AnnouncementLinkTarget.Web("tg://resolve?domain=bonch"), announcementLinkTarget("tg://resolve?domain=bonch"))
    }

    @Test
    fun `nothing, blanks and a bare word lead nowhere`() {
        assertNull(announcementLinkTarget(null))
        assertNull(announcementLinkTarget("  "))
        assertNull(announcementLinkTarget("sut.ru"))
        assertNull(announcementLinkTarget("not a url at all"))
    }

    @Test
    fun `the button names the site without its www`() {
        assertEquals("sut.ru", AnnouncementLinkTarget.Web("https://www.sut.ru/news").host)
        assertEquals("t.me", AnnouncementLinkTarget.Web("https://t.me/bonch").host)
    }
}
