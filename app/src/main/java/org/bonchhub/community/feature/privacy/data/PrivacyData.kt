package org.bonchhub.community.feature.privacy.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.account.MockAccountRemoteDataSource
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.feature.privacy.domain.PrivacySettings
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Retrofit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

private val PRIVACY_FRESHNESS = 5.minutes

@Singleton
class PrivacyRepository @Inject constructor(
    private val remote: PrivacyRemoteDataSource,
    private val accounts: AccountRepository,
    cache: DocumentCache,
) {
    val section = DocumentSection(
        cache = cache,
        serializer = PrivacySettingsDto.serializer(),
        keyPrefix = "privacy",
        freshness = PRIVACY_FRESHNESS,
        fetch = { remote.fetchSettings() },
        toDomain = PrivacySettingsDto::toDomain,
    )

    suspend fun setProfilePublic(userId: String, isPublic: Boolean) {
        var released: String? = null
        section.edit(
            userId = userId,
            empty = PrivacySettingsDto(),
            change = { it.copy(isPublic = isPublic) },
            push = { released = remote.updateProfileVisibility(userId, isPublic) },
        )
        released?.let { accounts.forgetUsername(it) }
    }

    suspend fun noteProfileIsPrivate(userId: String) = section.edit(
        userId = userId,
        empty = PrivacySettingsDto(),
        change = { it.copy(isPublic = false) },
        push = { },
    )

    suspend fun refreshIfStale(userId: String) {
        if (!section.isFresh(userId)) section.refresh(userId)
    }

    suspend fun setListedInLeaderboards(userId: String, isListed: Boolean) = section.edit(
        userId = userId,
        empty = PrivacySettingsDto(),
        change = { it.copy(showInLeaderboards = isListed) },
        push = { remote.updateLeaderboardVisibility(userId, isListed) },
    )
}

internal fun PrivacySettingsDto.toDomain() = PrivacySettings(
    isProfilePublic = isPublic ?: false,
    isListedInLeaderboards = showInLeaderboards ?: true,
)

@Singleton
class MockPrivacyRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val demoAccount: MockAccountRemoteDataSource,
) : PrivacyRemoteDataSource {
    private val mutex = Mutex()
    private var saved = PrivacySettingsDto(isPublic = true, showInLeaderboards = true)

    override suspend fun fetchSettings(): PrivacySettingsDto {
        university.simulateNetworkLatency()
        return mutex.withLock { saved }
    }

    override suspend fun updateProfileVisibility(userId: String, isPublic: Boolean): String? {
        university.simulateNetworkLatency()
        mutex.withLock { saved = saved.copy(isPublic = isPublic) }
        return if (isPublic) null else demoAccount.releaseUsername()
    }

    suspend fun isProfilePublic(): Boolean = mutex.withLock { saved.isPublic != false }

    override suspend fun updateLeaderboardVisibility(userId: String, isListed: Boolean) {
        university.simulateNetworkLatency()
        mutex.withLock { saved = saved.copy(showInLeaderboards = isListed) }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object PrivacyDataModule {
    @Provides
    @Singleton
    fun providePrivacyApi(@SessionClient retrofit: Retrofit): PrivacyApi =
        retrofit.create(PrivacyApi::class.java)

    @Provides
    @Singleton
    fun providePrivacyRemoteDataSource(
        mock: dagger.Lazy<MockPrivacyRemoteDataSource>,
        real: dagger.Lazy<RetrofitPrivacyRemoteDataSource>,
    ): PrivacyRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
