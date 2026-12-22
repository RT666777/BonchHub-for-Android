package org.bonchhub.community.core.appentry

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.network.AuthClient
import org.bonchhub.community.core.network.CLIENT_PLATFORM
import org.bonchhub.community.core.time.AppClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Retrofit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppEntryReporter @Inject constructor(
    private val api: AppEntryApi,
    private val preferences: AppEntryPreferences,
    private val accounts: AccountRepository,
    private val clock: AppClock,
    @IoDispatcher ioDispatcher: CoroutineDispatcher,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val mutex = Mutex()

    fun reportOnce() {
        scope.launch { runCatching { report() } }
    }

    private suspend fun report() = mutex.withLock {
        val today = clock.today()
        if (preferences.lastReportedDate() == today) return@withLock

        api.register(
            AppEntryRequest(
                installationId = preferences.installationId(),
                userId = accounts.account.first()?.userId,
                platform = CLIENT_PLATFORM,
                appVersion = BuildConfig.VERSION_NAME,
            )
        )

        preferences.markReported(today)
    }
}

@Module
@InstallIn(SingletonComponent::class)
object AppEntryModule {
    @Provides
    @Singleton
    fun provideAppEntryApi(@AuthClient retrofit: Retrofit): AppEntryApi =
        if (BuildConfig.USE_MOCK_DATA) {
            object : AppEntryApi {
                override suspend fun register(request: AppEntryRequest) = Unit
            }
        } else {
            retrofit.create(AppEntryApi::class.java)
        }
}
