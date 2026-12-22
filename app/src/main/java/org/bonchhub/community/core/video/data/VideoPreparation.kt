package org.bonchhub.community.core.video.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.EncoderUtil
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.video.domain.VIDEO_MAX_BYTES
import org.bonchhub.community.core.video.domain.VideoEncoding
import org.bonchhub.community.core.video.domain.VideoProbe
import org.bonchhub.community.core.video.domain.planVideoPreparation
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class VideoPreparationException(val reason: Reason, cause: Throwable? = null) : Exception(reason.name, cause) {
    enum class Reason {
        UNREADABLE,

        TOO_LONG,
        DISK_FULL,
    }
}

data class VideoPreview(
    val poster: File,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val hasAudio: Boolean,
)

data class PreparedVideo(
    val file: File,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val hasAudio: Boolean,
)

@OptIn(UnstableApi::class)
@Singleton
class VideoPreparation @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) {
    val directory: File get() = File(context.cacheDir, DRAFTS_DIRECTORY)

    fun isVideo(source: Uri): Boolean = context.contentResolver.getType(source)?.startsWith("video/") == true

    suspend fun preview(source: Uri): VideoPreview? = withContext(io) {
        runCatching {
            val probe = probe(source)
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, source)
                val at = minOf(POSTER_AT_MS, probe.durationMs / 2) * 1000
                val frame = retriever.getScaledFrameAtTime(at, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, POSTER_SIDE, POSTER_SIDE)
                    ?: return@runCatching null
                val poster = File(directory.apply { mkdirs() }, "poster-${UUID.randomUUID()}.jpg")
                poster.outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                frame.recycle()
                VideoPreview(poster, probe.displayWidth, probe.displayHeight, probe.durationMs, probe.hasAudio)
            } finally {
                retriever.release()
            }
        }.getOrNull()
    }

    suspend fun fits(source: Uri): Boolean? = withContext(io) {
        val probe = runCatching { probe(source) }.getOrNull() ?: return@withContext null
        val plan = planVideoPreparation(probe)
        plan.passthrough || plan.encodings.isNotEmpty()
    }

    suspend fun prepare(source: Uri, onProgress: (Float) -> Unit): PreparedVideo {
        val probe = withContext(io) {
            runCatching { probe(source) }.getOrElse { throw VideoPreparationException(VideoPreparationException.Reason.UNREADABLE, it) }
        }
        val folder = directory.apply { mkdirs() }
        if (folder.usableSpace < minOf(probe.sizeBytes, VIDEO_MAX_BYTES) * 2) {
            throw VideoPreparationException(VideoPreparationException.Reason.DISK_FULL)
        }
        val plan = planVideoPreparation(probe)

        if (plan.passthrough) {
            val output = newOutput()
            val sent = runCatching { export(source, encoding = null, frameRate = null, toneMap = false, output, onProgress) }
            sent.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            val whole = sent.isSuccess || withContext(io) { isWhole(output, probe.durationMs) }
            if (whole && output.length() in 1..VIDEO_MAX_BYTES) {
                return PreparedVideo(output, probe.displayWidth, probe.displayHeight, probe.durationMs, probe.hasAudio)
            }
            output.delete()
        }

        for (encoding in plan.encodings) {
            val output = newOutput()
            try {
                try {
                    export(source, encoding, plan.frameRate, toneMap = probe.isHdr, output, onProgress)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (first: Exception) {
                    if (withContext(io) { isWhole(output, probe.durationMs) }) throw first
                    output.delete()
                    delay(RETRY_DELAY_MS)
                    export(source, encoding, plan.frameRate, toneMap = probe.isHdr, output, onProgress)
                }
            } catch (cancellation: CancellationException) {
                output.delete()
                throw cancellation
            } catch (error: Exception) {
                if (withContext(io) { isWhole(output, probe.durationMs) }) {
                    if (output.length() in 1..VIDEO_MAX_BYTES) {
                        return PreparedVideo(output, encoding.width, encoding.height, probe.durationMs, probe.hasAudio)
                    }
                    output.delete()
                    continue
                }
                output.delete()
                if (folder.usableSpace < VIDEO_MAX_BYTES) {
                    throw VideoPreparationException(VideoPreparationException.Reason.DISK_FULL, error)
                }
                throw VideoPreparationException(VideoPreparationException.Reason.UNREADABLE, error)
            }
            if (output.length() in 1..VIDEO_MAX_BYTES) {
                return PreparedVideo(output, encoding.width, encoding.height, probe.durationMs, probe.hasAudio)
            }
            output.delete()
        }
        throw VideoPreparationException(VideoPreparationException.Reason.TOO_LONG)
    }

    private fun isWhole(output: File, expectedMs: Long): Boolean {
        if (output.length() <= 0) return false
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(output.absolutePath)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
            hasVideo && durationMs >= expectedMs - WHOLE_TOLERANCE_MS
        } catch (_: Exception) {
            false
        } finally {
            retriever.release()
        }
    }

    fun discard(file: File?) {
        file?.delete()
    }

    private fun newOutput() = File(directory, "${UUID.randomUUID()}.mp4")

    private suspend fun export(
        source: Uri,
        encoding: VideoEncoding?,
        frameRate: Float?,
        toneMap: Boolean,
        output: File,
        onProgress: (Float) -> Unit,
    ) = withContext(Dispatchers.Main) {
        coroutineScope {
            val item = EditedMediaItem.Builder(MediaItem.fromUri(source))
                .setEffects(
                    Effects(
                        emptyList(),
                        buildList {
                            if (encoding != null) {
                                add(Presentation.createForWidthAndHeight(encoding.width, encoding.height, Presentation.LAYOUT_SCALE_TO_FIT))
                            }
                            frameRate?.let { add(FrameDropEffect.createDefaultFrameDropEffect(it)) }
                        },
                    ),
                )
                .build()
            val composition = Composition.Builder(EditedMediaItemSequence.Builder(item).build())
                .apply { if (toneMap) setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL) }
                .build()

            val builder = Transformer.Builder(context)
            if (encoding != null) {
                builder
                    .setVideoMimeType(videoMime)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setEncoderFactory(
                        DefaultEncoderFactory.Builder(context)
                            .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(encoding.bitrate).build())
                            .setEnableFallback(true)
                            .build(),
                    )
            }

            val progress = ProgressHolder()
            var watcher: Job? = null
            suspendCancellableCoroutine { continuation ->
                val transformer = builder
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (continuation.isActive) continuation.resume(Unit)
                        }

                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            if (continuation.isActive) continuation.resumeWithException(exportException)
                        }
                    })
                    .build()
                watcher = launch {
                    while (true) {
                        delay(PROGRESS_POLL_MS)
                        if (transformer.getProgress(progress) == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress(progress.progress / 100f)
                        }
                    }
                }
                continuation.invokeOnCancellation { transformer.cancel() }
                transformer.start(composition, output.absolutePath)
            }
            watcher?.cancel()
            onProgress(1f)
        }
    }

    private val videoMime: String by lazy {
        if (EncoderUtil.getSupportedEncoders(MimeTypes.VIDEO_H265).isNotEmpty()) MimeTypes.VIDEO_H265 else MimeTypes.VIDEO_H264
    }

    private fun probe(source: Uri): VideoProbe {
        val retriever = MediaMetadataRetriever()
        val (width, height, rotation, durationMs) = try {
            retriever.setDataSource(context, source)
            fun int(key: Int) = retriever.extractMetadata(key)?.toIntOrNull() ?: 0
            listOf(
                int(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH),
                int(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT),
                int(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION),
                int(MediaMetadataRetriever.METADATA_KEY_DURATION),
            )
        } finally {
            retriever.release()
        }
        if (width <= 0 || height <= 0 || durationMs <= 0) throw IllegalArgumentException("not a video")

        var videoMime: String? = null
        var audioMime: String? = null
        var frameRate = 30f
        var isHdr = false
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, source, null)
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                when {
                    mime.startsWith("video/") && videoMime == null -> {
                        videoMime = mime
                        frameRate = format.number(MediaFormat.KEY_FRAME_RATE)?.toFloat() ?: frameRate
                        val transfer = format.number(MediaFormat.KEY_COLOR_TRANSFER)?.toInt()
                        isHdr = transfer == MediaFormat.COLOR_TRANSFER_ST2084 || transfer == MediaFormat.COLOR_TRANSFER_HLG
                    }
                    mime.startsWith("audio/") && audioMime == null -> audioMime = mime
                }
            }
        } finally {
            extractor.release()
        }
        if (videoMime == null) throw IllegalArgumentException("no video track")

        val turned = rotation % 180 != 0
        val size = context.contentResolver.openAssetFileDescriptor(source, "r")?.use { it.length } ?: Long.MAX_VALUE
        return VideoProbe(
            displayWidth = if (turned) height else width,
            displayHeight = if (turned) width else height,
            durationMs = durationMs.toLong(),
            sizeBytes = if (size > 0) size else Long.MAX_VALUE,
            videoMime = videoMime,
            audioMime = audioMime,
            frameRate = frameRate,
            isHdr = isHdr,
        )
    }

    private fun MediaFormat.number(key: String): Number? {
        if (!containsKey(key)) return null
        return runCatching { getInteger(key) }.getOrNull() ?: runCatching { getFloat(key) }.getOrNull()
    }

    private companion object {
        const val DRAFTS_DIRECTORY = "video_drafts"
        const val POSTER_AT_MS = 500L
        const val POSTER_SIDE = 1280
        const val PROGRESS_POLL_MS = 200L

        const val WHOLE_TOLERANCE_MS = 1_000L

        const val RETRY_DELAY_MS = 2_000L
    }
}
