package org.bonchhub.community.core.account

import org.bonchhub.community.core.media.StatusEmoji
import org.bonchhub.community.core.network.UserProfileDto
import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkedAccountTest {
    @Test
    fun `the badge and the roles come down with the account`() {
        val profile = wirePayload(UserProfileDto.serializer(), "auth_me.json")

        assertEquals("👨‍💻", profile.emojiId)
        assertEquals(listOf("Разработчик"), profile.roles?.map { it.name })
        assertNull(profile.badges)
    }

    @Test
    fun `an account with no roles is sent null, and that is no roles`() {
        val profile = wireJson.decodeFromString(
            UserProfileDto.serializer(),
            """{"userId":"u1","roles":null,"badges":null,"emoji_id":null}""",
        )
        assertTrue(profile.roles.orEmpty().isEmpty())
        assertNull(profile.emojiId)
    }

    @Test
    fun `a badge one of the student's roles carries is that role's`() {
        val developer = StatusEmoji.Unicode("👨‍💻")
        val account = account(
            emoji = developer,
            roles = listOf(AccountRole("developer", "Разработчик", developer)),
        )
        assertEquals("Разработчик", account.badgeRoleName)
    }

    @Test
    fun `a badge no role carries was chosen by the student`() {
        val account = account(
            emoji = StatusEmoji.Unicode("🎧"),
            roles = listOf(AccountRole("developer", "Разработчик", StatusEmoji.Unicode("👨‍💻"))),
        )
        assertNull(account.badgeRoleName)
        assertNull(account(emoji = null, roles = emptyList()).badgeRoleName)
    }

    private fun account(emoji: StatusEmoji?, roles: List<AccountRole>) = LinkedAccount(
        userId = "u1",
        firstName = "Саша",
        lastName = "Невский",
        displayName = "Саша Невский",
        emoji = emoji,
        roles = roles,
    )
}
