package org.bonchhub.community.core.ui

import android.content.res.Resources
import org.bonchhub.community.R
import org.bonchhub.community.core.time.WaitMoment
import org.bonchhub.community.core.time.waitMoment
import java.time.Instant
import java.time.LocalTime

fun Resources.waitText(at: Instant, now: Instant): String = when (val moment = waitMoment(at, now)) {
    is WaitMoment.InSeconds -> getQuantityString(R.plurals.wait_seconds, moment.seconds, moment.seconds)
    is WaitMoment.InMinutes -> getQuantityString(R.plurals.wait_minutes, moment.minutes, moment.minutes)
    is WaitMoment.Today -> getString(R.string.wait_today, moment.time.clock())
    is WaitMoment.Tomorrow -> getString(R.string.wait_tomorrow, moment.time.clock())
    is WaitMoment.OnDay -> getString(R.string.wait_on_day, formatDayMonth(moment.date), moment.time.clock())
}

private fun LocalTime.clock(): String = "%02d:%02d".format(hour, minute)
