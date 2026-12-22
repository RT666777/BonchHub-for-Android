package org.bonchhub.community.feature.username.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.account.MockAccountRemoteDataSource
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.core.network.UserProfileDto
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.feature.privacy.data.MockPrivacyRemoteDataSource
import org.bonchhub.community.feature.username.domain.Username
import org.bonchhub.community.feature.username.domain.UsernameAvailability
import org.bonchhub.community.feature.username.domain.UsernameAvailabilityStatus
import org.bonchhub.community.feature.username.domain.UsernameRefusal
import org.bonchhub.community.feature.users.data.PublicUserDto
import org.bonchhub.community.feature.users.data.PublicUsersRemoteDataSource
import org.bonchhub.community.feature.users.data.toDomain
import org.bonchhub.community.feature.users.domain.PublicUser
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import retrofit2.Retrofit
import javax.inject.Inject
import javax.inject.Singleton

interface UsernameRemoteDataSource {
    suspend fun check(username: String): UsernameAvailabilityDto

    suspend fun set(username: String): UserProfileDto

    suspend fun clear(): UserProfileDto

    suspend fun resolve(username: String): PublicUserDto?
}

@Singleton
class RetrofitUsernameRemoteDataSource @Inject constructor(
    private val api: UsernameApi,
) : UsernameRemoteDataSource {
    override suspend fun check(username: String): UsernameAvailabilityDto =
        api.check(UsernameRequest(username))

    override suspend fun set(username: String): UserProfileDto =
        api.set(UsernameRequest(username))

    override suspend fun clear(): UserProfileDto = api.clear()

    override suspend fun resolve(username: String): PublicUserDto? = try {
        api.resolve(UsernameRequest(username))
    } catch (error: ApiException) {
        if (error.statusCode == 404 || error.statusCode == 403) null else throw error
    }
}

@Singleton
class MockUsernameRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val accounts: AccountRepository,
    private val demoAccount: MockAccountRemoteDataSource,
    private val users: PublicUsersRemoteDataSource,
    private val privacy: MockPrivacyRemoteDataSource,
) : UsernameRemoteDataSource {
    override suspend fun check(username: String): UsernameAvailabilityDto {
        university.simulateNetworkLatency()
        val value = Username.normalize(username)
        val owner = ownerOf(value)
        return when {
            owner == null -> UsernameAvailabilityDto("available", value, "Имя свободно.")
            owner.userId == accounts.account.first()?.userId ->
                UsernameAvailabilityDto("own", owner.username ?: value, "Это ваше имя пользователя.")

            else -> UsernameAvailabilityDto("taken", value, "Это имя пользователя занято.")
        }
    }

    override suspend fun set(username: String): UserProfileDto {
        university.simulateNetworkLatency()
        val value = Username.normalize(username)
        if (!privacy.isProfilePublic()) {
            throw ApiException(
                statusCode = 409,
                code = "profile_private",
                serverMessage = "Имя пользователя доступно только публичному профилю.",
            )
        }
        val owner = ownerOf(value)
        if (owner != null && owner.userId != accounts.account.first()?.userId) {
            throw ApiException(statusCode = 409, code = "taken", serverMessage = "Это имя пользователя занято.")
        }
        return demoAccount.setUsername(value)
    }

    override suspend fun clear(): UserProfileDto {
        university.simulateNetworkLatency()
        return demoAccount.setUsername(null)
    }

    override suspend fun resolve(username: String): PublicUserDto? {
        university.simulateNetworkLatency()
        return ownerOf(Username.normalize(username))
    }

    private suspend fun ownerOf(value: String): PublicUserDto? {
        if (value.isEmpty()) return null
        val needle = value.lowercase()
        var page = 1
        while (true) {
            val answer = users.fetchPage(page = page, pageSize = PAGE, query = null)
            answer.items.firstOrNull { it.username?.lowercase() == needle }?.let { return it }
            if (!answer.hasMore) return null
            page++
        }
    }

    private companion object {
        const val PAGE = 50
    }
}

@Singleton
class UsernameRepository @Inject constructor(
    private val remote: UsernameRemoteDataSource,
    private val accounts: AccountRepository,
) {
    suspend fun check(username: String): UsernameAvailability {
        val value = Username.normalize(username)
        val answer = remote.check(value)
        return UsernameAvailability(
            username = answer.username?.takeIf { it.isNotBlank() } ?: value,
            status = UsernameAvailabilityStatus.of(answer.status),
            message = answer.message?.takeIf { it.isNotBlank() },
        )
    }

    suspend fun set(username: String) = write { remote.set(Username.normalize(username)) }

    suspend fun clear() = write { remote.clear() }

    suspend fun resolve(username: String): PublicUser? =
        remote.resolve(Username.normalize(username))?.toDomain()

    private suspend inline fun write(call: () -> UserProfileDto) {
        try {
            accounts.adopt(call())
        } catch (error: ApiException) {
            if (error.isShownAsRateLimitAlert) throw error
            throw UsernameWriteException(error.toRefusal())
        }
    }
}

class UsernameWriteException(val refusal: UsernameRefusal) : Exception()

internal fun ApiException.toRefusal(): UsernameRefusal = when (code) {
    "taken" -> UsernameRefusal.Taken
    "invalid_format" -> UsernameRefusal.InvalidFormat(serverMessage)
    "profile_private" -> UsernameRefusal.ProfilePrivate
    "user_not_found" -> UsernameRefusal.NotFound
    else -> serverMessage
        ?.takeIf { it.isNotBlank() && code != null }
        ?.let(UsernameRefusal::Refused)
        ?: UsernameRefusal.Unavailable
}

@Module
@InstallIn(SingletonComponent::class)
object UsernameDataModule {
    @Provides
    @Singleton
    fun provideUsernameApi(@SessionClient retrofit: Retrofit): UsernameApi =
        retrofit.create(UsernameApi::class.java)

    @Provides
    @Singleton
    fun provideUsernameRemoteDataSource(
        mock: Lazy<MockUsernameRemoteDataSource>,
        real: Lazy<RetrofitUsernameRemoteDataSource>,
    ): UsernameRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
