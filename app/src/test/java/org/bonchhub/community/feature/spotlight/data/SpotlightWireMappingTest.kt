package org.bonchhub.community.feature.spotlight.data

import org.bonchhub.community.feature.spotlight.domain.SpotlightAction
import org.bonchhub.community.feature.spotlight.domain.SpotlightAnswer
import org.bonchhub.community.feature.spotlight.domain.SpotlightFieldKind
import org.bonchhub.community.feature.spotlight.domain.SpotlightEvent
import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpotlightWireMappingTest {
    private val cards = wirePayload(PendingSpotlightsDto.serializer(), "spotlights_pending.json").toDomain()

    @Test
    fun `the server's order is kept and a card with nothing to read is dropped`() {
        assertEquals(listOf(7, 4), cards.map { it.id })
    }

    @Test
    fun `a card is read whole`() {
        val card = cards[0]

        assertEquals("launch", card.trigger)
        assertEquals("Новое", card.eyebrow)
        assertEquals("Знакомства уже в приложении", card.title)
        assertEquals("Находи людей из своего вуза.\n\nАнкета заполняется за минуту.", card.body)
        assertEquals("https://api.example.org/get_media?file_path=spotlights/3f2a.webp", card.imageUrl)
        assertEquals(SpotlightAction("Попробовать", "bonchhub://menu/dating"), card.action)
    }

    @Test
    fun `no photo, no button and no eyebrow are all absent rather than empty`() {
        val card = cards[1]

        assertEquals("tab:menu", card.trigger)
        assertNull(card.eyebrow)
        assertNull(card.imageUrl)
        assertNull(card.action)
    }

    @Test
    fun `the request names the platform and the version, which have no defaults to be left out`() {
        val body = wireJson.encodeToString(
            PendingSpotlightsRequest.serializer(),
            PendingSpotlightsRequest(platform = "android", appVersion = "1.0.38", features = SPOTLIGHT_FEATURES),
        )

        assertEquals("""{"platform":"android","appVersion":"1.0.38","features":["forms"]}""", body)
    }

    private val formCards = wirePayload(PendingSpotlightsDto.serializer(), "spotlights_pending_form.json").toDomain()

    @Test
    fun `a form is read with what the server filled in`() {
        val form = requireNotNull(formCards[0].form)

        assertEquals("Записаться", form.submitTitle)
        assertEquals("Вы в списке!", form.successTitle)
        assertNull(form.successBody)
        val email = form.fields[0]
        assertEquals(SpotlightFieldKind.EMAIL, email.kind)
        assertEquals("name@example.com", email.placeholder)
        assertEquals(true, email.required)
        assertEquals(SpotlightAnswer.Text("anna@example.com"), email.value)
        assertEquals(listOf("iPhone", "Android"), form.fields[1].options)
        assertEquals(SpotlightAnswer.Flag(true), form.fields.last().value)
    }

    @Test
    fun `an unknown kind is a line and a field without a key is dropped`() {
        val fields = requireNotNull(formCards[0].form).fields

        assertEquals(listOf("email", "device", "wish", "agree"), fields.map { it.key })
        assertEquals(SpotlightFieldKind.TEXT, fields[2].kind)
    }

    @Test
    fun `a form with nothing but a tick is no form, and the card keeps its cross`() {
        assertEquals(13, formCards[1].id)
        assertNull(formCards[1].form)
    }

    @Test
    fun `answers go as strings and booleans, with the platform and the version`() {
        val body = wireJson.encodeToString(
            SpotlightResponseRequest.serializer(),
            SpotlightResponseRequest(
                answers = mapOf(
                    "email" to SpotlightAnswer.Text("anna@example.com"),
                    "agree" to SpotlightAnswer.Flag(true),
                ).toWire(),
                platform = "android",
                appVersion = "1.0.38",
            ),
        )

        assertEquals(
            """{"answers":{"email":"anna@example.com","agree":true},"platform":"android","appVersion":"1.0.38"}""",
            body,
        )
    }

    @Test
    fun `an event goes under the server's word for it`() {
        val words = SpotlightEvent.entries.map {
            wireJson.encodeToString(SpotlightEventRequest.serializer(), SpotlightEventRequest(it))
        }

        assertEquals(
            listOf("""{"event":"shown"}""", """{"event":"dismissed"}""", """{"event":"action"}"""),
            words,
        )
    }
}
