package org.bonchhub.community.feature.appstatus.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.mock.seededRandom
import org.bonchhub.community.core.network.AuthClient
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.appstatus.domain.AppStats
import org.bonchhub.community.feature.appstatus.domain.MonitoredService
import org.bonchhub.community.feature.appstatus.domain.ServiceAvailability
import org.bonchhub.community.feature.appstatus.domain.ServiceStatus
import org.bonchhub.community.feature.appstatus.domain.ServicesReport
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import retrofit2.http.GET
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton

private const val STATUS_ONLINE = "online"
private const val STATUS_DEGRADED = "degraded"
private const val STATUS_TIMEOUT = "timeout"
private const val STATUS_OFFLINE = "offline"
private const val STATUS_UNKNOWN = "unknown"

@Serializable
data class ServerStatusDto(
    @SerialName("api_server") val apiServer: ServiceStateDto = ServiceStateDto(),
    @SerialName("sut.ru") val sutRu: ServiceStateDto = ServiceStateDto(),
    @SerialName("lk.sut.ru") val lkSutRu: ServiceStateDto = ServiceStateDto(),
    @SerialName("cached_at") val cachedAt: String? = null,
)

@Serializable
data class ServiceStateDto(val status: String = STATUS_UNKNOWN)

@Serializable
data class AppStatsDto(
    val uniqueInstallations: Int = 0,
    val registeredUsers: Int = 0,
    val averageDailyUsers: Double? = null,
    val averageWeeklyUsers: Double? = null,
    val onlineUsers: Int = 0,
    val dailyWindowDays: Int = 0,
    val weeklyWindowWeeks: Int = 0,
    val dailySampleDays: Int = 0,
    val weeklySampleWeeks: Int = 0,
)

interface AppStatusRemoteDataSource {
    suspend fun fetchServiceStatus(): ServerStatusDto
    suspend fun fetchAppStats(): AppStatsDto
}

interface AppStatusApi {
    @GET("status")
    suspend fun serviceStatus(): ServerStatusDto

    @GET("app_stats")
    suspend fun appStats(): AppStatsDto
}

@Singleton
class RetrofitAppStatusRemoteDataSource @Inject constructor(
    private val api: AppStatusApi,
) : AppStatusRemoteDataSource {
    override suspend fun fetchServiceStatus(): ServerStatusDto = api.serviceStatus()
    override suspend fun fetchAppStats(): AppStatsDto = api.appStats()
}

@Singleton
class MockAppStatusRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val clock: AppClock,
) : AppStatusRemoteDataSource {
    override suspend fun fetchServiceStatus(): ServerStatusDto {
        university.simulateNetworkLatency()
        return ServerStatusDto(
            apiServer = ServiceStateDto(STATUS_ONLINE),
            sutRu = ServiceStateDto(STATUS_ONLINE),
            lkSutRu = ServiceStateDto(STATUS_ONLINE),
            cachedAt = clock.instant().toString(),
        )
    }

    override suspend fun fetchAppStats(): AppStatsDto {
        university.simulateNetworkLatency()
        val random = seededRandom("app_stats", clock.today().toEpochDay())
        val installations = 2400 + random.nextInt(0, 220)
        val registered = (installations * 0.53).toInt() + random.nextInt(0, 40)
        return AppStatsDto(
            uniqueInstallations = installations,
            registeredUsers = registered,
            averageDailyUsers = registered * 0.31 + random.nextInt(0, 25),
            averageWeeklyUsers = registered * 0.82 + random.nextInt(0, 60),
            onlineUsers = random.nextInt(12, 58),
            dailyWindowDays = 30,
            weeklyWindowWeeks = 8,
            dailySampleDays = 30,
            weeklySampleWeeks = 8,
        )
    }
}

@Singleton
class AppStatusRepository @Inject constructor(
    private val remote: AppStatusRemoteDataSource,
) {
    suspend fun fetchServices(): ServicesReport {
        val dto = remote.fetchServiceStatus()
        return ServicesReport(
            services = listOf(
                ServiceStatus(MonitoredService.API, dto.apiServer.availability),
                ServiceStatus(MonitoredService.SUT_RU, dto.sutRu.availability),
                ServiceStatus(MonitoredService.LK_SUT_RU, dto.lkSutRu.availability),
            ),
            checkedAt = dto.cachedAt.toInstantOrNull(),
        )
    }

    suspend fun fetchStats(): AppStats = remote.fetchAppStats().toDomain()
}

private val ServiceStateDto.availability: ServiceAvailability
    get() = when (status.lowercase()) {
        STATUS_ONLINE -> ServiceAvailability.UP
        STATUS_DEGRADED -> ServiceAvailability.DEGRADED
        STATUS_TIMEOUT, STATUS_OFFLINE -> ServiceAvailability.DOWN
        else -> ServiceAvailability.UNKNOWN
    }

private fun String?.toInstantOrNull(): Instant? {
    val value = this?.trim().orEmpty()
    if (value.isEmpty()) return null
    return try {
        OffsetDateTime.parse(value).toInstant()
    } catch (_: DateTimeParseException) {
        null
    }
}

private fun AppStatsDto.toDomain() = AppStats(
    uniqueInstallations = uniqueInstallations,
    registeredUsers = registeredUsers,
    averageDailyUsers = averageDailyUsers,
    averageWeeklyUsers = averageWeeklyUsers,
    onlineUsers = onlineUsers,
    dailyWindowDays = dailyWindowDays,
    weeklyWindowWeeks = weeklyWindowWeeks,
    dailySampleDays = dailySampleDays,
    weeklySampleWeeks = weeklySampleWeeks,
)

@Module
@InstallIn(SingletonComponent::class)
object AppStatusDataModule {
    @Provides
    @Singleton
    fun provideAppStatusApi(@AuthClient retrofit: Retrofit): AppStatusApi =
        retrofit.create(AppStatusApi::class.java)

    @Provides
    @Singleton
    fun provideAppStatusRemoteDataSource(
        mock: dagger.Lazy<MockAppStatusRemoteDataSource>,
        real: dagger.Lazy<RetrofitAppStatusRemoteDataSource>,
    ): AppStatusRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
