package org.bonchhub.community.core.video.domain

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

const val VIDEO_MAX_BYTES = 64L * 1024 * 1024

private const val ACCEPTED_LONG_SIDE = 1920
private const val ACCEPTED_SHORT_SIDE = 1088
private const val ACCEPTED_FRAME_RATE = 61f

const val VIDEO_REDUCED_FRAME_RATE = 30f

private const val AUDIO_BITRATE = 128_000

private const val BUDGET_SHARE = 0.9

data class VideoProbe(
    val displayWidth: Int,
    val displayHeight: Int,
    val durationMs: Long,
    val sizeBytes: Long,
    val videoMime: String?,
    val audioMime: String?,
    val frameRate: Float,
    val isHdr: Boolean,
) {
    val hasAudio: Boolean get() = audioMime != null
}

data class VideoEncoding(val width: Int, val height: Int, val bitrate: Int)

data class VideoPreparationPlan(
    val passthrough: Boolean,
    val encodings: List<VideoEncoding>,
    val frameRate: Float?,
)

private data class Rung(val maxLongSide: Int, val maxShortSide: Int, val qualityBitrate: Int, val floorBitrate: Int)

private val RUNGS = listOf(
    Rung(maxLongSide = 1920, maxShortSide = 1080, qualityBitrate = 8_000_000, floorBitrate = 2_500_000),
    Rung(maxLongSide = 1280, maxShortSide = 720, qualityBitrate = 4_500_000, floorBitrate = 1_200_000),
)

private val PASSTHROUGH_VIDEO = setOf("video/avc", "video/hevc")
private const val PASSTHROUGH_AUDIO = "audio/mp4a-latm"

fun planVideoPreparation(probe: VideoProbe): VideoPreparationPlan {
    val long = max(probe.displayWidth, probe.displayHeight)
    val short = min(probe.displayWidth, probe.displayHeight)
    val passthrough = probe.sizeBytes <= VIDEO_MAX_BYTES &&
        probe.videoMime in PASSTHROUGH_VIDEO &&
        (probe.audioMime == null || probe.audioMime == PASSTHROUGH_AUDIO) &&
        long <= ACCEPTED_LONG_SIDE &&
        short <= ACCEPTED_SHORT_SIDE &&
        probe.frameRate <= ACCEPTED_FRAME_RATE

    val seconds = probe.durationMs.coerceAtLeast(1) / 1000.0
    val budget = VIDEO_MAX_BYTES * BUDGET_SHARE * 8 / seconds - (if (probe.hasAudio) AUDIO_BITRATE else 0)
    val encodings = RUNGS.flatMap { rung ->
        if (budget < rung.floorBitrate) return@flatMap emptyList()
        val (width, height) = fittedVideoSize(probe.displayWidth, probe.displayHeight, rung.maxLongSide, rung.maxShortSide)
        val first = min(rung.qualityBitrate.toDouble(), budget)
        listOf(first, first * 0.8)
            .filter { it >= rung.floorBitrate }
            .map { VideoEncoding(width, height, it.roundToInt()) }
    }
    return VideoPreparationPlan(
        passthrough = passthrough,
        encodings = encodings,
        frameRate = VIDEO_REDUCED_FRAME_RATE.takeIf { probe.frameRate > ACCEPTED_FRAME_RATE },
    )
}

fun fittedVideoSize(width: Int, height: Int, maxLongSide: Int, maxShortSide: Int): Pair<Int, Int> {
    val long = max(width, height).coerceAtLeast(1)
    val short = min(width, height).coerceAtLeast(1)
    val scale = minOf(1.0, maxLongSide.toDouble() / long, maxShortSide.toDouble() / short)
    fun even(value: Int) = max(2, ((value * scale) / 2).roundToInt() * 2)
    return even(width) to even(height)
}
