package org.bonchhub.community.feature.groupboard.data

import org.bonchhub.community.feature.groupboard.domain.GroupBoardState
import kotlinx.serialization.Serializable

@Serializable
data class GroupBoardDocument(
    val overview: GroupOverviewDto? = null,
    val posts: List<GroupPostDto> = emptyList(),
    val cursor: Long? = null,
    val cursorGroupId: Long? = null,
    val pendingReads: List<Long> = emptyList(),
)

internal fun GroupBoardDocument.toState(): GroupBoardState = GroupBoardState(
    overview = overview?.toDomain(),
    posts = posts.mapNotNull { it.toDomain() }.associateBy { it.id },
    isLoaded = true,
)

internal fun mergePosts(known: List<GroupPostDto>, incoming: List<GroupPostDto>, full: Boolean): List<GroupPostDto> {
    val next = LinkedHashMap<Long, GroupPostDto>()
    if (!full) known.forEach { next[it.id] = it }
    for (dto in incoming) {
        if (dto.deleted) {
            next.remove(dto.id)
            continue
        }
        if (dto.toDomain() == null) continue
        val existing = next[dto.id]
        if (!full && existing != null && existing.version > dto.version) continue
        next[dto.id] = dto
    }
    return next.values.toList()
}

internal fun applyPersonalMarks(
    posts: List<GroupPostDto>,
    readIds: Set<Long>,
    hiddenIds: Set<Long>?,
    pendingReads: Set<Long>,
): List<GroupPostDto> = posts.map { post ->
    val read = post.isRead == true || post.id in readIds || post.id in pendingReads
    val hidden = hiddenIds?.let { post.id in it } ?: (post.isHidden == true)
    if (read == (post.isRead == true) && hidden == (post.isHidden == true)) post else post.copy(isRead = read, isHidden = hidden)
}
