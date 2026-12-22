package org.bonchhub.community.core.video.domain

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToLong

fun videoTimeText(seconds: Long): String {
    val total = seconds.coerceAtLeast(0)
    val hours = total / 3600
    val minutes = total % 3600 / 60
    val rest = total % 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, rest)
    } else {
        String.format(Locale.ROOT, "%d:%02d", minutes, rest)
    }
}

fun videoDurationText(durationMs: Long): String = videoTimeText((durationMs.coerceAtLeast(0) / 1000.0).roundToLong())

fun videoElapsedText(positionMs: Long, durationMs: Long): String =
    videoTimeText(floor(positionMs.coerceIn(0, durationMs.coerceAtLeast(0)) / 1000.0).toLong())

fun videoRemainingText(positionMs: Long, durationMs: Long): String =
    "-" + videoTimeText(ceil((durationMs - positionMs).coerceAtLeast(0) / 1000.0).toLong())
