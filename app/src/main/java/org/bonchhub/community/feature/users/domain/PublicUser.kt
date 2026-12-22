package org.bonchhub.community.feature.users.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.media.StatusEmoji
import org.bonchhub.community.core.media.UserBadge
import org.bonchhub.community.feature.academicinfo.domain.AcademicEntry

@Immutable
data class PublicUser(
    val userId: String,
    val displayName: String,
    val firstName: String,
    val lastName: String,
    val status: String?,
    val about: String?,
    val avatarUrl: String?,
    val username: String? = null,
    val emoji: StatusEmoji?,
    val badges: List<UserBadge>,
    val roles: List<PublicUserRole>,
    val academic: List<AcademicEntry> = emptyList(),
)

@Immutable
data class PublicUsersPage(
    val users: List<PublicUser>,
    val hasMore: Boolean,
)

@Immutable
data class PublicUserRole(
    val id: String,
    val name: String,
    val emoji: StatusEmoji?,
)

fun PublicUser.badgeRole(): PublicUserRole? =
    emoji?.let { badge -> roles.firstOrNull { it.emoji == badge } }

enum class DirectoryMatch { NAME, USERNAME }

fun PublicUser.directorySearchMatch(query: String): DirectoryMatch? {
    val typed = query.trim()
    if (typed.isEmpty()) return null
    if (displayName.contains(typed, ignoreCase = true)) return DirectoryMatch.NAME

    val handle = typed.trimStart('@').trim()
    val username = username
    return if (handle.isNotEmpty() && username != null && username.contains(handle, ignoreCase = true)) {
        DirectoryMatch.USERNAME
    } else {
        null
    }
}
