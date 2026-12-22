package org.bonchhub.community.core.winter

import kotlin.math.max

enum class WinterMood(
    internal val share: Float,
    internal val bottom: Float,
) {
    SCENE(share = 1f, bottom = 0.6f),

    BACKDROP(share = 0.8f, bottom = 0.45f),

    QUIET(share = 0.5f, bottom = 0.35f),

    CHAT(share = 0.5f, bottom = 0.7f),
}

internal object SnowLook {
    const val GROUND_DEPTH = 30f

    fun visibility(flake: Flake, mood: WinterMood, height: Float, groundY: Float): Float {
        if (flake.rank >= mood.share) return 0f
        val fade = fade(flake.y / height, mood.bottom)
        return when {
            mood == WinterMood.CHAT -> if (flake.z < DISTANT) 0.6f * fade else 0f
            mood == WinterMood.SCENE && !groundY.isNaN() -> when {
                flake.y <= groundY -> 1f
                flake.z < DISTANT -> 0.75f * fade
                else -> max(0f, 1 - (flake.y - groundY) / 24)
            }
            else -> fade
        }
    }

    fun coolness(y: Float, mood: WinterMood, isDark: Boolean, height: Float, groundY: Float): Float {
        if (isDark) return 0f
        val sky = when (mood) {
            WinterMood.CHAT -> return 1f
            WinterMood.SCENE -> if (groundY.isNaN()) height * 0.25f else groundY - 10
            WinterMood.BACKDROP -> height * 0.22f
            WinterMood.QUIET -> height * 0.12f
        }
        return ((y - sky * 0.92f) / max(sky * 0.3f, 1f)).coerceIn(0f, 1f)
    }

    private fun fade(t: Float, bottom: Float): Float {
        val c = ((t - 0.2f) / 0.7f).coerceIn(0f, 1f)
        return 1 - (1 - bottom) * c * c * (3 - 2 * c)
    }

    private const val DISTANT = 0.62f
}
