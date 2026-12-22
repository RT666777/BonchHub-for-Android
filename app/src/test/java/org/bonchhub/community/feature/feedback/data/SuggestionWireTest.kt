package org.bonchhub.community.feature.feedback.data

import org.bonchhub.community.testing.wireJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestionWireTest {
    private val encoded = wireJson.encodeToString(
        SuggestionRequest.serializer(),
        SuggestionRequest(
            userId = "00000000000000000000000000000001",
            text = "Расписание мигает при смене недели",
            images = listOf("data:image/jpeg;base64,/9j/4AAQ"),
        ),
    )

    @Test
    fun `the author is user_id, the way the personal endpoints spell it`() {
        assertTrue(encoded, encoded.contains("\"user_id\":\"00000000000000000000000000000001\""))
        assertTrue(encoded, !encoded.contains("userId"))
    }

    @Test
    fun `a screenshot travels as a data URL, prefix and all`() {
        assertTrue(encoded, encoded.contains("\"images\":[\"data:image/jpeg;base64,/9j/4AAQ\"]"))
    }

    @Test
    fun `a suggestion with nothing attached leaves the list out entirely`() {
        val withoutImages = wireJson.encodeToString(
            SuggestionRequest.serializer(),
            SuggestionRequest(userId = "u1", text = "Мелочь, но неудобно"),
        )

        assertEquals("""{"user_id":"u1","text":"Мелочь, но неудобно"}""", withoutImages)
    }

    @Test
    fun `videos travel as the ids of uploads made beforehand`() {
        val withVideos = wireJson.encodeToString(
            SuggestionRequest.serializer(),
            SuggestionRequest(userId = "u1", text = "Карта дёргается", videos = listOf(12L, 7L)),
        )
        assertEquals("""{"user_id":"u1","text":"Карта дёргается","videos":[12,7]}""", withVideos)
    }

    @Test
    fun `the device travels as a snake_case client block`() {
        val withClient = wireJson.encodeToString(
            SuggestionRequest.serializer(),
            SuggestionRequest(
                userId = "u1",
                text = "Карта не открывается",
                client = SuggestionClientInfo(
                    platform = "android",
                    appVersion = "1.0.23",
                    appBuild = "24",
                    osVersion = "15",
                    deviceModel = "Google Pixel 8",
                ),
            ),
        )

        assertTrue(
            withClient,
            withClient.contains(
                "\"client\":{\"platform\":\"android\",\"app_version\":\"1.0.23\"," +
                    "\"app_build\":\"24\",\"os_version\":\"15\",\"device_model\":\"Google Pixel 8\"}",
            ),
        )
    }
}
