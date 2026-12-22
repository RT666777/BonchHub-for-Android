package org.bonchhub.community.feature.messenger.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class GroupsTest {
    private val strings = ServiceStrings(
        you = "Вы", youAccusative = "вас", and = "и",
        neutralCreated = "Группа создана", neutralAddedOne = "В группе новый участник",
        neutralAddedMany = "В группе новые участники", neutralRemoved = "Участник исключён",
        neutralLeft = "Участник вышел из группы", neutralTitleChanged = "Название изменено",
        neutralTitleChangedTo = "Новое название: «%1\$s»", neutralAvatarChanged = "Фото группы обновлено",
        neutralAvatarRemoved = "Фото группы удалено", neutralUnknown = "Изменение в группе",
        createdByMe = "%1\$s создали группу", createdByMeTitled = "%1\$s создали группу «%2\$s»",
        createdBy = "%1\$s создал(а) группу", createdByTitled = "%1\$s создал(а) группу «%2\$s»",
        addedByMe = "%1\$s добавили %2\$s", addedBy = "%1\$s добавил(а) %2\$s",
        removedByMe = "%1\$s исключили %2\$s", removedBy = "%1\$s исключил(а) %2\$s",
        leftMe = "%1\$s вышли из группы", left = "%1\$s вышел(ла) из группы",
        renamedByMe = "%1\$s изменили название на «%2\$s»", renamedBy = "%1\$s изменил(а) название на «%2\$s»",
        avatarChangedByMe = "%1\$s обновили фото группы", avatarChangedBy = "%1\$s обновил(а) фото группы",
        avatarRemovedByMe = "%1\$s удалили фото группы", avatarRemovedBy = "%1\$s удалил(а) фото группы",
    )

    private val names = mapOf("ivan" to "Иван Петров", "maria" to "Мария Сидорова", "petr" to "Пётр")

    private fun text(service: MessageService, actor: String, me: String = "me") =
        serviceMessageText(service, actor, me, strings) { names[it] }

    @Test
    fun `the author reads «Вы» and everyone else reads the name`() {
        val service = MessageService(ServiceAction.MEMBERS_ADDED, listOf("ivan"))
        assertEquals("Вы добавили Иван Петров", text(service, actor = "me"))
        assertEquals("Мария Сидорова добавил(а) Иван Петров", text(service, actor = "maria"))
    }

    @Test
    fun `being the one added reads «вас», first in the list`() {
        val service = MessageService(ServiceAction.MEMBERS_ADDED, listOf("maria", "me", "petr"))
        assertEquals("Иван Петров добавил(а) вас, Мария Сидорова и Пётр", text(service, actor = "ivan"))
    }

    @Test
    fun `one unnamed person makes the line impersonal rather than half-named`() {
        val service = MessageService(ServiceAction.MEMBERS_ADDED, listOf("ivan", "stranger"))
        assertEquals("В группе новые участники", text(service, actor = "maria"))
    }

    @Test
    fun `an actor nobody can name makes the whole line neutral`() {
        val service = MessageService(ServiceAction.TITLE_CHANGED, title = "Сети")
        assertEquals("Новое название: «Сети»", text(service, actor = "stranger"))
    }

    @Test
    fun `creating, renaming, leaving and the photo each have their own sentence`() {
        assertEquals("Вы создали группу «Курсовая»", text(MessageService(ServiceAction.GROUP_CREATED, title = "Курсовая"), "me"))
        assertEquals("Пётр создал(а) группу", text(MessageService(ServiceAction.GROUP_CREATED), "petr"))
        assertEquals("Пётр изменил(а) название на «A»", text(MessageService(ServiceAction.TITLE_CHANGED, title = "A"), "petr"))
        assertEquals("Вы вышли из группы", text(MessageService(ServiceAction.MEMBER_LEFT, listOf("me")), "me"))
        assertEquals("Пётр вышел(ла) из группы", text(MessageService(ServiceAction.MEMBER_LEFT, listOf("petr")), "petr"))
        assertEquals("Пётр обновил(а) фото группы", text(MessageService(ServiceAction.AVATAR_CHANGED), "petr"))
        assertEquals("Вы удалили фото группы", text(MessageService(ServiceAction.AVATAR_REMOVED), "me"))
    }

    @Test
    fun `an unknown action is a neutral line, not an error`() {
        assertEquals("Изменение в группе", text(MessageService(ServiceAction.UNKNOWN), "me"))
    }

    @Test
    fun `removing someone names them, and «вас» when it is the reader`() {
        assertEquals(
            "Иван Петров исключил(а) вас",
            text(MessageService(ServiceAction.MEMBER_REMOVED, listOf("me")), "ivan"),
        )
    }

    @Test
    fun `the role table is the server's`() {
        assertTrue(GroupRole.OWNER.canRemove(GroupRole.ADMIN))
        assertFalse(GroupRole.OWNER.canRemove(GroupRole.OWNER))
        assertTrue(GroupRole.ADMIN.canRemove(GroupRole.MEMBER))
        assertFalse(GroupRole.ADMIN.canRemove(GroupRole.ADMIN))
        assertFalse(GroupRole.MEMBER.canRemove(GroupRole.MEMBER))
        assertTrue(GroupRole.ADMIN.canEditInfo)
        assertFalse(GroupRole.MEMBER.canEditInfo)
        assertTrue(GroupRole.OWNER.canManageRoles)
        assertFalse(GroupRole.ADMIN.canManageRoles)
    }

    @Test
    fun `an unknown or absent role reads as an ordinary member`() {
        assertEquals(GroupRole.MEMBER, GroupRole.of("moderator"))
        assertEquals(GroupRole.MEMBER, GroupRole.of(null))
    }

    private fun message(from: String, isOutgoing: Boolean, service: MessageService? = null, deleted: Boolean = false) =
        ChatMessage(
            localId = "l", messageId = 1, chatId = 1, senderUserId = from, isOutgoing = isOutgoing,
            body = "x", sentAt = Instant.EPOCH, isEdited = false, isDeleted = deleted,
            deliveryState = DeliveryState.READ, service = service,
        )

    @Test
    fun `an admin deletes anybody's message, a member only their own, nobody a service line`() {
        val theirs = message("ivan", isOutgoing = false)
        assertTrue(canDeleteMessage(theirs, GroupRole.ADMIN))
        assertFalse(canDeleteMessage(theirs, GroupRole.MEMBER))
        assertFalse(canDeleteMessage(theirs, null))
        assertTrue(canDeleteMessage(message("me", isOutgoing = true), GroupRole.MEMBER))
        assertFalse(canDeleteMessage(message("ivan", false, MessageService(ServiceAction.GROUP_CREATED)), GroupRole.OWNER))
        assertFalse(canDeleteMessage(message("me", true, deleted = true), GroupRole.OWNER))
    }

    private fun member(id: String, role: GroupRole, current: Boolean = true) = GroupMember(
        userId = id, displayName = id, firstName = id, avatarUrl = null, emoji = null,
        role = role, isDeleted = false, isCurrent = current,
    )

    @Test
    fun `members are listed owner, admins, everyone else — each in joining order, former ones not at all`() {
        val members = listOf(
            member("a", GroupRole.MEMBER), member("b", GroupRole.ADMIN), member("c", GroupRole.OWNER),
            member("d", GroupRole.ADMIN), member("gone", GroupRole.MEMBER, current = false),
        )
        assertEquals(listOf("c", "b", "d", "a"), sortedGroupMembers(members).map { it.userId })
    }

    @Test
    fun `the heir is the longest-standing admin, else the longest-standing member`() {
        assertEquals("b", groupHeir(listOf(member("me", GroupRole.OWNER), member("a", GroupRole.MEMBER), member("b", GroupRole.ADMIN)), "me")?.userId)
        assertEquals("a", groupHeir(listOf(member("me", GroupRole.OWNER), member("a", GroupRole.MEMBER)), "me")?.userId)
        assertNull(groupHeir(listOf(member("me", GroupRole.OWNER)), "me"))
    }

    @Test
    fun `a title is measured as the server normalises it`() {
        assertEquals(3, GroupTitleRule.serverLength("  a   b  "))
        assertEquals(2, GroupTitleRule.serverLength("a\u0007b"))
        assertEquals(5, GroupTitleRule.serverLength("👨‍👩‍👧"))
        assertEquals(0, GroupTitleRule.serverLength("   "))
    }

    @Test
    fun `a long title is cut by whole characters to the server's limit`() {
        val long = "а".repeat(127) + "👨‍👩‍👧"
        val clamped = GroupTitleRule.clamped(long)
        assertEquals("а".repeat(127), clamped)
        assertEquals("коротко", GroupTitleRule.clamped("коротко"))
    }
}
