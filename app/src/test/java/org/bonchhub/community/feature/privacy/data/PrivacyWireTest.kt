package org.bonchhub.community.feature.privacy.data

import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyWireTest {
    private val settings = wirePayload(PrivacySettingsDto.serializer(), "auth_me.json").toDomain()

    @Test
    fun `the two flags are read out of the account response the rest of it is ignored`() {
        assertTrue(settings.isProfilePublic)
        assertFalse(settings.isListedInLeaderboards)
    }

    @Test
    fun `a missing flag is private, and a missing leaderboard flag is listed`() {
        val absent = wireJson.decodeFromString(PrivacySettingsDto.serializer(), "{}").toDomain()

        assertFalse(absent.isProfilePublic)
        assertTrue(absent.isListedInLeaderboards)
    }

    @Test
    fun `hiding the profile answers with the username it released`() {
        val hidden = wireJson.decodeFromString(
            PublicStatusDto.serializer(),
            """{"status":"success","message":"Public status updated to False","released_username":"artem"}""",
        )
        val shown = wireJson.decodeFromString(
            PublicStatusDto.serializer(),
            """{"status":"success","message":"Public status updated to True","released_username":null}""",
        )

        assertEquals("artem", hidden.releasedUsername)
        assertNull(shown.releasedUsername)
        assertNull(wireJson.decodeFromString(PublicStatusDto.serializer(), "{}").releasedUsername)
    }

    @Test
    fun `both writes spell the student user_id`() {
        val profile = wireJson.encodeToString(
            UpdatePublicStatusRequest.serializer(),
            UpdatePublicStatusRequest(userId = "u1", isPublic = false),
        )
        val leaderboard = wireJson.encodeToString(
            UpdateLeaderboardSettingRequest.serializer(),
            UpdateLeaderboardSettingRequest(userId = "u1", showInLeaderboards = true),
        )

        assertEquals("""{"user_id":"u1","is_public":false}""", profile)
        assertEquals("""{"user_id":"u1","show_in_leaderboards":true}""", leaderboard)
    }
}
