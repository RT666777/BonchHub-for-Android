package org.bonchhub.community.core.network

import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileWireTest {
    private val profile = wirePayload(UserProfileDto.serializer(), "auth_me.json")

    @Test
    fun `the account response carries the two lines the form edits`() {
        assertEquals("Пишу это приложение", profile.description)
        assertEquals("на паре", profile.status)
        assertEquals("Саша", profile.firstName)
        assertEquals("Невский", profile.lastName)
    }

    @Test
    fun `the chosen name comes down with the profile, bare of its at`() {
        assertEquals("nevsky", profile.username)

        val none = wireJson.decodeFromString(
            UserProfileDto.serializer(),
            """{"userId":"u1","firstName":"Иван","lastName":"Петров"}""",
        )
        assertNull(none.username)
    }

    @Test
    fun `the halves of the name are read apart, not split back out of one string`() {
        assertEquals("Саша Невский", listOf(profile.firstName, profile.lastName).joinToString(" "))
    }

    @Test
    fun `an account with nothing written about it decodes rather than failing`() {
        val bare = wireJson.decodeFromString(
            UserProfileDto.serializer(),
            """{"userId":"u1","firstName":"Иван","lastName":"Петров"}""",
        )

        assertNull(bare.description)
        assertNull(bare.status)
        assertNull(bare.avatarUrl)
    }

    @Test
    fun `the edit names the student user_id, the way the writing endpoints spell it`() {
        val encoded = wireJson.encodeToString(
            UpdateProfileRequest.serializer(),
            UpdateProfileRequest(userId = "u1", status = "на паре"),
        )

        assertTrue(encoded, encoded.contains("\"user_id\":\"u1\""))
        assertTrue(encoded, !encoded.contains("userId"))
    }

    @Test
    fun `a field that did not change is left out of the body entirely`() {
        val encoded = wireJson.encodeToString(
            UpdateProfileRequest.serializer(),
            UpdateProfileRequest(userId = "u1", status = "на паре"),
        )

        assertEquals("""{"user_id":"u1","status":"на паре"}""", encoded)
    }

    @Test
    fun `a cleared paragraph is sent as empty, which is what clears the column`() {
        val encoded = wireJson.encodeToString(
            UpdateProfileRequest.serializer(),
            UpdateProfileRequest(userId = "u1", description = ""),
        )

        assertEquals("""{"user_id":"u1","description":""}""", encoded)
    }

    @Test
    fun `the upload answers with the photo's address and nothing the app acts on`() {
        val uploaded = wireJson.decodeFromString(
            AvatarUploadDto.serializer(),
            """{"status":"success","avatar_url":"https://api.example.test/get_media?file_path=media/avatars/a.jpg"}""",
        )

        assertEquals(
            "https://api.example.test/get_media?file_path=media/avatars/a.jpg",
            uploaded.avatarUrl,
        )
    }
}
