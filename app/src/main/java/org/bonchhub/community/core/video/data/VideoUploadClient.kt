package org.bonchhub.community.core.video.data

import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

sealed class VideoUploadException(message: String? = null, cause: Throwable? = null) : Exception(message, cause) {
    class Refused(val code: String, val serverMessage: String) : VideoUploadException(serverMessage)

    class Unavailable(cause: Throwable? = null) : VideoUploadException(cause = cause)
}

@Singleton
class VideoUploadClient @Inject constructor(
    private val api: VideoUploadApi,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) {
    suspend fun upload(
        file: File,
        scope: VideoUploadScope,
        resuming: VideoUploadState? = null,
        onStarted: suspend (VideoUploadState) -> Unit = {},
        onProgress: (Float) -> Unit = {},
    ): VideoMediaDto {
        val (size, sha256) = withContext(io) { sizeAndHash(file) }
        if (size <= 0) throw VideoUploadException.Unavailable()

        var state: VideoUploadState
        var offset = 0L
        val resumable = resuming?.takeIf { it.sizeBytes == size && it.sha256 == sha256 }
        val status = resumable?.let { runCatchingNonCancel { translated { api.status(it.uploadId) } } }
        when {
            status?.video != null -> return status.video
            resumable != null && status?.status == STATUS_UPLOADING -> {
                state = resumable
                offset = status.receivedBytes
            }
            else -> {
                state = start(size, sha256, scope)
                onStarted(state)
            }
        }

        var restarted = false
        while (true) {
            try {
                sendParts(file, size, from = offset, uploadId = state.uploadId, onProgress = onProgress)
                return complete(state.uploadId)
            } catch (refused: VideoUploadException.Refused) {
                when {
                    refused.code == "upload_not_found" && !restarted -> {
                        restarted = true
                        state = start(size, sha256, scope)
                        onStarted(state)
                        offset = 0
                    }
                    refused.code == "upload_incomplete" ->
                        offset = translated { api.status(state.uploadId) }.receivedBytes
                    else -> throw refused
                }
            }
        }
    }

    suspend fun cancel(state: VideoUploadState) {
        try {
            api.cancel(state.uploadId)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
        }
    }

    private suspend fun start(size: Long, sha256: String, scope: VideoUploadScope): VideoUploadState {
        val answer = translated { api.start(StartVideoUploadRequest(scope.wireName, size, sha256)) }
        return VideoUploadState(answer.uploadId, answer.videoId, size, sha256)
    }

    private suspend fun sendParts(file: File, size: Long, from: Long, uploadId: String, onProgress: (Float) -> Unit) {
        var offset = from
        var failures = 0
        while (offset < size) {
            val length = minOf(PART_SIZE.toLong(), size - offset).toInt()
            val part = withContext(io) { read(file, offset, length) }
            val base = offset
            try {
                val body = ProgressBody(part) { sent -> onProgress(((base + sent).toFloat() / size).coerceIn(0f, 1f)) }
                offset = api.sendPart(uploadId, offset, body).receivedBytes
                failures = 0
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                val received = (error as? ApiException)?.takeIf { it.code == "offset_mismatch" }?.receivedBytes
                if (received != null) {
                    offset = received
                    continue
                }
                val translated = translate(error)
                if (translated is IOException && failures < PART_RETRIES) {
                    failures++
                    delay(1_000L shl failures)
                    continue
                }
                throw translated
            }
        }
        onProgress(1f)
    }

    private suspend fun complete(uploadId: String): VideoMediaDto {
        repeat(COMPLETE_ATTEMPTS) {
            try {
                return translated { api.complete(uploadId) }.video
            } catch (refused: VideoUploadException.Refused) {
                if (refused.code != "processing") throw refused
                delay(PROCESSING_POLL_MS)
                runCatchingNonCancel { translated { api.status(uploadId) } }?.video?.let { return it }
            }
        }
        throw VideoUploadException.Unavailable()
    }

    private suspend inline fun <T> translated(block: () -> T): T = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        throw translate(error)
    }

    private suspend inline fun <T> runCatchingNonCancel(block: () -> T): T? = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        null
    }

    private class ProgressBody(private val bytes: ByteArray, private val onSent: (Long) -> Unit) : RequestBody() {
        override fun contentType(): MediaType = OCTET_STREAM
        override fun contentLength(): Long = bytes.size.toLong()
        override fun writeTo(sink: BufferedSink) {
            var written = 0
            while (written < bytes.size) {
                val count = minOf(PROGRESS_STEP, bytes.size - written)
                sink.write(bytes, written, count)
                written += count
                onSent(written.toLong())
            }
        }
    }

    internal companion object {
        const val PART_SIZE = 4 * 1024 * 1024
        const val PART_RETRIES = 3
        const val STATUS_UPLOADING = "uploading"
        const val COMPLETE_ATTEMPTS = 60
        const val PROCESSING_POLL_MS = 1_500L
        private const val PROGRESS_STEP = 64 * 1024
        private val OCTET_STREAM = "application/octet-stream".toMediaType()

        fun translate(error: Exception): Exception = when {
            error is VideoUploadException -> error
            error.isShownAsRateLimitAlert -> error
            error is ApiException -> {
                val code = error.code
                val message = error.serverMessage
                if (code != null && !message.isNullOrBlank()) VideoUploadException.Refused(code, message)
                else VideoUploadException.Unavailable(error)
            }
            error is IOException -> error
            else -> VideoUploadException.Unavailable(error)
        }

        private val ApiException.receivedBytes: Long?
            get() = (detail?.get("receivedBytes") as? JsonPrimitive)?.longOrNull

        fun sizeAndHash(file: File): Pair<Long, String> {
            val digest = MessageDigest.getInstance("SHA-256")
            var size = 0L
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(1024 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                    size += read
                }
            }
            return size to digest.digest().joinToString("") { "%02x".format(it) }
        }

        private fun read(file: File, offset: Long, length: Int): ByteArray = RandomAccessFile(file, "r").use { handle ->
            handle.seek(offset)
            ByteArray(length).also(handle::readFully)
        }
    }
}
