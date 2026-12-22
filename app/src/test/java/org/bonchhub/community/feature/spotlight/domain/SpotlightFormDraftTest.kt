package org.bonchhub.community.feature.spotlight.domain

import org.bonchhub.community.core.network.ApiException
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SpotlightFormDraftTest {
    private val email = field("email", SpotlightFieldKind.EMAIL, required = true)
    private val device = field("device", SpotlightFieldKind.CHOICE, required = true, options = listOf("iPhone", "Android"))
    private val phone = field("phone", SpotlightFieldKind.PHONE)
    private val note = field("note", SpotlightFieldKind.LONG_TEXT)
    private val agree = field("agree", SpotlightFieldKind.CONSENT, required = true)
    private val form = SpotlightForm(listOf(email, device, phone, note, agree), null, null, null)

    @Test
    fun `the draft starts from what the server filled in, and an option since removed chooses nothing`() {
        val draft = SpotlightFormDraft.of(
            form.copy(
                fields = listOf(
                    email.copy(value = SpotlightAnswer.Text("anna@example.com")),
                    device.copy(value = SpotlightAnswer.Text("Windows Phone")),
                    agree.copy(value = SpotlightAnswer.Flag(true)),
                ),
            ),
        )

        assertEquals("anna@example.com", draft.text("email"))
        assertEquals("", draft.text("device"))
        assertTrue(draft.flag("agree"))
        assertFalse(draft.hasUnsentChanges)
    }

    @Test
    fun `typing guards the sheet until the form is sent`() {
        val typed = SpotlightFormDraft.of(form).withText("email", "a")
        assertTrue(typed.hasUnsentChanges)

        assertFalse(typed.withText("email", "").hasUnsentChanges)
        assertFalse(typed.copy(phase = SpotlightFormDraft.Phase.SENT).hasUnsentChanges)
    }

    @Test
    fun `leaving a filled field with a typo lights it, leaving an empty one does not`() {
        val draft = SpotlightFormDraft.of(form)

        assertTrue(draft.leave("email").errors.isEmpty())
        assertEquals(
            SpotlightFieldError.Rule(SpotlightFieldProblem.EMAIL_TYPO),
            draft.withText("email", "anna@example").leave("email").errors["email"],
        )
    }

    @Test
    fun `after a try an empty required field is scolded on leaving too`() {
        val tried = SpotlightFormDraft.of(form).submitted().draft.withText("email", "")
        val cleared = tried.copy(errors = emptyMap())

        assertEquals(
            SpotlightFieldError.Rule(SpotlightFieldProblem.EMAIL_REQUIRED),
            cleared.leave("email").errors["email"],
        )
    }

    @Test
    fun `a send with problems lights every one, points at the first and counts a refusal`() {
        val submission = SpotlightFormDraft.of(form).withText("phone", "12").submitted()

        assertEquals("email", submission.firstProblem)
        assertEquals(SpotlightFormDraft.Phase.EDITING, submission.draft.phase)
        assertEquals(1, submission.draft.rejections)
        assertEquals(
            mapOf(
                "email" to SpotlightFieldError.Rule(SpotlightFieldProblem.EMAIL_REQUIRED),
                "device" to SpotlightFieldError.Rule(SpotlightFieldProblem.CHOICE_REQUIRED),
                "phone" to SpotlightFieldError.Rule(SpotlightFieldProblem.PHONE_TYPO),
                "agree" to SpotlightFieldError.Rule(SpotlightFieldProblem.CONSENT_REQUIRED),
            ),
            submission.draft.errors,
        )
    }

    @Test
    fun `editing a field clears its line and the refusal above the button`() {
        val refused = filled().submitted().draft.rejected(SpotlightRefusal.Offline).draft
            .let { it.copy(errors = mapOf("email" to SpotlightFieldError.Rule(SpotlightFieldProblem.EMAIL_TYPO))) }

        val edited = refused.withText("email", "anna@example.com")

        assertNull(edited.errors["email"])
        assertNull(edited.generalError)
    }

    @Test
    fun `a clean form goes to sending, and answers leave out what was not filled`() {
        val submission = filled().withText("note", "  \n  ").submitted()

        assertNull(submission.firstProblem)
        assertEquals(SpotlightFormDraft.Phase.SENDING, submission.draft.phase)
        assertEquals(
            mapOf(
                "email" to SpotlightAnswer.Text("anna@example.org"),
                "device" to SpotlightAnswer.Text("Android"),
                "agree" to SpotlightAnswer.Flag(true),
            ),
            submission.draft.answers(),
        )
    }

    @Test
    fun `nothing changes while sending`() {
        val sending = filled().submitted().draft

        assertEquals(sending, sending.withText("email", "x").toggle("agree").select("device", "iPhone"))
    }

    @Test
    fun `the server's refusal by field stands under that field`() {
        val sending = filled().submitted().draft

        val rejected = sending.rejected(SpotlightRefusal.Server("Похоже, в адресе почты опечатка.", field = "email"))

        assertEquals("email", rejected.firstProblem)
        assertEquals(SpotlightFormDraft.Phase.EDITING, rejected.draft.phase)
        assertEquals(SpotlightFieldError.Server("Похоже, в адресе почты опечатка."), rejected.draft.errors["email"])
        assertNull(rejected.draft.generalError)
    }

    @Test
    fun `a refusal naming a field this form lacks goes above the button`() {
        val refusal = SpotlightRefusal.Server("Такого поля в форме нет", field = "ghost")

        val rejected = filled().submitted().draft.rejected(refusal)

        assertNull(rejected.firstProblem)
        assertEquals(refusal, rejected.draft.generalError)
    }

    @Test
    fun `choosing the chosen option lets it go`() {
        val chosen = SpotlightFormDraft.of(form).select("device", "iPhone")

        assertEquals("iPhone", chosen.text("device"))
        assertEquals("", chosen.select("device", "iPhone").text("device"))
    }

    @Test
    fun `a restored draft keeps its answers and whether it had gone`() {
        val restored = SpotlightFormDraft.of(form).restored(
            texts = mapOf("email" to "anna@example.org", "ghost" to "x"),
            flags = mapOf("agree" to true),
            sent = true,
        )

        assertEquals("anna@example.org", restored.text("email"))
        assertFalse("ghost" in restored.texts)
        assertTrue(restored.flag("agree"))
        assertEquals(SpotlightFormDraft.Phase.SENT, restored.phase)
    }

    @Test
    fun `an e-mail is the server's — a dot in the domain and a zone of two`() {
        assertTrue(isEmailAddress("a@b.co"))
        assertTrue(isEmailAddress("имя@почта.рф"))
        assertFalse(isEmailAddress("a@b.c"))
        assertFalse(isEmailAddress("a@b"))
        assertFalse(isEmailAddress("a@@b.co"))
        assertFalse(isEmailAddress("@b.co"))
        assertFalse(isEmailAddress("${"a".repeat(65)}@b.co"))
    }

    @Test
    fun `an e-mail is sent without a single space`() {
        assertEquals("anna@example.org", cleanedAnswer(" anna @example .org ", SpotlightFieldKind.EMAIL))
    }

    @Test
    fun `a phone is six to fifteen digits, a plus only at the start`() {
        assertTrue(isPhoneNumber("+7 (900) 000-00-00"))
        assertTrue(isPhoneNumber("123456"))
        assertFalse(isPhoneNumber("12345"))
        assertFalse(isPhoneNumber("1234567890123456"))
        assertFalse(isPhoneNumber("7+900000000"))
        assertFalse(isPhoneNumber("8 900 000 00 00 доб"))
    }

    @Test
    fun `a line folds its runs of spaces, several lines are only trimmed`() {
        assertEquals("Анна Петрова", cleanedAnswer("  Анна \t  Петрова ", SpotlightFieldKind.TEXT))
        assertEquals("раз\n\nдва", cleanedAnswer("\n раз\n\nдва  ", SpotlightFieldKind.LONG_TEXT))
    }

    @Test
    fun `length is counted in code points, as the server's len`() {
        val line = field("name", SpotlightFieldKind.TEXT)

        assertNull(fieldProblem(line, "😀".repeat(200), null))
        assertEquals(SpotlightFieldProblem.TOO_LONG, fieldProblem(line, "😀".repeat(201), null))
    }

    @Test
    fun `an empty optional field is no problem`() {
        assertNull(fieldProblem(phone, "   ", null))
        assertNull(fieldProblem(field("ok", SpotlightFieldKind.CONSENT), "", false))
    }

    @Test
    fun `the server's sentence is quoted only when it came with a code`() {
        val withField = ApiException(
            400,
            code = "invalid_email",
            serverMessage = "Похоже, в адресе почты опечатка.",
            detail = buildJsonObject { put("field", JsonPrimitive("email")) },
        )

        assertEquals(
            SpotlightRefusal.Server("Похоже, в адресе почты опечатка.", "email"),
            spotlightRefusalOf(withField),
        )
        assertEquals(SpotlightRefusal.SignedOut, spotlightRefusalOf(ApiException(401, serverMessage = "Not authenticated")))
    }

    @Test
    fun `a card that lost its form says the form is closed`() {
        assertEquals(
            SpotlightRefusal.FormClosed,
            spotlightRefusalOf(ApiException(409, code = "no_form", serverMessage = "У карточки нет формы.")),
        )
        assertEquals(SpotlightRefusal.FormClosed, spotlightRefusalOf(ApiException(404)))
    }

    @Test
    fun `the server down and no network are told apart`() {
        assertEquals(SpotlightRefusal.ServerDown, spotlightRefusalOf(ApiException(502, code = "x", serverMessage = "y")))
        assertEquals(SpotlightRefusal.Offline, spotlightRefusalOf(IOException("timeout")))
        assertEquals(SpotlightRefusal.Failed, spotlightRefusalOf(IllegalStateException()))
    }

    private fun filled(): SpotlightFormDraft = SpotlightFormDraft.of(form)
        .withText("email", "anna@example.org")
        .select("device", "Android")
        .toggle("agree")

    private fun field(
        key: String,
        kind: SpotlightFieldKind,
        required: Boolean = false,
        options: List<String> = emptyList(),
    ) = SpotlightFormField(key, kind, label = key, placeholder = null, required = required, options = options, value = null)
}
