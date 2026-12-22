package org.bonchhub.community.feature.appstatus.domain

import androidx.compose.runtime.Immutable
import java.time.Instant

enum class MonitoredService { API, SUT_RU, LK_SUT_RU }

enum class ServiceAvailability { UP, DEGRADED, DOWN, UNKNOWN }

@Immutable
data class ServiceStatus(
    val service: MonitoredService,
    val availability: ServiceAvailability,
)

@Immutable
data class ServicesReport(
    val services: List<ServiceStatus>,
    val checkedAt: Instant?,
)

@Immutable
data class AppStats(
    val uniqueInstallations: Int,
    val registeredUsers: Int,
    val averageDailyUsers: Double?,
    val averageWeeklyUsers: Double?,
    val onlineUsers: Int,
    val dailyWindowDays: Int,
    val weeklyWindowWeeks: Int,
    val dailySampleDays: Int,
    val weeklySampleWeeks: Int,
) {
    val effectiveDailyDays: Int get() = minOf(dailySampleDays, dailyWindowDays)
    val effectiveWeeklyWeeks: Int get() = minOf(weeklySampleWeeks, weeklyWindowWeeks)
}
