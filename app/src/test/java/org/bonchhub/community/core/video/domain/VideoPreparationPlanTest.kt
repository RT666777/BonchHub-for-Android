package org.bonchhub.community.core.video.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPreparationPlanTest {
    private fun probe(
        width: Int = 1080,
        height: Int = 1920,
        seconds: Long = 30,
        megabytes: Long = 40,
        video: String? = "video/hevc",
        audio: String? = "audio/mp4a-latm",
        fps: Float = 30f,
        hdr: Boolean = false,
    ) = VideoProbe(width, height, seconds * 1000, megabytes * 1024 * 1024, video, audio, fps, hdr)

    @Test
    fun `a phone video that already fits is sent as it is`() {
        assertTrue(planVideoPreparation(probe()).passthrough)
        assertTrue(planVideoPreparation(probe(video = "video/avc", audio = null)).passthrough)
    }

    @Test
    fun `HDR alone does not stop a video passing — the phone that plays it shows HDR`() {
        assertTrue(planVideoPreparation(probe(hdr = true)).passthrough)
    }

    @Test
    fun `too big, 4K, over 60 fps, another codec or another sound is encoded`() {
        assertFalse(planVideoPreparation(probe(megabytes = 65)).passthrough)
        assertFalse(planVideoPreparation(probe(width = 2160, height = 3840)).passthrough)
        assertFalse(planVideoPreparation(probe(fps = 120f)).passthrough)
        assertFalse(planVideoPreparation(probe(video = "video/x-vnd.on2.vp9")).passthrough)
        assertFalse(planVideoPreparation(probe(audio = "audio/opus")).passthrough)
    }

    @Test
    fun `1080 by 1088 still passes — the encoder pads 1080p to 1088`() {
        assertTrue(planVideoPreparation(probe(width = 1920, height = 1088)).passthrough)
        assertFalse(planVideoPreparation(probe(width = 1920, height = 1090)).passthrough)
    }

    @Test
    fun `a short video is encoded at 1080p nearly without loss, then at 80 percent`() {
        val plan = planVideoPreparation(probe(width = 2160, height = 3840, seconds = 30))
        assertEquals(VideoEncoding(1080, 1920, 8_000_000), plan.encodings[0])
        assertEquals(VideoEncoding(1080, 1920, 6_400_000), plan.encodings[1])
        assertEquals(VideoEncoding(720, 1280, 4_500_000), plan.encodings[2])
    }

    @Test
    fun `a long video gets the bitrate that fits, not the quality one`() {
        val plan = planVideoPreparation(probe(seconds = 120, megabytes = 300))
        val first = plan.encodings.first()
        assertEquals(1080 to 1920, first.width to first.height)
        assertEquals(3_898_532.0, first.bitrate.toDouble(), 2.0)
    }

    @Test
    fun `below the 1080p floor it goes to 720p, and below that it does not fit at all`() {
        val medium = planVideoPreparation(probe(seconds = 220, megabytes = 500))
        assertTrue(medium.encodings.all { it.width == 720 && it.height == 1280 })
        assertTrue(medium.encodings.isNotEmpty())
        assertTrue(planVideoPreparation(probe(seconds = 3600, megabytes = 2000)).encodings.isEmpty())
    }

    @Test
    fun `the second try is dropped when it would fall under the floor`() {
        val plan = planVideoPreparation(probe(seconds = 160, megabytes = 400))
        assertEquals(1, plan.encodings.count { it.height == 1920 })
    }

    @Test
    fun `a video without sound has the sound's share for the picture`() {
        val silent = planVideoPreparation(probe(seconds = 120, megabytes = 300, audio = null)).encodings.first().bitrate
        val loud = planVideoPreparation(probe(seconds = 120, megabytes = 300)).encodings.first().bitrate
        assertEquals(128_000, silent - loud)
    }

    @Test
    fun `slow motion is brought down to 30 frames, ordinary video is left alone`() {
        assertEquals(30f, planVideoPreparation(probe(fps = 240f)).frameRate)
        assertNull(planVideoPreparation(probe(fps = 60f)).frameRate)
    }

    @Test
    fun `the frame is scaled into the rung, never up, with even sides`() {
        assertEquals(1920 to 1080, fittedVideoSize(3840, 2160, 1920, 1080))
        assertEquals(640 to 480, fittedVideoSize(640, 480, 1920, 1080))
        assertEquals(640 to 1280, fittedVideoSize(1000, 1999, 1280, 720))
        assertEquals(1080 to 1080, fittedVideoSize(1440, 1440, 1920, 1080))
    }
}
