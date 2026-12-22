package org.bonchhub.community.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalendarEventLinkTest {
    @Test
    fun `a timetable day is accepted as written`() {
        assertEquals(
            "bonchhub://schedule?date=2026-11-23",
            calendarEventLinkOf(" bonchhub://schedule?date=2026-11-23 "),
        )
    }

    @Test
    fun `anything but a day is refused`() {
        assertNull(calendarEventLinkOf(null))
        assertNull(calendarEventLinkOf("bonchhub://schedule"))
        assertNull(calendarEventLinkOf("bonchhub://schedule?date=завтра"))
        assertNull(calendarEventLinkOf("bonchhub://schedule/changes"))
        assertNull(calendarEventLinkOf("bonchhub://messages/chat/5"))
        assertNull(calendarEventLinkOf("https://example.com/schedule?date=2026-11-23"))
    }

    @Test
    fun `the profile reaches the calendar page`() {
        assertEquals(
            AppLink.InTab(AppLinkTab.PROFILE, listOf(ProfileCalendarDestination)),
            appLinkOf("bonchhub://profile/calendar"),
        )
    }
}
