package org.bonchhub.community.core.time

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

sealed interface WaitMoment {
    data class InSeconds(val seconds: Int) : WaitMoment
    data class InMinutes(val minutes: Int) : WaitMoment
    data class Today(val time: LocalTime) : WaitMoment
    data class Tomorrow(val time: LocalTime) : WaitMoment
    data class OnDay(val date: LocalDate, val time: LocalTime) : WaitMoment
}

fun waitMoment(at: Instant, now: Instant, zone: ZoneId = UniversityZone): WaitMoment {
    val millis = Duration.between(now, at).toMillis()
    val seconds = ((millis + 999) / 1000).coerceAtLeast(1)
    if (seconds < 60) return WaitMoment.InSeconds(seconds.toInt())
    if (seconds <= 59 * 60) return WaitMoment.InMinutes(((seconds + 59) / 60).toInt())

    val moment = at.atZone(zone)
    val today = now.atZone(zone).toLocalDate()
    val time = moment.toLocalTime().withSecond(0).withNano(0)
    return when (moment.toLocalDate()) {
        today -> WaitMoment.Today(time)
        today.plusDays(1) -> WaitMoment.Tomorrow(time)
        else -> WaitMoment.OnDay(moment.toLocalDate(), time)
    }
}
