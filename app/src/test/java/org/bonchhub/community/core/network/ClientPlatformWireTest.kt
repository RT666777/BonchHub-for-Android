package org.bonchhub.community.core.network

import org.bonchhub.community.core.appentry.AppEntryRequest
import org.bonchhub.community.core.notifications.push.SaveDeviceTokenRequest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class ClientPlatformWireTest {
    private val json: Json = NetworkModule.provideJson()

    @Test
    fun `registering for push states the platform the server routes on`() {
        val body = SaveDeviceTokenRequest(
            userId = "u-1",
            deviceToken = "f".repeat(140),
            platform = CLIENT_PLATFORM,
        )

        assertEquals("android", body.encoded()["platform"]?.jsonPrimitive?.content)
    }

    @Test
    fun `signing in states the platform the session is labelled with`() {
        val body = LkLoginRequest(
            login = "student",
            password = "secret",
            deviceLabel = "Pixel 8",
            platform = CLIENT_PLATFORM,
        )

        assertEquals("android", body.encoded()["platform"]?.jsonPrimitive?.content)
    }

    @Test
    fun `the daily ping states the platform it is counted as`() {
        val body = AppEntryRequest(
            installationId = "install-1",
            userId = null,
            platform = CLIENT_PLATFORM,
            appVersion = "1.0.2",
        )

        assertEquals("android", body.encoded()["platform"]?.jsonPrimitive?.content)
    }

    private inline fun <reified T> T.encoded() =
        json.parseToJsonElement(json.encodeToString(this)).jsonObject
}
