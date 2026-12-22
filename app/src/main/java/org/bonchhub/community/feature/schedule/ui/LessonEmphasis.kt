package org.bonchhub.community.feature.schedule.ui

import org.bonchhub.community.feature.schedule.domain.LessonPhase

enum class LessonEmphasis {
    NONE,

    NEXT,

    NEXT_QUIET,

    ONGOING,

    OPEN,
}

fun lessonEmphasis(
    isNext: Boolean,
    attendance: LessonAttendanceBadge?,
    phase: LessonPhase?,
    dayHasOngoing: Boolean,
): LessonEmphasis = when {
    attendance == LessonAttendanceBadge.OPEN -> LessonEmphasis.OPEN
    phase is LessonPhase.Ongoing -> LessonEmphasis.ONGOING
    isNext && dayHasOngoing -> LessonEmphasis.NEXT_QUIET
    isNext -> LessonEmphasis.NEXT
    else -> LessonEmphasis.NONE
}

fun isLessonReceded(phase: LessonPhase?, attendance: LessonAttendanceBadge?): Boolean =
    phase == LessonPhase.Finished && attendance != LessonAttendanceBadge.OPEN
