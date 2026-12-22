package org.bonchhub.community.feature.appstatus.data

import org.bonchhub.community.feature.appstatus.domain.MonitoredService
import org.bonchhub.community.feature.appstatus.domain.ServiceAvailability
import org.bonchhub.community.testing.wirePayload
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class AppStatusWireMappingTest {
    private val repository = AppStatusRepository(
        FakeRemoteDataSource(
            status = wirePayload(ServerStatusDto.serializer(), "server_status.json"),
            stats = wirePayload(AppStatsDto.serializer(), "app_stats.json"),
        ),
    )

    @Test
    fun `services keyed by hostname decode, dots and all`() = runTest {
        val services = repository.fetchServices().services

        assertEquals(
            listOf(MonitoredService.API, MonitoredService.SUT_RU, MonitoredService.LK_SUT_RU),
            services.map { it.service },
        )
        assertEquals(ServiceAvailability.DEGRADED, services[1].availability)
    }

    @Test
    fun `five server states collapse onto three by whether anything answered`() = runTest {
        assertEquals(ServiceAvailability.UP, availabilityOf("online"))
        assertEquals(ServiceAvailability.DEGRADED, availabilityOf("degraded"))
        assertEquals(ServiceAvailability.DOWN, availabilityOf("timeout"))
        assertEquals(ServiceAvailability.DOWN, availabilityOf("offline"))
        assertEquals(ServiceAvailability.UNKNOWN, availabilityOf("unknown"))
    }

    @Test
    fun `a state this build has never heard of is not read as working`() = runTest {
        assertEquals(ServiceAvailability.UNKNOWN, availabilityOf("maintenance"))
    }

    @Test
    fun `the check time carries an offset rather than a Z`() = runTest {
        assertEquals(
            Instant.parse("2026-08-15T09:12:44.318921Z"),
            repository.fetchServices().checkedAt,
        )
    }

    @Test
    fun `a status served before the monitor has run has no check time`() = runTest {
        val report = AppStatusRepository(
            FakeRemoteDataSource(status = ServerStatusDto(), stats = AppStatsDto()),
        ).fetchServices()

        assertNull(report.checkedAt)
        assertEquals(
            List(3) { ServiceAvailability.UNKNOWN },
            report.services.map { it.availability },
        )
    }

    @Test
    fun `the statistics are camelCase on the wire`() = runTest {
        val stats = repository.fetchStats()

        assertEquals(2417, stats.uniqueInstallations)
        assertEquals(1283, stats.registeredUsers)
        assertEquals(34, stats.onlineUsers)
    }

    @Test
    fun `an average with no whole period behind it stays null`() = runTest {
        val stats = repository.fetchStats()

        assertNull(stats.averageDailyUsers)
        assertNull(stats.averageWeeklyUsers)
        assertEquals(0, stats.effectiveDailyDays)
        assertEquals(0, stats.effectiveWeeklyWeeks)
    }

    @Test
    fun `a sample larger than the window is reported as the window`() = runTest {
        val stats = AppStatusRepository(
            FakeRemoteDataSource(
                status = ServerStatusDto(),
                stats = AppStatsDto(
                    dailyWindowDays = 30,
                    dailySampleDays = 44,
                    weeklyWindowWeeks = 8,
                    weeklySampleWeeks = 3,
                ),
            ),
        ).fetchStats()

        assertEquals(30, stats.effectiveDailyDays)
        assertEquals(3, stats.effectiveWeeklyWeeks)
    }

    private suspend fun availabilityOf(status: String): ServiceAvailability =
        AppStatusRepository(
            FakeRemoteDataSource(
                status = ServerStatusDto(apiServer = ServiceStateDto(status)),
                stats = AppStatsDto(),
            ),
        ).fetchServices().services.first().availability

    private class FakeRemoteDataSource(
        private val status: ServerStatusDto,
        private val stats: AppStatsDto,
    ) : AppStatusRemoteDataSource {
        override suspend fun fetchServiceStatus(): ServerStatusDto = status
        override suspend fun fetchAppStats(): AppStatsDto = stats
    }
}
