package org.bonchhub.community.core.video.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoTimeTest {
    @Test
    fun `a length is minutes and seconds, with hours only past an hour`() {
        assertEquals("0:00", videoTimeText(0))
        assertEquals("0:42", videoTimeText(42))
        assertEquals("10:05", videoTimeText(605))
        assertEquals("1:02:05", videoTimeText(3725))
    }

    @Test
    fun `a badge rounds to the nearest second`() {
        assertEquals("0:42", videoDurationText(41_600))
        assertEquals("0:41", videoDurationText(41_400))
        assertEquals("0:00", videoDurationText(-5))
    }

    @Test
    fun `elapsed rounds down and remaining up, so together they are the length`() {
        assertEquals("0:12", videoElapsedText(12_900, 42_000))
        assertEquals("-0:30", videoRemainingText(12_900, 42_000))
        assertEquals("0:42", videoElapsedText(50_000, 42_000))
        assertEquals("-0:00", videoRemainingText(50_000, 42_000))
    }
}
