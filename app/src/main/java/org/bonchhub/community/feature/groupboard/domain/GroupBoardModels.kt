package org.bonchhub.community.feature.groupboard.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import java.time.Instant

@Immutable
data class GroupOverview(
    val group: GroupRef?,
    val role: String?,
    val subgroup: Int?,
    val staff: List<GroupStaff>,
    val memberCount: Int,
    val canPublish: Boolean,
    val canManageAssistants: Boolean,
    val maxAssistants: Int,
) {
    val isStaff: Boolean get() = canPublish
    val starosta: GroupStaff? get() = staff.firstOrNull { it.isStarosta }
    val assistants: List<GroupStaff> get() = staff.filterNot { it.isStarosta }

    companion object {
        val Empty = GroupOverview(
            group = null, role = null, subgroup = null, staff = emptyList(), memberCount = 0,
            canPublish = false, canManageAssistants = false, maxAssistants = DEFAULT_MAX_ASSISTANTS,
        )
    }
}

@Immutable
data class GroupRef(val id: Long, val name: String?)

@Immutable
data class GroupStaff(val userId: String, val name: String, val role: String, val source: String?) {
    val isStarosta: Boolean get() = role == GroupRole.STAROSTA
}

@Immutable
data class GroupMember(val userId: String, val name: String, val avatarUrl: String?, val role: String?) {
    val isAssistant: Boolean get() = role == GroupRole.ASSISTANT
    val isStarosta: Boolean get() = role == GroupRole.STAROSTA
}

object GroupRole {
    const val STAROSTA = "starosta"
    const val ASSISTANT = "assistant"
}

enum class GroupPostKind(val wireName: String) {
    HOMEWORK("homework"),

    ANNOUNCEMENT("announcement"),
    ;

    companion object {
        fun of(wire: String?): GroupPostKind? = entries.firstOrNull { it.wireName == wire }
    }
}

enum class GroupPostStatus(val wireName: String) {
    PUBLISHED("published"),

    PROPOSED("proposed"),
    REJECTED("rejected"),
    ;

    companion object {
        fun of(wire: String?): GroupPostStatus? = entries.firstOrNull { it.wireName == wire }
    }
}

@Immutable
data class GroupPerson(val userId: String, val name: String, val role: String?) {
    val firstName: String get() = name.trim().substringBefore(' ').ifEmpty { name }
}

@Immutable
data class GroupAttachment(
    val id: Long,
    val kind: String,
    val fileName: String,
    val size: Long,
    val mimeType: String?,
    val url: String,
    val previewUrl: String?,
    val width: Int?,
    val height: Int?,
) {
    val isPhoto: Boolean get() = kind == KIND_PHOTO

    companion object {
        const val KIND_PHOTO = "photo"
        const val KIND_FILE = "file"
    }
}

@Immutable
data class GroupPost(
    val id: Long,
    val clientId: String,
    val groupId: Long,
    val kind: GroupPostKind,
    val status: GroupPostStatus,
    val title: String,
    val body: String?,
    val subgroup: Int?,
    val lesson: TaskLessonLink?,
    val isImportant: Boolean,
    val expiresAt: Instant?,
    val author: GroupPerson?,
    val proposedBy: GroupPerson?,
    val attachments: List<GroupAttachment>,
    val isRead: Boolean,
    val isHidden: Boolean,
    val canEdit: Boolean,
    val canDelete: Boolean,
    val isMine: Boolean,
    val readCount: Int?,
    val audienceCount: Int?,
    val createdAt: Instant,
    val version: Int,
    val seq: Long,
) {
    val isAnnouncement: Boolean get() = kind == GroupPostKind.ANNOUNCEMENT
    val isHomework: Boolean get() = kind == GroupPostKind.HOMEWORK
    val isPublished: Boolean get() = status == GroupPostStatus.PUBLISHED

    fun isActive(now: Instant): Boolean = expiresAt?.let { it > now } ?: true

    val photos: List<GroupAttachment> get() = attachments.filter(GroupAttachment::isPhoto)
    val files: List<GroupAttachment> get() = attachments.filterNot(GroupAttachment::isPhoto)

    val bannerPreview: String get() = body?.trim()?.replace('\n', ' ').orEmpty()
}

@Immutable
data class GroupBoardState(
    val overview: GroupOverview?,
    val posts: Map<Long, GroupPost>,
    val isLoaded: Boolean,
) {
    val isAvailable: Boolean get() = overview?.group != null
    val isStaff: Boolean get() = overview?.isStaff == true

    companion object {
        val Unknown = GroupBoardState(overview = null, posts = emptyMap(), isLoaded = false)
    }
}

@Immutable
data class GroupMenuBadge(val unread: Int = 0, val proposals: Int = 0) {
    val total: Int get() = unread + proposals
}

object GroupBoardLimits {
    const val TITLE_MAX_LENGTH = 500
    const val BODY_MAX_LENGTH = 4000
    const val MAX_ATTACHMENTS = 10
    const val MAX_FILE_BYTES = 20L * 1024 * 1024
    const val MAX_SUBGROUP = 4

    const val MAX_EXPIRY_DAYS = 60L
}

private const val DEFAULT_MAX_ASSISTANTS = 2
