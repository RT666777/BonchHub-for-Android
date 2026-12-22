package org.bonchhub.community.feature.messenger.ui.groups

import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.feature.messenger.data.MembersUnavailableException
import org.bonchhub.community.feature.messenger.domain.GroupMember
import org.bonchhub.community.feature.messenger.domain.GroupRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException
import kotlinx.coroutines.CancellationException

class GroupFailureTest {
    private fun kind(error: Throwable, operation: GroupOperation) = groupFailureOf(error, operation)?.kind

    @Test
    fun `409 is a full group while adding and a stale photo while setting one`() {
        assertEquals(GroupFailureKind.FULL, kind(ApiException(409), GroupOperation.ADD_MEMBERS))
        assertEquals(GroupFailureKind.PHOTO, kind(ApiException(409), GroupOperation.SET_AVATAR))
        assertEquals(GroupFailureKind.PHOTO, kind(ApiException(409), GroupOperation.CREATE))
    }

    @Test
    fun `404 is the member gone for an action on them, and the student gone otherwise`() {
        assertEquals(GroupFailureKind.MEMBER_GONE, kind(ApiException(404), GroupOperation.REMOVE_MEMBER))
        assertEquals(GroupFailureKind.NOT_A_MEMBER, kind(ApiException(404), GroupOperation.RENAME))
    }

    @Test
    fun `a refusal to add people keeps their ids, and no connection is offline`() {
        val failure = groupFailureOf(MembersUnavailableException(listOf("x")), GroupOperation.CREATE)!!
        assertEquals(GroupFailureKind.MEMBERS_UNAVAILABLE, failure.kind)
        assertEquals(listOf("x"), failure.unavailableUserIds)
        assertEquals(GroupFailureKind.OFFLINE, kind(IOException(), GroupOperation.LEAVE))
    }

    @Test
    fun `a cancellation says nothing`() {
        assertNull(groupFailureOf(CancellationException(), GroupOperation.LEAVE))
    }
}

class MemberActionsTest {
    private fun member(role: GroupRole, deleted: Boolean = false) = GroupMember(
        userId = "x", displayName = "X", firstName = "X", avatarUrl = null, emoji = null,
        role = role, isDeleted = deleted, isCurrent = true,
    )

    @Test
    fun `the owner manages roles and removes, an admin only removes members, a member nothing`() {
        assertEquals(
            listOf(MemberAction.OPEN_PROFILE, MemberAction.MAKE_ADMIN, MemberAction.TRANSFER, MemberAction.REMOVE),
            memberActions(member(GroupRole.MEMBER), GroupRole.OWNER, isMe = false),
        )
        assertEquals(
            listOf(MemberAction.OPEN_PROFILE, MemberAction.REVOKE_ADMIN, MemberAction.TRANSFER, MemberAction.REMOVE),
            memberActions(member(GroupRole.ADMIN), GroupRole.OWNER, isMe = false),
        )
        assertEquals(
            listOf(MemberAction.OPEN_PROFILE, MemberAction.REMOVE),
            memberActions(member(GroupRole.MEMBER), GroupRole.ADMIN, isMe = false),
        )
        assertEquals(emptyList<MemberAction>(), memberActions(member(GroupRole.ADMIN), GroupRole.ADMIN, isMe = false))
        assertEquals(emptyList<MemberAction>(), memberActions(member(GroupRole.MEMBER), GroupRole.MEMBER, isMe = false))
        assertEquals(emptyList<MemberAction>(), memberActions(member(GroupRole.MEMBER), GroupRole.OWNER, isMe = true))
    }
}
