package org.bonchhub.community.feature.widgets.domain

import java.time.LocalDateTime

fun widgetNeedsOpenAttendance(now: LocalDateTime, plan: WidgetDayPlan): Boolean {
    if (plan.date != now.toLocalDate()) return false
    val lesson = plan.next ?: return false
    return lessonCountdown(lesson, now) is LessonCountdown.Ticking
}
