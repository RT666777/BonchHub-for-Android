package org.bonchhub.community.feature.lesson.data

import android.net.Uri
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.media.ImageDownscaler
import org.bonchhub.community.feature.lesson.domain.RoomPhoto
import org.bonchhub.community.feature.lesson.domain.RoomPhotoLimits
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.hours

private val PHOTOS_FRESHNESS = 12.hours

@Singleton
class RoomPhotosRepository @Inject constructor(
    private val remote: LessonRemoteDataSource,
    private val downscaler: ImageDownscaler,
    private val cache: DocumentCache,
) {
    fun photosSection(roomName: String) = DocumentSection(
        cache = cache,
        serializer = RoomPhotosDto.serializer(),
        keyPrefix = "room_photos",
        freshness = PHOTOS_FRESHNESS,
        fetch = { room -> remote.fetchRoomPhotos(room) },
        toDomain = RoomPhotosDto::toDomain,
    ).let { section -> RoomPhotosSection(roomName, section) }

    suspend fun suggest(userId: String, roomName: String, image: Uri) {
        val jpeg = downscaler.jpegBytes(
            uri = image,
            maxDimension = RoomPhotoLimits.MAX_DIMENSION,
            maxBytes = RoomPhotoLimits.MAX_BYTES,
        )
        remote.suggestRoomPhoto(userId = userId, roomName = roomName, jpeg = jpeg)
    }
}

class RoomPhotosSection(
    private val roomName: String,
    private val section: DocumentSection<RoomPhotosDto, List<RoomPhoto>>,
) {
    fun observe() = section.observe(roomName)
    suspend fun peek() = section.peek(roomName)
    suspend fun isFresh() = section.isFresh(roomName)
    suspend fun refresh() = section.refresh(roomName)
}

internal fun RoomPhotosDto.toDomain(): List<RoomPhoto> = photos
    .filter { it.photoUrl.isNotBlank() }
    .map { RoomPhoto(id = it.id, url = it.photoUrl) }
