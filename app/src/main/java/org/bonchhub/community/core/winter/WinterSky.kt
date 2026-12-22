package org.bonchhub.community.core.winter

import androidx.compose.ui.graphics.Color
import java.time.LocalDate
import java.time.Month

internal fun isWinterSeason(date: LocalDate): Boolean =
    date.month == Month.DECEMBER || date.month == Month.JANUARY || date.month == Month.FEBRUARY

internal enum class WinterSky(
    private val lightTop: Color,
    private val lightHorizon: Color,
    private val darkTop: Color,
    private val darkHorizon: Color,
) {
    NIGHT(Color(0.68f, 0.74f, 0.92f), Color(0.84f, 0.86f, 0.96f), Color(0.035f, 0.06f, 0.15f), Color(0.10f, 0.15f, 0.29f)),
    DAWN(Color(0.66f, 0.79f, 0.95f), Color(0.95f, 0.88f, 0.90f), Color(0.06f, 0.11f, 0.23f), Color(0.26f, 0.21f, 0.32f)),
    DAY(Color(0.66f, 0.81f, 0.95f), Color(0.85f, 0.92f, 0.98f), Color(0.08f, 0.14f, 0.24f), Color(0.18f, 0.27f, 0.38f)),
    DUSK(Color(0.72f, 0.74f, 0.93f), Color(0.95f, 0.87f, 0.92f), Color(0.07f, 0.07f, 0.19f), Color(0.27f, 0.17f, 0.33f)),
    ;

    fun top(isDark: Boolean): Color = if (isDark) darkTop else lightTop

    fun horizon(isDark: Boolean): Color = if (isDark) darkHorizon else lightHorizon

    companion object {
        fun at(hour: Int): WinterSky = when (hour) {
            in 8..10 -> DAWN
            in 11..14 -> DAY
            in 15..18 -> DUSK
            else -> NIGHT
        }
    }
}
