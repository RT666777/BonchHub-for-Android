package org.bonchhub.community.feature.lesson.domain

import androidx.compose.runtime.Immutable

@Immutable
data class RoomPhoto(
    val id: Int,
    val url: String,
)

object RoomPhotoLimits {
    const val MAX_BYTES = 8 * 1024 * 1024

    const val MAX_DIMENSION = 2_048
}
