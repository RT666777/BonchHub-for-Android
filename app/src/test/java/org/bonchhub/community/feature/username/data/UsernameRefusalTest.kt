package org.bonchhub.community.feature.username.data

import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.feature.username.domain.UsernameRefusal
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class UsernameRefusalTest {
    @Test
    fun `taken is the one refusal that belongs under the field`() {
        assertEquals(
            UsernameRefusal.Taken,
            refusal(409, "taken", "Это имя пользователя занято."),
        )
    }

    @Test
    fun `a format the server knows and this build does not is quoted`() {
        val refusal = refusal(422, "invalid_format", "Это имя занято.")
        assertEquals(UsernameRefusal.InvalidFormat("Это имя занято."), refusal)
    }

    @Test
    fun `a hidden profile is a refusal with an action behind it rather than a sentence`() {
        assertEquals(
            UsernameRefusal.ProfilePrivate,
            refusal(409, "profile_private", "Имя пользователя доступно только публичному профилю."),
        )
    }

    @Test
    fun `a code this build does not know is quoted rather than guessed at`() {
        assertEquals(
            UsernameRefusal.Refused("Профиль заморожен."),
            refusal(409, "frozen", "Профиль заморожен."),
        )
    }

    @Test
    fun `a refusal with no code at all speaks for itself instead of being quoted`() {
        assertEquals(
            UsernameRefusal.Unavailable,
            ApiException(statusCode = 401, serverMessage = "Not authenticated").toRefusal(),
        )
        assertEquals(UsernameRefusal.Unavailable, ApiException(statusCode = 500).toRefusal())
    }

    private fun refusal(status: Int, code: String, message: String): UsernameRefusal {
        val detail = """{"code":"$code","message":"$message"}"""
        return ApiException(
            statusCode = status,
            code = code,
            serverMessage = message,
            detail = Json.parseToJsonElement(detail) as JsonObject,
        ).toRefusal()
    }
}
