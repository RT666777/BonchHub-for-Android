package org.bonchhub.community.core.academic

import org.junit.Assert.assertEquals
import org.junit.Test

class ControlFormTest {
    @Test
    fun `a mark in the exam column is an exam`() {
        assertEquals(
            ControlForm.EXAM,
            ControlForm.fromZachetkaControl("exam", hasNumericGrade = true),
        )
    }

    @Test
    fun `a credit signed off with the word is a plain credit`() {
        assertEquals(
            ControlForm.CREDIT,
            ControlForm.fromZachetkaControl("zachet", hasNumericGrade = false),
        )
    }

    @Test
    fun `a credit signed off with a number is a graded credit`() {
        assertEquals(
            ControlForm.GRADED_CREDIT,
            ControlForm.fromZachetkaControl("zachet", hasNumericGrade = true),
        )
    }

    @Test
    fun `an open ведомость has no form yet`() {
        assertEquals(
            ControlForm.UNKNOWN,
            ControlForm.fromZachetkaControl("unknown", hasNumericGrade = false),
        )
    }

    @Test
    fun `a value nobody planned for is unknown rather than a crash`() {
        assertEquals(
            ControlForm.UNKNOWN,
            ControlForm.fromZachetkaControl("", hasNumericGrade = false),
        )
        assertEquals(
            ControlForm.UNKNOWN,
            ControlForm.fromZachetkaControl("praktika", hasNumericGrade = true),
        )
    }

    @Test
    fun `case and padding do not decide the answer`() {
        assertEquals(
            ControlForm.EXAM,
            ControlForm.fromZachetkaControl("  EXAM ", hasNumericGrade = true),
        )
    }
}
