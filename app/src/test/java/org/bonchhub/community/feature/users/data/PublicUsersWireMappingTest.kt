package org.bonchhub.community.feature.users.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.media.StatusEmoji
import org.bonchhub.community.feature.academicinfo.domain.AcademicEntry
import org.bonchhub.community.feature.academicinfo.domain.AcademicField
import org.bonchhub.community.testing.wirePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicUsersWireMappingTest {
    private val page = wirePayload(PublicUsersPageDto.serializer(), "public_users.json")

    private val users = page.toDomain(excluding = null).users

    @Test
    fun `a name is joined from two camelCase halves`() {
        assertEquals("Аркадий Белов", users[0].displayName)
    }

    @Test
    fun `half a name keeps the half it has, without a trailing space`() {
        assertEquals("Марина", users[1].displayName)
    }

    @Test
    fun `an account with no name at all is still called something`() {
        assertEquals("Пользователь", users[2].displayName)
    }

    @Test
    fun `the name a student chose comes down with the row, and most rows have none`() {
        assertEquals("arkadiy_b", users[0].username)
        assertNull(users[1].username)
    }

    @Test
    fun `the avatar arrives as an absolute url and is carried through`() {
        assertEquals(
            "https://api.example.test/get_media?file_path=media/avatars/3f8c1d0a9b2e4c75.jpg",
            users[0].avatarUrl,
        )
        assertNull(users[1].avatarUrl)
    }

    @Test
    fun `a unicode emoji_id is a glyph`() {
        assertEquals(StatusEmoji.Unicode("🎧"), users[0].emoji)
    }

    @Test
    fun `an uploaded emoji_id is a url under the media endpoint`() {
        val emoji = users[1].emoji

        assertTrue("expected a custom emoji, got $emoji", emoji is StatusEmoji.Custom)
        val url = (emoji as StatusEmoji.Custom).url
        assertTrue(
            "unexpected url $url",
            url.endsWith(
                "/get_media?file_path=media/statuses/" +
                    "9d2f4b6ac81e05374fb92c6d8e1a03f57b4c9d20e63a8f157c04b9e2d6a3f810.png",
            ),
        )
        assertTrue(url.startsWith(BuildConfig.BASE_URL))
        assertFalse(url.removePrefix("https://").removePrefix("http://").contains("//"))
    }

    @Test
    fun `a profile with no badge has none`() {
        assertNull(users[2].emoji)
    }

    @Test
    fun `roles keep the registry's name, and an unknown one keeps its id`() {
        val roles = users[1].roles

        assertEquals(listOf("Модератор", "beta_tester"), roles.map { it.name })
        assertEquals(users[1].emoji, roles[0].emoji)
        assertNull(roles[1].emoji)
    }

    @Test
    fun `the viewer is dropped from the page but the page count is not touched`() {
        val withoutSelf = page.toDomain(excluding = "c41b7e5d6a08492fb3d1c8e07a5f6b2d")

        assertEquals(2, withoutSelf.users.size)
        assertFalse(withoutSelf.users.any { it.displayName == "Марина" })
        assertTrue(withoutSelf.hasMore)
    }

    @Test
    fun `study information comes in display order, with what the cabinet lost left out`() {
        assertEquals(
            listOf(AcademicEntry(AcademicField.GROUP, "ИКПИ-21"), AcademicEntry(AcademicField.COURSE, "3")),
            users[0].academic,
        )
    }

    @Test
    fun `a profile that shows no study information has none, and an older answer decodes`() {
        assertTrue(users[1].academic.isEmpty())
        assertTrue(users[2].academic.isEmpty())
    }
}
