package org.bonchhub.community.feature.feed.domain

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedFormatTest {
    private val now = Instant.parse("2026-10-30T12:00:00Z")

    private fun ago(seconds: Long) = feedRelativeTime(now.minusSeconds(seconds), now)

    @Test
    fun `under a minute is now`() {
        assertEquals(FeedRelativeTime.Now, ago(0))
        assertEquals(FeedRelativeTime.Now, ago(59))
    }

    @Test
    fun `minutes run to the hour`() {
        assertEquals(FeedRelativeTime.Minutes(1), ago(60))
        assertEquals(FeedRelativeTime.Minutes(59), ago(3_599))
    }

    @Test
    fun `hours run to the day`() {
        assertEquals(FeedRelativeTime.Hours(1), ago(3_600))
        assertEquals(FeedRelativeTime.Hours(23), ago(86_399))
    }

    @Test
    fun `days are whole days`() {
        assertEquals(FeedRelativeTime.Days(1), ago(86_400))
        assertEquals(FeedRelativeTime.Days(2), ago(86_400L * 2 + 3_000))
    }

    @Test
    fun `a time in the future reads as now`() {
        assertEquals(FeedRelativeTime.Now, feedRelativeTime(now.plusSeconds(120), now))
    }

    @Test
    fun `below a thousand a count is exact`() {
        assertEquals(FeedCount.Exact(0), feedCount(0))
        assertEquals(FeedCount.Exact(999), feedCount(999))
    }

    @Test
    fun `from a thousand it is thousands with a decimal comma only when the digit is not zero`() {
        assertEquals(FeedCount.Thousands("1"), feedCount(1_000))
        assertEquals(FeedCount.Thousands("1"), feedCount(1_049))
        assertEquals(FeedCount.Thousands("1,1"), feedCount(1_050))
        assertEquals(FeedCount.Thousands("1,2"), feedCount(1_234))
        assertEquals(FeedCount.Thousands("2"), feedCount(1_950))
        assertEquals(FeedCount.Thousands("12,3"), feedCount(12_345))
        assertEquals(FeedCount.Thousands("1000"), feedCount(1_000_000))
    }

    @Test
    fun `a lesson's details leave out what is empty`() {
        assertEquals("Лекция · пн, 27 окт., 10:45 · 513/1", FeedLesson("Физика", "Лекция", "пн, 27 окт., 10:45", "513/1").details)
        assertEquals("Лекция · 10:45", FeedLesson("Физика", "Лекция", "10:45", "").details)
        assertEquals("", FeedLesson("Физика", "", "", "").details)
    }

    @Test
    fun `an addressee is mentioned by username, else by name`() {
        assertEquals("@anna", FeedReplyAddressee(1, "u1", "Анна", "anna").mention)
        assertEquals("@Анна", FeedReplyAddressee(1, "u1", "Анна", null).mention)
    }
}
