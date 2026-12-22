package org.bonchhub.community.feature.teachers.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class OwnReviewTest {
    private val now = Instant.parse("2026-09-19T09:00:00Z")

    @Test
    fun `an edit counts only when the stored form changes`() {
        val stored = ReviewContent("Хорошо объясняет", 5, isAnonymous = false)

        assertEquals(stored, ReviewContent("  Хорошо объясняет \n", 5, isAnonymous = false).normalized())
    }

    @Test
    fun `edits left or a reopened window both allow an edit`() {
        val spent = ReviewLimits(3, 0, now.plusSeconds(60), null, 24)

        assertFalse(spent.canEdit(now))
        assertTrue(spent.canEdit(now.plusSeconds(60)))
        assertTrue(spent.copy(editsLeft = 1, editAvailableAt = null).canEdit(now))
        assertTrue(ReviewLimits.Unknown.canEdit(now))
    }

    private val today = LocalDate.of(2026, 9, 19)

    private fun listed(id: Int, text: String = "x", date: LocalDate = today) =
        TeacherReview(id = id, authorName = "А", rating = 4, date = date, text = text)

    private fun own(id: Int, text: String, createdOn: LocalDate? = today) = OwnTeacherReview(
        id = id,
        teacherId = 1,
        content = ReviewContent(text, 2, isAnonymous = true),
        authorName = "Анонимно",
        createdOn = createdOn,
        isEdited = true,
    )

    @Test
    fun `the own review goes first in its freshest form`() {
        val list = listOf(listed(1), listed(2, text = "старый текст"), listed(3))

        val shown = list.withOwnFirst(own(2, "новый текст"), fallbackDate = today)

        assertEquals(listOf(2, 1, 3), shown.map { it.id })
        assertEquals("новый текст", shown.first().text)
        assertEquals(2, shown.first().rating)
        assertTrue(shown.first().isEdited)
    }

    @Test
    fun `an own review the list has not caught up with is added, dated by the list if it must`() {
        val shown = listOf(listed(1)).withOwnFirst(own(9, "только что", createdOn = null), fallbackDate = today)
        assertEquals(listOf(9, 1), shown.map { it.id })
        assertEquals(today, shown.first().date)

        val older = LocalDate.of(2026, 1, 5)
        val dated = listOf(listed(9, date = older)).withOwnFirst(own(9, "т", createdOn = null), fallbackDate = today)
        assertEquals(older, dated.single().date)
    }

    @Test
    fun `without an own review the list is untouched`() {
        val list = listOf(listed(1), listed(2))
        assertEquals(list, list.withOwnFirst(null, fallbackDate = today))
    }
}
