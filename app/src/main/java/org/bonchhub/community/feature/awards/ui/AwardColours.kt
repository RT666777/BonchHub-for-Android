package org.bonchhub.community.feature.awards.ui

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

fun awardRarityColour(edge: Int, surface: Int): Int {
    val towards = if (relativeLuminance(surface) < 0.5) 0xFFFFFF else 0x000000
    var step = 0
    while (step <= STEPS) {
        val candidate = mix(edge, towards, step.toFloat() / STEPS)
        if (contrastRatio(candidate, surface) >= MIN_TEXT_CONTRAST) return candidate
        step++
    }
    return towards
}

fun contrastRatio(first: Int, second: Int): Double {
    val a = relativeLuminance(first)
    val b = relativeLuminance(second)
    return (max(a, b) + 0.05) / (min(a, b) + 0.05)
}

private fun relativeLuminance(rgb: Int): Double {
    fun channel(shift: Int): Double {
        val c = ((rgb shr shift) and 0xFF) / 255.0
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
}

private fun mix(from: Int, to: Int, fraction: Float): Int {
    fun channel(shift: Int): Int {
        val a = (from shr shift) and 0xFF
        val b = (to shr shift) and 0xFF
        return (a + (b - a) * fraction).toInt().coerceIn(0, 255)
    }
    return (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}

const val MIN_TEXT_CONTRAST = 4.5

private const val STEPS = 40
