package org.bonchhub.community.core.video.data

import org.bonchhub.community.core.network.ApiException
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import okhttp3.RequestBody
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.IOException
import kotlin.random.Random

class VideoUploadClientTest {
    private val partSize = VideoUploadClient.PART_SIZE
    private val bytes = Random(7).nextBytes(partSize * 2 + 1234)
    private val file = File.createTempFile("video", ".mp4").apply { writeBytes(bytes) }

    @After
    fun tearDown() {
        file.delete()
    }

    private class Server : VideoUploadApi {
        val received = Buffer()
        var starts = 0
        var parts = 0
        var cancelled = mutableListOf<String>()
        var uploadId = "up-1"
        var status = "uploading"

        var onPart: (offset: Long) -> Unit = {}

        val completeRefusals = ArrayDeque<Exception>()

        override suspend fun start(request: StartVideoUploadRequest): VideoUploadStartDto {
            starts++
            received.clear()
            uploadId = "up-$starts"
            return VideoUploadStartDto(uploadId, videoId = 40L + starts)
        }

        override suspend fun status(uploadId: String) =
            VideoUploadStatusDto(status, received.size, video = if (status == "ready") video() else null)

        override suspend fun sendPart(uploadId: String, offset: Long, part: RequestBody): VideoUploadPartDto {
            onPart(offset)
            if (uploadId != this.uploadId) throw ApiException(404, "upload_not_found", "Загрузка не найдена.")
            if (offset != received.size) {
                throw ApiException(409, "offset_mismatch", "Не тот кусок.", buildJsonObject { put("receivedBytes", JsonPrimitive(received.size)) })
            }
            parts++
            val buffer = Buffer()
            part.writeTo(buffer)
            received.writeAll(buffer)
            return VideoUploadPartDto(received.size)
        }

        override suspend fun complete(uploadId: String): VideoUploadCompleteDto {
            completeRefusals.removeFirstOrNull()?.let { throw it }
            return VideoUploadCompleteDto(video())
        }

        override suspend fun cancel(uploadId: String) {
            cancelled += uploadId
        }

        fun video() = VideoMediaDto(id = 40L + starts, width = 1080, height = 1920, posterUrl = "p")
    }

    private val server = Server()
    private val scope = TestScope(StandardTestDispatcher())
    private val client = VideoUploadClient(server, StandardTestDispatcher(scope.testScheduler))

    private fun refusal(status: Int, code: String) = ApiException(status, code, "Отказ $code")

    @Test
    fun `the file goes up in parts of 4 MB and arrives whole`() = scope.runTest {
        val progress = mutableListOf<Float>()
        val video = client.upload(file, VideoUploadScope.FEED, onProgress = { progress += it })
        assertEquals(41L, video.id)
        assertEquals(3, server.parts)
        assertArrayEquals(bytes, server.received.readByteArray())
        assertEquals(1f, progress.last())
        assertTrue(progress.zipWithNext().all { (a, b) -> b >= a })
    }

    @Test
    fun `a part that arrived but lost its answer is not sent twice`() = scope.runTest {
        var dropped = false
        server.onPart = { offset ->
            if (offset == partSize.toLong() && !dropped) {
                dropped = true
                server.received.write(bytes, partSize, partSize)
                throw IOException("connection reset")
            }
        }
        client.upload(file, VideoUploadScope.FEED)
        assertArrayEquals(bytes, server.received.readByteArray())
    }

    @Test
    fun `a dropped connection is retried three times, then reported as a network failure`() = scope.runTest {
        var failures = 0
        server.onPart = {
            failures++
            throw IOException("offline")
        }
        try {
            client.upload(file, VideoUploadScope.FEED)
            fail("expected the network failure")
        } catch (error: IOException) {
            assertTrue(error !is ApiException)
        }
        assertEquals(1 + VideoUploadClient.PART_RETRIES, failures)
    }

    @Test
    fun `a retry resumes the server's upload from what arrived`() = scope.runTest {
        var state: VideoUploadState? = null
        server.onPart = { offset -> if (offset == partSize.toLong() && server.starts == 1 && server.parts == 1) throw refusal(400, "video_unsupported") }
        try {
            client.upload(file, VideoUploadScope.FEED, onStarted = { state = it })
            fail("expected the refusal")
        } catch (refused: VideoUploadException.Refused) {
            assertEquals("video_unsupported", refused.code)
        }
        server.onPart = {}
        client.upload(file, VideoUploadScope.FEED, resuming = state)
        assertEquals(1, server.starts)
        assertEquals(3, server.parts)
        assertArrayEquals(bytes, server.received.readByteArray())
    }

    @Test
    fun `a finished upload is not sent again`() = scope.runTest {
        var state: VideoUploadState? = null
        client.upload(file, VideoUploadScope.FEED, onStarted = { state = it })
        server.status = "ready"
        val again = client.upload(file, VideoUploadScope.FEED, resuming = state)
        assertEquals(41L, again.id)
        assertEquals(1, server.starts)
        assertEquals(3, server.parts)
    }

    @Test
    fun `an upload the server cleared is started over once`() = scope.runTest {
        server.onPart = { if (server.starts == 1 && server.parts == 1) server.uploadId = "gone" }
        val video = client.upload(file, VideoUploadScope.FEED)
        assertEquals(2, server.starts)
        assertEquals(42L, video.id)
        assertArrayEquals(bytes, server.received.readByteArray())
    }

    @Test
    fun `processing elsewhere is waited for rather than reported`() = scope.runTest {
        server.completeRefusals += refusal(409, "processing")
        server.completeRefusals += refusal(409, "processing")
        assertEquals(41L, client.upload(file, VideoUploadScope.FEED).id)
    }

    @Test
    fun `a refusal is quoted only with its code`() {
        val coded = VideoUploadClient.translate(ApiException(400, "video_too_big_frame", "Кадр больше 1080p."))
        assertEquals("Кадр больше 1080p.", (coded as VideoUploadException.Refused).serverMessage)
        assertTrue(VideoUploadClient.translate(ApiException(401, null, "Not authenticated")) is VideoUploadException.Unavailable)
    }

    @Test
    fun `size and hash are the file's`() {
        val (size, hash) = VideoUploadClient.sizeAndHash(file)
        assertEquals(bytes.size.toLong(), size)
        assertEquals(64, hash.length)
        assertEquals(java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }, hash)
    }
}
