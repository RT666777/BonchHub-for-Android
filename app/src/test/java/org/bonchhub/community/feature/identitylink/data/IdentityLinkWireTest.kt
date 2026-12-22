package org.bonchhub.community.feature.identitylink.data

import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IdentityLinkWireTest {
    private val confirmation =
        wirePayload(IdentityLinkRequestDto.serializer(), "identity_link_request.json").toDomain()

    @Test
    fun `the window's own words come from the response, not from this build`() {
        assertEquals("Розыгрыши", confirmation.clientTitle)
        assertEquals("имя, фамилию и группу", confirmation.scopeSummary)
    }

    @Test
    fun `the identity is drawn the way the register spells it`() {
        assertEquals("Невский Саша", confirmation.student.displayName)
        assertEquals("ИСТ-2522", confirmation.student.groupName)
    }

    @Test
    fun `the account on the other side is named, so it can be recognised as somebody else's`() {
        assertEquals("@nevsky", confirmation.subjectLabel)
    }

    @Test
    fun `only a web address is kept to return to`() {
        assertEquals("https://t.me/bonch_hub_bot/giveaway", confirmation.returnUrl)

        val hostile = wireJson.decodeFromString(
            IdentityLinkRequestDto.serializer(),
            """{"client_title":"X","scope_summary":"y","return_url":"bonchhub://link/whatever"}""",
        )
        assertNull(hostile.toDomain().returnUrl)
    }

    @Test
    fun `the identifiers the asking service needs are never held by this app`() {
        val raw = IdentityLinkRequestDto.serializer().descriptor
        val declared = (0 until raw.elementsCount).map(raw::getElementName)

        assertTrue(declared.toString(), "student_key" !in declared)
        assertTrue(declared.toString(), "subject_ref" !in declared)
    }

    @Test
    fun `a student with no group decodes rather than failing`() {
        val bare = wireJson.decodeFromString(
            IdentityLinkRequestDto.serializer(),
            """{"client_title":"Розыгрыши","scope_summary":"имя и фамилию","student":{"first_name":"Иван","last_name":"Петров"}}""",
        ).toDomain()

        assertNull(bare.student.groupName)
        assertNull(bare.subjectLabel)
        assertNull(bare.returnUrl)
        assertEquals("Петров Иван", bare.student.displayName)
    }
}
