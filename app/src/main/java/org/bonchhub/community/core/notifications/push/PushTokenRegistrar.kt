package org.bonchhub.community.core.notifications.push

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.account.SessionPreferences
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.network.CLIENT_PLATFORM
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.feature.messenger.domain.MessengerCapabilities
import com.google.firebase.messaging.FirebaseMessaging
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.PUT
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

interface PushTokenApi {
    @POST("save_device_token")
    suspend fun save(@Body request: SaveDeviceTokenRequest)

    @PUT("messaging/push-device")
    suspend fun registerDevice(@Body request: PushDeviceRequest)
}

@Serializable
data class PushDeviceRequest(
    val token: String,
    val platform: String,
    val capabilities: List<String>,
)

@Serializable
data class SaveDeviceTokenRequest(
    @SerialName("user_id") val userId: String,
    @SerialName("device_token") val deviceToken: String,
    val platform: String,
)

@Singleton
class PushTokenRegistrar @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val api: PushTokenApi,
    private val accounts: AccountRepository,
    @param:SessionPreferences private val preferences: DataStore<Preferences>,
    @IoDispatcher ioDispatcher: CoroutineDispatcher,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val mutex = Mutex()

    fun syncIfNeeded() {
        scope.launch {
            mutex.withLock { attempt { sync() } }
        }
    }

    fun onTokenRotated(token: String) {
        scope.launch {
            mutex.withLock { attempt { send(token) } }
        }
    }

    suspend fun forgetRegistration() {
        preferences.edit { it.remove(REGISTERED) }
    }

    suspend fun currentToken(): String? {
        if (!FirebaseInitializer.initialize(context)) return null
        return runCatching { awaitToken() }.getOrElse { error ->
            Log.w(TAG, "Could not read the FCM registration token", error)
            null
        }
    }

    private suspend fun sync() {
        val token = currentToken() ?: return
        send(token)
    }

    private suspend fun send(token: String) {
        val userId = accounts.account.first()?.userId ?: return
        val capabilities = MessengerCapabilities.declared
        val registration = "$userId$token${capabilities.joinToString(",")}"
        if (preferences.data.first()[REGISTERED] == registration) return

        api.save(
            SaveDeviceTokenRequest(
                userId = userId,
                deviceToken = token,
                platform = CLIENT_PLATFORM,
            ),
        )
        api.registerDevice(
            PushDeviceRequest(token = token, platform = CLIENT_PLATFORM, capabilities = capabilities),
        )
        preferences.edit { it[REGISTERED] = registration }
    }

    private inline fun attempt(block: () -> Unit) {
        runCatching(block).onFailure { error ->
            Log.w(TAG, "Could not register this device for notifications", error)
        }
    }

    private suspend fun awaitToken(): String = suspendCancellableCoroutine { continuation ->
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener { token -> continuation.resume(token) }
            .addOnFailureListener { error -> continuation.cancel(error) }
    }

    private companion object {
        const val TAG = "PushTokenRegistrar"

        val REGISTERED = stringPreferencesKey("push_registration")
    }
}

@Module
@InstallIn(SingletonComponent::class)
object PushTokenModule {
    @Provides
    @Singleton
    fun providePushTokenApi(@SessionClient retrofit: Retrofit): PushTokenApi =
        if (BuildConfig.USE_MOCK_DATA) {
            object : PushTokenApi {
                override suspend fun save(request: SaveDeviceTokenRequest) = Unit
                override suspend fun registerDevice(request: PushDeviceRequest) = Unit
            }
        } else {
            retrofit.create(PushTokenApi::class.java)
        }
}
