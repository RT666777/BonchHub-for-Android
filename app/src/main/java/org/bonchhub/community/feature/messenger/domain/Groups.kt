package org.bonchhub.community.feature.messenger.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.media.StatusEmoji
import java.text.BreakIterator

object MessengerCapabilities {
    const val GROUPS = "groups"

    val declared: List<String> = listOf(GROUPS)

    val queryValue: String = declared.joinToString(",")
}

const val GROUP_MAX_MEMBERS = 200

enum class GroupRole(val wireName: String) {
    OWNER("owner"),
    ADMIN("admin"),
    MEMBER("member"),
    ;

    val canEditInfo: Boolean get() = this != MEMBER

    val canManageRoles: Boolean get() = this == OWNER

    val canDeleteOthersMessages: Boolean get() = this != MEMBER

    fun canRemove(target: GroupRole): Boolean = when (this) {
        OWNER -> target != OWNER
        ADMIN -> target == MEMBER
        MEMBER -> false
    }

    companion object {
        fun of(wireName: String?): GroupRole = entries.firstOrNull { it.wireName == wireName } ?: MEMBER
    }
}

@Immutable
data class GroupPhoto(
    val id: Long,
    val thumbnailUrl: String,
    val previewUrl: String?,
    val placeholder: String?,
)

@Immutable
data class ChatGroup(
    val title: String,
    val photo: GroupPhoto?,
    val memberCount: Int,
    val viewerRole: GroupRole,
)

@Immutable
data class GroupMember(
    val userId: String,
    val displayName: String,
    val firstName: String,
    val avatarUrl: String?,
    val emoji: StatusEmoji?,
    val role: GroupRole,
    val isDeleted: Boolean,
    val isCurrent: Boolean,
)

fun sortedGroupMembers(members: List<GroupMember>): List<GroupMember> =
    members.filter { it.isCurrent }
        .withIndex()
        .sortedWith(compareBy({ it.value.role.ordinal }, { it.index }))
        .map { it.value }

fun groupHeir(members: List<GroupMember>, viewerId: String): GroupMember? {
    val others = members.filter { it.isCurrent && it.userId != viewerId }
    return others.firstOrNull { it.role == GroupRole.ADMIN } ?: others.firstOrNull()
}

fun canDeleteMessage(message: ChatMessage, viewerRole: GroupRole?): Boolean = when {
    message.isDeleted || message.service != null -> false
    message.isOutgoing -> true
    else -> viewerRole?.canDeleteOthersMessages == true
}

fun shortNameOf(displayName: String): String =
    displayName.trim().split(' ').firstOrNull { it.isNotEmpty() } ?: displayName

@Immutable
data class MessageService(
    val action: ServiceAction,
    val targetUserIds: List<String> = emptyList(),
    val title: String? = null,
    val photo: GroupPhoto? = null,
)

enum class ServiceAction(val wireName: String?) {
    GROUP_CREATED("group_created"),
    MEMBERS_ADDED("members_added"),
    MEMBER_REMOVED("member_removed"),
    MEMBER_LEFT("member_left"),
    TITLE_CHANGED("title_changed"),
    AVATAR_CHANGED("avatar_changed"),
    AVATAR_REMOVED("avatar_removed"),

    UNKNOWN(null),
    ;

    companion object {
        fun of(wireName: String?): ServiceAction =
            entries.firstOrNull { it.wireName != null && it.wireName == wireName } ?: UNKNOWN
    }
}

data class ServiceStrings(
    val you: String,
    val youAccusative: String,
    val and: String,
    val neutralCreated: String,
    val neutralAddedOne: String,
    val neutralAddedMany: String,
    val neutralRemoved: String,
    val neutralLeft: String,
    val neutralTitleChanged: String,
    val neutralTitleChangedTo: String,
    val neutralAvatarChanged: String,
    val neutralAvatarRemoved: String,
    val neutralUnknown: String,
    val createdByMe: String,
    val createdByMeTitled: String,
    val createdBy: String,
    val createdByTitled: String,
    val addedByMe: String,
    val addedBy: String,
    val removedByMe: String,
    val removedBy: String,
    val leftMe: String,
    val left: String,
    val renamedByMe: String,
    val renamedBy: String,
    val avatarChangedByMe: String,
    val avatarChangedBy: String,
    val avatarRemovedByMe: String,
    val avatarRemovedBy: String,
)

fun neutralServiceText(service: MessageService, strings: ServiceStrings): String = when (service.action) {
    ServiceAction.GROUP_CREATED -> strings.neutralCreated
    ServiceAction.MEMBERS_ADDED ->
        if (service.targetUserIds.size > 1) strings.neutralAddedMany else strings.neutralAddedOne
    ServiceAction.MEMBER_REMOVED -> strings.neutralRemoved
    ServiceAction.MEMBER_LEFT -> strings.neutralLeft
    ServiceAction.TITLE_CHANGED -> service.title?.let { strings.neutralTitleChangedTo.format(it) }
        ?: strings.neutralTitleChanged
    ServiceAction.AVATAR_CHANGED -> strings.neutralAvatarChanged
    ServiceAction.AVATAR_REMOVED -> strings.neutralAvatarRemoved
    ServiceAction.UNKNOWN -> strings.neutralUnknown
}

fun serviceMessageText(
    service: MessageService,
    actorUserId: String,
    currentUserId: String?,
    strings: ServiceStrings,
    name: (String) -> String?,
): String {
    val isMine = actorUserId == currentUserId
    val actor = if (isMine) strings.you else name(actorUserId) ?: return neutralServiceText(service, strings)

    val targets = service.targetUserIds
    val includesMe = currentUserId != null && currentUserId in targets
    val named = buildList {
        if (includesMe) add(strings.youAccusative)
        targets.filter { it != currentUserId }.mapNotNullTo(this) { name(it) }
    }
    val whom = if (named.isNotEmpty() && named.size == targets.size) joinNames(named, strings.and) else null

    fun pick(mine: String, theirs: String) = if (isMine) mine else theirs

    return when (service.action) {
        ServiceAction.GROUP_CREATED -> service.title
            ?.let { pick(strings.createdByMeTitled, strings.createdByTitled).format(actor, it) }
            ?: pick(strings.createdByMe, strings.createdBy).format(actor)
        ServiceAction.MEMBERS_ADDED -> whom?.let { pick(strings.addedByMe, strings.addedBy).format(actor, it) }
            ?: neutralServiceText(service, strings)
        ServiceAction.MEMBER_REMOVED -> whom?.let { pick(strings.removedByMe, strings.removedBy).format(actor, it) }
            ?: neutralServiceText(service, strings)
        ServiceAction.MEMBER_LEFT -> pick(strings.leftMe, strings.left).format(actor)
        ServiceAction.TITLE_CHANGED -> service.title
            ?.let { pick(strings.renamedByMe, strings.renamedBy).format(actor, it) }
            ?: neutralServiceText(service, strings)
        ServiceAction.AVATAR_CHANGED -> pick(strings.avatarChangedByMe, strings.avatarChangedBy).format(actor)
        ServiceAction.AVATAR_REMOVED -> pick(strings.avatarRemovedByMe, strings.avatarRemovedBy).format(actor)
        ServiceAction.UNKNOWN -> neutralServiceText(service, strings)
    }
}

fun joinNames(names: List<String>, and: String): String = when (names.size) {
    0 -> ""
    1 -> names[0]
    else -> names.dropLast(1).joinToString(", ") + " $and " + names.last()
}

object GroupTitleRule {
    const val MAX_LENGTH = 128

    fun serverLength(title: String): Int {
        var count = 0
        var pendingSpace = false
        var index = 0
        while (index < title.length) {
            val codePoint = title.codePointAt(index)
            index += Character.charCount(codePoint)
            if (Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)) {
                pendingSpace = count > 0
                continue
            }
            if (!isKept(codePoint)) continue
            if (pendingSpace) count += 1
            pendingSpace = false
            count += 1
        }
        return count
    }

    fun clamped(title: String): String {
        if (serverLength(title) <= MAX_LENGTH) return title
        val breaks = BreakIterator.getCharacterInstance()
        breaks.setText(title)
        var end = breaks.last()
        var result = title
        while (end > 0 && serverLength(result) > MAX_LENGTH) {
            end = breaks.previous()
            if (end == BreakIterator.DONE) return ""
            result = title.substring(0, end)
        }
        return result
    }

    private fun isKept(codePoint: Int): Boolean {
        if (codePoint == 0x200C || codePoint == 0x200D || codePoint in 0xE0020..0xE007F) return true
        return when (Character.getType(codePoint).toByte()) {
            Character.CONTROL,
            Character.FORMAT,
            Character.SURROGATE,
            Character.PRIVATE_USE,
            Character.UNASSIGNED,
            Character.LINE_SEPARATOR,
            Character.PARAGRAPH_SEPARATOR,
            Character.SPACE_SEPARATOR,
            -> false
            else -> true
        }
    }
}
