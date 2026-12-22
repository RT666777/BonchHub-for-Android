package org.bonchhub.community.feature.announcements.domain

import androidx.compose.runtime.Immutable
import java.time.Instant

@Immutable
data class Announcement(
    val id: Int,
    val title: String,
    val description: String,
    val details: AnnouncementRichText,
    val link: String?,
    val createdAt: Instant? = null,
) {
    val hasDetails: Boolean get() = !details.isEmpty
}

@Immutable
data class AnnouncementsSnapshot(
    val unread: List<Announcement>,
    val read: List<Announcement>,
)
