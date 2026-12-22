package org.bonchhub.community.feature.users.domain

import org.bonchhub.community.core.media.StatusEmoji
import org.bonchhub.community.core.media.statusEmojiOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PublicUserBadgeTest {
    @Test
    fun `a badge a role also carries came from that role`() {
        val moderator = role("moderator", "Модератор", StatusEmoji.Unicode("🛡"))
        val user = user(emoji = StatusEmoji.Unicode("🛡"), roles = listOf(moderator))

        assertEquals(moderator, user.badgeRole())
    }

    @Test
    fun `a badge no role carries is the student's own`() {
        val user = user(
            emoji = StatusEmoji.Unicode("🎧"),
            roles = listOf(role("moderator", "Модератор", StatusEmoji.Unicode("🛡"))),
        )

        assertNull(user.badgeRole())
    }

    @Test
    fun `an uploaded badge is matched by the image it resolves to`() {
        val file = "9d2f4b6ac81e0537.png"
        val designer = role("designer", "Дизайнер", statusEmojiOf(file))
        val user = user(
            emoji = statusEmojiOf(file),
            roles = listOf(designer),
        )

        assertEquals(designer, user.badgeRole())
    }

    @Test
    fun `a role without a badge is not the answer for a student without one`() {
        val user = user(emoji = null, roles = listOf(role("beta_tester", "beta_tester", emoji = null)))

        assertNull(user.badgeRole())
    }

    @Test
    fun `the first matching role wins when two carry the same badge`() {
        val first = role("moderator", "Модератор", StatusEmoji.Unicode("🛡"))
        val second = role("admin", "Администратор", StatusEmoji.Unicode("🛡"))
        val user = user(emoji = StatusEmoji.Unicode("🛡"), roles = listOf(first, second))

        assertEquals(first, user.badgeRole())
    }

    private fun user(emoji: StatusEmoji?, roles: List<PublicUserRole>) = PublicUser(
        userId = "3f8c1d0a9b2e4c7581a6d3f0e5b74c29",
        displayName = "Аркадий Белов",
        firstName = "Аркадий",
        lastName = "Белов",
        status = null,
        about = null,
        avatarUrl = null,
        emoji = emoji,
        badges = emptyList(),
        roles = roles,
    )

    private fun role(id: String, name: String, emoji: StatusEmoji?) =
        PublicUserRole(id = id, name = name, emoji = emoji)
}
