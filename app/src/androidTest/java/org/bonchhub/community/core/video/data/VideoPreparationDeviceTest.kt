package org.bonchhub.community.core.video.data

import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class VideoPreparationDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val preparation = VideoPreparation(context, Dispatchers.IO)

    private fun source(name: String): Uri {
        val file = File(context.cacheDir, "test-$name")
        instrumentation.context.assets.open("video/$name").use { input -> file.outputStream().use(input::copyTo) }
        return Uri.fromFile(file)
    }

    private fun videoFormat(file: File): MediaFormat {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            return (0 until extractor.trackCount).map(extractor::getTrackFormat)
                .first { it.getString(MediaFormat.KEY_MIME)!!.startsWith("video/") }
        } finally {
            extractor.release()
        }
    }

    @Test
    fun aPhoneVideoThatFitsIsSentAsItIs() = runBlocking {
        val prepared = preparation.prepare(source("h264_720x1280.mp4")) {}
        assertTrue(prepared.file.length() > 0)
        assertEquals(720 to 1280, prepared.width to prepared.height)
        assertTrue(prepared.hasAudio)
        assertEquals("video/avc", videoFormat(prepared.file).getString(MediaFormat.KEY_MIME))
        prepared.file.delete()
    }

    @Test
    fun aLargeFastVideoIsEncodedDownToWhatTheServerTakes() = runBlocking {
        val progress = mutableListOf<Float>()
        val prepared = preparation.prepare(source("vp9_2560x1440_60.webm")) { progress += it }
        assertEquals(1920 to 1080, prepared.width to prepared.height)
        val format = videoFormat(prepared.file)
        assertTrue(format.getString(MediaFormat.KEY_MIME) in setOf("video/avc", "video/hevc"))

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(prepared.file.absolutePath)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)!!.toInt()
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)!!.toInt()
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val shown = if (rotation % 180 == 0) width to height else height to width
            assertEquals(1920 to 1080, shown)
            val frames = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull()
            if (frames != null) assertTrue("frames $frames", frames in 50..70)
        } finally {
            retriever.release()
        }
        assertEquals(1f, progress.last())
        prepared.file.delete()
    }

    @Test
    fun aPreviewHasThePosterAndTheSizeAsSeen() = runBlocking {
        val preview = assertNotNullValue(preparation.preview(source("h264_720x1280.mp4")))
        assertTrue(preview.poster.length() > 0)
        assertEquals(720 to 1280, preview.width to preview.height)
        assertEquals(3, ((preview.durationMs + 500) / 1000).toInt())
        preview.poster.delete()
    }

    @Test
    fun somethingThatIsNotAVideoHasNoPreview() = runBlocking {
        val text = File(context.cacheDir, "not-a-video.mp4").apply { writeText("hello") }
        assertEquals(null, preparation.preview(Uri.fromFile(text)))
    }

    private fun <T : Any> assertNotNullValue(value: T?): T {
        assertNotNull(value)
        return value!!
    }
}
