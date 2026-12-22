package org.bonchhub.community.feature.navigator.data

import org.bonchhub.community.feature.navigator.domain.resolveLessonPlace
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomLocator @Inject constructor(
    private val repository: CampusMapRepository,
) {
    suspend fun locate(rooms: List<String>): String? {
        if (rooms.isEmpty()) return null
        val locator = runCatching { repository.roomLocator() }.getOrNull() ?: return null
        return resolveLessonPlace(rooms, locator)?.id?.value
    }
}
