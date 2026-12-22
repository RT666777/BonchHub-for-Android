package org.bonchhub.community.feature.teacherchats.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LetterRulesTest {
    @Test
    fun `a letter needs somebody to send it to`() {
        assertEquals(
            LetterProblem.NO_RECIPIENT,
            letterProblem(recipientId = null, subject = "Тема", text = "Текст", attachmentCount = 0),
        )
        assertEquals(
            LetterProblem.NO_RECIPIENT,
            letterProblem(recipientId = "  ", subject = "Тема", text = "Текст", attachmentCount = 0),
        )
    }

    @Test
    fun `whitespace is not a subject`() {
        assertEquals(
            LetterProblem.NO_SUBJECT,
            letterProblem(recipientId = "42", subject = "   ", text = "Текст", attachmentCount = 0),
        )
    }

    @Test
    fun `a file is a letter even with nothing written`() {
        assertNull(letterProblem(recipientId = "42", subject = "Курсовая", text = "", attachmentCount = 1))
        assertEquals(
            LetterProblem.EMPTY,
            letterProblem(recipientId = "42", subject = "Курсовая", text = " ", attachmentCount = 0),
        )
    }

    @Test
    fun `the addressee is answered for before anything else`() {
        assertEquals(
            LetterProblem.NO_RECIPIENT,
            letterProblem(recipientId = "", subject = "", text = "", attachmentCount = 0),
        )
    }
}
