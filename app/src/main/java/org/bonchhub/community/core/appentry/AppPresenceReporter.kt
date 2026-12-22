package org.bonchhub.community.core.appentry

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.network.AuthClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

@Singleton
class AppPresenceReporter @Inject constructor(
    private val api: AppPresenceApi,
    private val preferences: AppEntryPreferences,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private var heartbeat: Job? = null

    @Volatile
    private var intervalSeconds: Int = DEFAULT_INTERVAL_SECONDS

    fun onForeground() {
        heartbeat?.cancel()
        heartbeat = scope.launch {
            while (isActive) {
                report(ACTIVE)
                delay(intervalSeconds.seconds)
            }
        }
    }

    fun onBackground() {
        heartbeat?.cancel()
        heartbeat = null
        scope.launch { withContext(NonCancellable) { report(BACKGROUND) } }
    }

    private suspend fun report(state: String) {
        runCatching {
            val response = api.report(
                AppPresenceRequest(
                    installationId = preferences.installationId(),
                    state = state,
                ),
            )
            intervalSeconds = response.heartbeatIntervalSeconds
                .coerceIn(MIN_INTERVAL_SECONDS, MAX_INTERVAL_SECONDS)
        }
    }

    private companion object {
        const val ACTIVE = "active"
        const val BACKGROUND = "background"

        const val DEFAULT_INTERVAL_SECONDS = 45
        const val MIN_INTERVAL_SECONDS = 15
        const val MAX_INTERVAL_SECONDS = 600
    }
}

@Module
@InstallIn(SingletonComponent::class)
object AppPresenceModule {
    @Provides
    @Singleton
    fun provideAppPresenceApi(@AuthClient retrofit: Retrofit): AppPresenceApi =
        if (BuildConfig.USE_MOCK_DATA) {
            object : AppPresenceApi {
                override suspend fun report(request: AppPresenceRequest) = AppPresenceResponse()
            }
        } else {
            retrofit.create(AppPresenceApi::class.java)
        }
}
