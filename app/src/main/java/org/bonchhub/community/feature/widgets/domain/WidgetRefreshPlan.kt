package org.bonchhub.community.feature.widgets.domain

import java.time.LocalDateTime
import java.time.LocalTime

fun nextWidgetRefresh(now: LocalDateTime, plan: WidgetDayPlan): LocalDateTime {
    val dayRollover = now.toLocalDate().plusDays(1).atTime(DAY_ROLLOVER)

    val lesson = plan.next ?: return dayRollover
    val boundaries = listOfNotNull(
        lesson.startsAt?.minus(LessonCountdown.TICK_WINDOW),
        lesson.startsAt,
        lesson.endsAt,
        dayRollover,
    )
    return boundaries.filter { it.isAfter(now) }.min()
}

private val DAY_ROLLOVER: LocalTime = LocalTime.of(0, 1)
