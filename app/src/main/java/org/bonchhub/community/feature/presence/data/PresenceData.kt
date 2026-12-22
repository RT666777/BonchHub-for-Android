package org.bonchhub.community.feature.presence.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.mock.seededRandom
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.presence.domain.UserPresence
import org.bonchhub.community.feature.users.data.PublicUserDto
import org.bonchhub.community.feature.users.data.toDto
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.POST
import java.time.Instant
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton

interface PresenceApi {
    @POST("presence/query")
    suspend fun query(@Body request: PresenceQueryRequest): PresenceQueryResponseDto

    @POST("presence/online")
    suspend fun online(@Body request: OnlineUsersRequest): OnlineUsersResponseDto
}

@Serializable
data class PresenceQueryRequest(val userIds: List<String>)

@Serializable
data class PresenceEntryDto(
    val online: Boolean = false,
    val lastSeen: String? = null,
)

@Serializable
data class PresenceQueryResponseDto(
    val presence: Map<String, PresenceEntryDto> = emptyMap(),
    val seq: Long? = null,
)

@Serializable
data class OnlineUsersRequest(val limit: Int)

@Serializable
data class OnlineUsersResponseDto(
    val items: List<PublicUserDto> = emptyList(),
    val seq: Long? = null,
)

@Serializable
data class PresenceFrameDto(
    val type: String,
    val userId: String,
    val online: Boolean = false,
    val lastSeen: String? = null,
    val seq: Long? = null,
)

@Serializable
data class RosterFrameDto(
    val type: String,
    val op: String,
    val userId: String,
    val seq: Long,
    val user: PublicUserDto? = null,
)

fun PresenceEntryDto.toDomain(): UserPresence = UserPresence(
    online = online,
    lastSeen = if (online) null else parseInstant(lastSeen),
)

fun PresenceFrameDto.toDomain(): UserPresence = UserPresence(
    online = online,
    lastSeen = if (online) null else parseInstant(lastSeen),
)

private fun parseInstant(raw: String?): Instant? = raw?.let {
    try {
        Instant.parse(it)
    } catch (_: DateTimeParseException) {
        null
    }
}

interface PresenceRemoteDataSource {
    suspend fun query(userIds: List<String>): PresenceQueryResponseDto

    suspend fun online(limit: Int): OnlineUsersResponseDto
}

@Singleton
class RetrofitPresenceRemoteDataSource @Inject constructor(
    private val api: PresenceApi,
) : PresenceRemoteDataSource {
    override suspend fun query(userIds: List<String>): PresenceQueryResponseDto =
        api.query(PresenceQueryRequest(userIds))

    override suspend fun online(limit: Int): OnlineUsersResponseDto =
        api.online(OnlineUsersRequest(limit))
}

@Singleton
class MockPresenceRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val clock: AppClock,
) : PresenceRemoteDataSource {
    override suspend fun query(userIds: List<String>): PresenceQueryResponseDto {
        university.simulateNetworkLatency()
        val now = clock.instant()
        return PresenceQueryResponseDto(
            presence = userIds.associateWith { userId ->
                if (isOnline(userId)) {
                    PresenceEntryDto(online = true)
                } else {
                    val minutesAgo = seededRandom("presence-seen", userId).nextLong(3, MAX_MINUTES_AGO)
                    PresenceEntryDto(online = false, lastSeen = now.minusSeconds(minutesAgo * 60).toString())
                }
            },
        )
    }

    override suspend fun online(limit: Int): OnlineUsersResponseDto {
        university.simulateNetworkLatency()
        val catalog = university.catalog()
        return OnlineUsersResponseDto(
            items = catalog.students
                .filter { it != catalog.demoStudent }
                .map(catalog::studentProfile)
                .filter { isOnline(it.userId) }
                .take(limit)
                .map { it.toDto() },
        )
    }

    private fun isOnline(userId: String): Boolean =
        seededRandom("presence", userId).nextInt(100) < ONLINE_PERCENT

    private companion object {
        const val ONLINE_PERCENT = 30
        const val MAX_MINUTES_AGO = 3L * 24 * 60
    }
}

@Module
@InstallIn(SingletonComponent::class)
object PresenceDataModule {
    @Provides
    @Singleton
    fun providePresenceApi(@SessionClient retrofit: Retrofit): PresenceApi =
        retrofit.create(PresenceApi::class.java)

    @Provides
    @Singleton
    fun providePresenceRemoteDataSource(
        mock: dagger.Lazy<MockPresenceRemoteDataSource>,
        real: dagger.Lazy<RetrofitPresenceRemoteDataSource>,
    ): PresenceRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
