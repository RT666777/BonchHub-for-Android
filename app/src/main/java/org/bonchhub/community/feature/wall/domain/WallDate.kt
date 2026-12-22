package org.bonchhub.community.feature.wall.domain

import org.bonchhub.community.core.time.UniversityZone
import java.time.Instant
import java.time.LocalDateTime

sealed interface WallDateLabel {
    val at: LocalDateTime

    data class Today(override val at: LocalDateTime) : WallDateLabel
    data class Yesterday(override val at: LocalDateTime) : WallDateLabel
    data class ThisYear(override val at: LocalDateTime) : WallDateLabel
    data class Earlier(override val at: LocalDateTime) : WallDateLabel
}

fun wallDateLabel(instant: Instant, now: Instant): WallDateLabel {
    val at = LocalDateTime.ofInstant(instant, UniversityZone)
    val today = LocalDateTime.ofInstant(now, UniversityZone).toLocalDate()
    val day = at.toLocalDate()
    return when {
        day == today -> WallDateLabel.Today(at)
        day == today.minusDays(1) -> WallDateLabel.Yesterday(at)
        day.year == today.year -> WallDateLabel.ThisYear(at)
        else -> WallDateLabel.Earlier(at)
    }
}
