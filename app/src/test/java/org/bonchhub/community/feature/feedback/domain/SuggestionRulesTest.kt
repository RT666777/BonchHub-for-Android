package org.bonchhub.community.feature.feedback.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SuggestionRulesTest {
    @Test
    fun `a written-out suggestion with no screenshots is sendable`() {
        assertNull(suggestionProblem(text = "Расписание мигает при смене недели", imageCount = 0))
    }

    @Test
    fun `whitespace is not a suggestion`() {
        assertEquals(SuggestionProblem.TOO_SHORT, suggestionProblem(text = "   \n\n  ", imageCount = 0))
        assertEquals(SuggestionProblem.TOO_SHORT, suggestionProblem(text = "", imageCount = 2))
    }

    @Test
    fun `the length is measured trimmed, at both ends of the range`() {
        val atMinimum = "а".repeat(SuggestionLimits.MIN_TEXT_LENGTH)
        assertNull(suggestionProblem(text = "  $atMinimum  ", imageCount = 0))
        assertEquals(
            SuggestionProblem.TOO_SHORT,
            suggestionProblem(text = atMinimum.dropLast(1), imageCount = 0),
        )

        val atMaximum = "а".repeat(SuggestionLimits.MAX_TEXT_LENGTH)
        assertNull(suggestionProblem(text = "\n$atMaximum\n", imageCount = 0))
        assertEquals(
            SuggestionProblem.TOO_LONG,
            suggestionProblem(text = atMaximum + "а", imageCount = 0),
        )
    }

    @Test
    fun `the attachment ceiling is the server's own`() {
        val text = "Не открывается зачётка без интернета"
        assertNull(suggestionProblem(text = text, imageCount = SuggestionLimits.MAX_IMAGES))
        assertEquals(
            SuggestionProblem.TOO_MANY_IMAGES,
            suggestionProblem(text = text, imageCount = SuggestionLimits.MAX_IMAGES + 1),
        )
    }

    @Test
    fun `the text is answered for before the attachments are`() {
        assertEquals(
            SuggestionProblem.TOO_SHORT,
            suggestionProblem(text = "", imageCount = SuggestionLimits.MAX_IMAGES + 3),
        )
    }
}
