package org.bonchhub.community.feature.messenger.domain

import androidx.compose.runtime.Immutable

const val MAX_MESSAGE_PHOTOS = 10

@Immutable
data class MessagePhoto(
    val key: String,
    val serverId: Long?,
    val fullUrl: String?,
    val previewUrl: String?,
    val thumbnailUrl: String?,
    val localFile: String?,
    val width: Int,
    val height: Int,
    val placeholder: String?,
    val video: MessageVideo? = null,
) {
    private val localModel: String? get() = localFile?.let { "file://$it" }

    val previewModel: String? get() = localModel ?: previewUrl ?: fullUrl

    val fullModel: String? get() = localModel ?: fullUrl ?: previewUrl

    val thumbnailModel: String? get() = localModel ?: thumbnailUrl ?: previewUrl ?: fullUrl

    val aspect: Float get() = if (width > 0 && height > 0) width.toFloat() / height else 1f
}

@Immutable
data class MessageVideo(
    val durationMs: Long,
    val hasAudio: Boolean,
    val localFile: String? = null,
    val isPrepared: Boolean = false,
)

fun albumLabel(count: Int): String = albumLabel(photos = count, videos = 0)

fun albumLabel(photos: Int, videos: Int): String = when {
    videos <= 0 -> if (photos <= 1) "Фото" else "Альбом: $photos фото"
    photos <= 0 && videos == 1 -> "Видео"
    photos <= 0 -> "Альбом: $videos видео"
    else -> "Альбом: $photos фото, $videos видео"
}

fun albumLabel(album: List<MessagePhoto>): String {
    val videos = album.count { it.video != null }
    return albumLabel(photos = album.size - videos, videos = videos)
}

fun albumSummary(caption: String?, count: Int): String =
    caption?.trim()?.takeIf { it.isNotEmpty() } ?: albumLabel(count)

fun albumSummary(caption: String?, album: List<MessagePhoto>): String =
    caption?.trim()?.takeIf { it.isNotEmpty() } ?: albumLabel(album)
