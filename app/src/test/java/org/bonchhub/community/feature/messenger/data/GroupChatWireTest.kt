package org.bonchhub.community.feature.messenger.data

import org.bonchhub.community.feature.messenger.domain.GroupRole
import org.bonchhub.community.feature.messenger.domain.ServiceAction
import org.bonchhub.community.testing.wirePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupChatWireTest {
    private val viewer = "u-self"
    private val dto = wirePayload(ChatDto.serializer(), "messaging_group_chat.json")

    @Test
    fun `a group has no peer, whoever its other members are`() {
        val entity = dto.toEntity(viewer, chatId = 42)
        assertNull(entity.peerUserId)
        assertEquals("group", entity.chatType)
    }

    @Test
    fun `the header carries the title trimmed, the photo, the size, the role and the mute`() {
        val group = dto.toEntity(viewer, chatId = 42).group()!!
        assertEquals("ИКТ-2511 · курсовая", group.title)
        assertEquals(3, group.memberCount)
        assertEquals(GroupRole.ADMIN, group.viewerRole)
        assertEquals(9L, group.photo?.id)
        assertEquals("https://api.example/messaging/photos/9/thumbnail", group.photo?.thumbnailUrl)
        assertTrue(dto.toEntity(viewer, chatId = 42).isMuted)
    }

    @Test
    fun `members keep the server's order, and an unknown role reads as an ordinary member`() {
        val members = dto.memberEntities(viewer, chatId = 42).map { it.toDomain() }
        assertEquals(listOf("u-owner", "u-self", "u-gone"), members.map { it.userId })
        assertEquals(listOf(GroupRole.OWNER, GroupRole.ADMIN, GroupRole.MEMBER), members.map { it.role })
        assertEquals("Удалённый аккаунт", members[2].displayName)
        assertTrue(members[2].isDeleted)
        assertTrue(members.all { it.isCurrent })
    }

    @Test
    fun `a service message keeps its object whole, unknown fields included, and reads back`() {
        val entity = dto.lastMessage!!.toEntity(viewer)
        assertTrue(entity.serviceJson!!.contains("futureField"))
        val service = decodeService(entity.serviceJson)!!
        assertEquals(ServiceAction.MEMBERS_ADDED, service.action)
        assertEquals(listOf("u-self", "u-gone"), service.targetUserIds)
    }

    @Test
    fun `an action this build does not know is still a service message`() {
        val service = decodeService("""{"action":"pinned_message"}""")!!
        assertEquals(ServiceAction.UNKNOWN, service.action)
    }

    @Test
    fun `a row from the list names the group by its stand-in peer, never by a person`() {
        val summary = dto.toEntity(viewer, chatId = 42).let { chat ->
            org.bonchhub.community.feature.messenger.data.local.ChatListRow(
                chatId = chat.chatId, chatType = chat.chatType, title = chat.title,
                peerUserId = null, peerFirstName = null, peerLastName = null, peerAvatarUrl = null,
                peerStatus = null, peerEmojiId = null, peerIsDeleted = false, unreadCount = 2,
                updatedAt = chat.updatedAt, lastMessageId = null, lastSenderUserId = null, lastBody = null,
                lastSentAt = null, lastIsDeleted = null, lastReadAt = null, lastDeliveredAt = null,
                lastFailure = null, lastServiceJson = null, groupPhotoId = chat.groupPhotoId,
                groupPhotoThumbnailUrl = chat.groupPhotoThumbnailUrl, groupPhotoPreviewUrl = null,
                groupPhotoPlaceholder = null, memberCount = 3, viewerRole = "admin", isMuted = true,
            ).toDomain(viewer, mapOf("u-owner" to "Анна Иванова"))
        }
        assertEquals("group:42", summary.peer.userId)
        assertEquals("ИКТ-2511 · курсовая", summary.peer.displayName)
        assertTrue(summary.isGroup)
        assertEquals("Анна Иванова", summary.memberNames["u-owner"])
    }
}
