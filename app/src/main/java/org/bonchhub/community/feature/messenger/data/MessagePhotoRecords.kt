package org.bonchhub.community.feature.messenger.data

import org.bonchhub.community.core.video.data.VideoMediaDto
import org.bonchhub.community.core.video.data.VideoUploadState
import org.bonchhub.community.feature.messenger.domain.MessagePhoto
import org.bonchhub.community.feature.messenger.domain.MessageVideo
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Duration
import java.time.Instant

@Serializable
data class StoredMessagePhoto(
    val id: Long? = null,
    val url: String? = null,
    val previewUrl: String? = null,
    val thumbnailUrl: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val placeholder: String? = null,
    val file: String? = null,
    val video: StoredMessageVideo? = null,
)

@Serializable
data class StoredMessageVideo(
    val durationMs: Long = 0,
    val hasAudio: Boolean = true,
)

@Serializable
data class PendingMessageVideo(
    val durationMs: Long = 0,
    val hasAudio: Boolean = true,
    val upload: StoredVideoUpload? = null,
)

@Serializable
data class StoredVideoUpload(val uploadId: String, val videoId: Long, val sizeBytes: Long, val sha256: String) {
    fun toState() = VideoUploadState(uploadId, videoId, sizeBytes, sha256)
}

fun VideoUploadState.toStored() = StoredVideoUpload(uploadId, videoId, sizeBytes, sha256)

fun videoSourceFileName(poster: String): String = poster.substringBeforeLast('.') + "-source.mp4"

fun preparedVideoFileName(poster: String): String = poster.substringBeforeLast('.') + "-video.mp4"

fun outboxFileNames(poster: String): List<String> =
    listOf(poster, videoSourceFileName(poster), preparedVideoFileName(poster))

@Serializable
data class PendingMessagePhoto(
    val file: String,
    val width: Int,
    val height: Int,
    val uploaded: StoredMessagePhoto? = null,
    val uploadedAtMillis: Long? = null,
    val video: PendingMessageVideo? = null,
) {
    fun usableUpload(now: Instant): StoredMessagePhoto? {
        val at = uploadedAtMillis ?: return null
        val photo = uploaded?.takeIf { it.id != null } ?: return null
        return photo.takeIf { Duration.between(Instant.ofEpochMilli(at), now) < UPLOAD_SHELF_LIFE }
    }
}

private val UPLOAD_SHELF_LIFE: Duration = Duration.ofHours(23)

private val photoJson = Json { ignoreUnknownKeys = true; encodeDefaults = false }
private val storedListSerializer = ListSerializer(StoredMessagePhoto.serializer())
private val pendingListSerializer = ListSerializer(PendingMessagePhoto.serializer())

fun decodeStoredPhotos(json: String?): List<StoredMessagePhoto>? {
    if (json.isNullOrBlank()) return null
    return runCatching { photoJson.decodeFromString(storedListSerializer, json) }.getOrNull()
}

fun encodeStoredPhotos(photos: List<StoredMessagePhoto>?): String? =
    photos?.takeIf { it.isNotEmpty() }?.let { photoJson.encodeToString(storedListSerializer, it) }

fun decodePendingPhotos(json: String?): List<PendingMessagePhoto>? {
    if (json.isNullOrBlank()) return null
    return runCatching { photoJson.decodeFromString(pendingListSerializer, json) }.getOrNull()
}

fun encodePendingPhotos(photos: List<PendingMessagePhoto>?): String? =
    photos?.takeIf { it.isNotEmpty() }?.let { photoJson.encodeToString(pendingListSerializer, it) }

fun PhotoDto.toStored(): StoredMessagePhoto? {
    if (url.isNullOrBlank() && previewUrl.isNullOrBlank() && thumbnailUrl.isNullOrBlank()) return null
    return StoredMessagePhoto(
        id = id,
        url = url?.takeIf { it.isNotBlank() },
        previewUrl = previewUrl?.takeIf { it.isNotBlank() },
        thumbnailUrl = thumbnailUrl?.takeIf { it.isNotBlank() },
        width = width ?: 0,
        height = height ?: 0,
        placeholder = placeholder?.takeIf { it.isNotBlank() },
    )
}

fun MessageMediaItemDto.toStored(): StoredMessagePhoto? = when (type) {
    MEDIA_TYPE_VIDEO -> {
        val poster = posterUrl?.takeIf { it.isNotBlank() }
        if (poster == null) {
            null
        } else {
            StoredMessagePhoto(
                id = id,
                url = poster,
                previewUrl = poster,
                thumbnailUrl = thumbnailUrl?.takeIf { it.isNotBlank() } ?: poster,
                width = width ?: 0,
                height = height ?: 0,
                placeholder = placeholder?.takeIf { it.isNotBlank() },
                video = StoredMessageVideo(durationMs = durationMs ?: 0, hasAudio = hasAudio ?: true),
            )
        }
    }
    null, MEDIA_TYPE_PHOTO ->
        PhotoDto(id, url, previewUrl, thumbnailUrl, width, height, placeholder).toStored()
    else -> null
}

fun VideoMediaDto.toStoredMessageVideo(): StoredMessagePhoto? = MessageMediaItemDto(
    type = MEDIA_TYPE_VIDEO,
    id = id,
    width = width,
    height = height,
    placeholder = placeholder,
    posterUrl = posterUrl,
    thumbnailUrl = thumbnailUrl,
    durationMs = durationMs,
    hasAudio = hasAudio,
).toStored()

val StoredMessagePhoto.mediaType: String get() = if (video != null) MEDIA_TYPE_VIDEO else MEDIA_TYPE_PHOTO

const val MEDIA_TYPE_PHOTO = "photo"
const val MEDIA_TYPE_VIDEO = "video"

fun carryLocalFiles(existing: List<StoredMessagePhoto>?, incoming: List<StoredMessagePhoto>): List<StoredMessagePhoto> {
    if (existing == null || existing.size != incoming.size) return incoming
    return incoming.mapIndexed { index, photo ->
        if (photo.file != null) photo else photo.copy(file = existing[index].file)
    }
}

fun List<StoredMessagePhoto>.toDomain(pathOf: (String) -> String?): List<MessagePhoto> = map { photo ->
    val local = photo.file?.let(pathOf)
    MessagePhoto(
        key = photo.file?.let { "outbox-$it" } ?: (if (photo.video != null) "remote-video-${photo.id}" else "remote-${photo.id}"),
        serverId = photo.id,
        fullUrl = photo.url,
        previewUrl = photo.previewUrl,
        thumbnailUrl = photo.thumbnailUrl,
        localFile = local,
        width = photo.width,
        height = photo.height,
        placeholder = photo.placeholder,
        video = photo.video?.let { video ->
            fun existing(name: String) = pathOf(name)?.takeIf { File(it).isFile }
            val prepared = photo.file?.let { existing(preparedVideoFileName(it)) }
            MessageVideo(
                durationMs = video.durationMs,
                hasAudio = video.hasAudio,
                localFile = prepared ?: photo.file?.let { existing(videoSourceFileName(it)) },
                isPrepared = prepared != null,
            )
        },
    )
}
