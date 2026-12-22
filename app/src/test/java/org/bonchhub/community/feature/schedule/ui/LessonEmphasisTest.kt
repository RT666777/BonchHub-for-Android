package org.bonchhub.community.feature.schedule.ui

import org.bonchhub.community.feature.schedule.domain.LessonPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonEmphasisTest {
    private val ongoing = LessonPhase.Ongoing(progress = 0.5f, minutesLeft = 40)

    @Test
    fun `the lesson under way is lit in its own right`() {
        assertEquals(
            LessonEmphasis.ONGOING,
            lessonEmphasis(isNext = false, attendance = null, phase = ongoing, dayHasOngoing = true),
        )
    }

    @Test
    fun `an open register outranks the lesson being under way`() {
        assertEquals(
            LessonEmphasis.OPEN,
            lessonEmphasis(
                isNext = false,
                attendance = LessonAttendanceBadge.OPEN,
                phase = ongoing,
                dayHasOngoing = true,
            ),
        )
    }

    @Test
    fun `the next lesson keeps its word but not its tint while the one before it runs`() {
        assertEquals(
            LessonEmphasis.NEXT_QUIET,
            lessonEmphasis(
                isNext = true,
                attendance = null,
                phase = LessonPhase.Upcoming,
                dayHasOngoing = true,
            ),
        )
    }

    @Test
    fun `between lessons the next one is lit`() {
        assertEquals(
            LessonEmphasis.NEXT,
            lessonEmphasis(
                isNext = true,
                attendance = null,
                phase = LessonPhase.Upcoming,
                dayHasOngoing = false,
            ),
        )
        assertEquals(
            LessonEmphasis.NEXT,
            lessonEmphasis(isNext = true, attendance = null, phase = null, dayHasOngoing = false),
        )
    }

    @Test
    fun `a mark is no emphasis, it is the corner's`() {
        assertEquals(
            LessonEmphasis.NONE,
            lessonEmphasis(
                isNext = false,
                attendance = LessonAttendanceBadge.MARKED,
                phase = LessonPhase.Finished,
                dayHasOngoing = false,
            ),
        )
    }

    @Test
    fun `a lesson that is over recedes, unless its register is still open`() {
        assertTrue(isLessonReceded(LessonPhase.Finished, LessonAttendanceBadge.MARKED))
        assertTrue(isLessonReceded(LessonPhase.Finished, null))
        assertFalse(isLessonReceded(LessonPhase.Finished, LessonAttendanceBadge.OPEN))
        assertFalse(isLessonReceded(ongoing, null))
        assertFalse(isLessonReceded(null, null))
    }
}
