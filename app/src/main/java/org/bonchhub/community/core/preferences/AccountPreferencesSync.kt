package org.bonchhub.community.core.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.account.TokenStore
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.network.SessionClient
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import retrofit2.Retrofit
import retrofit2.http.*
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

internal interface PreferencesApi {
    @GET("account/preferences") suspend fun get(): PreferencesSnapshot
    @PATCH("account/preferences") suspend fun patch(@Body patch: PreferencesPatch): PreferencesSnapshot
}

@Singleton
class AccountPreferencesSync @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val tokens: TokenStore,
    @param:SessionClient retrofit: Retrofit,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val api = retrofit.create(PreferencesApi::class.java)
    private val started = AtomicBoolean(false)
    private val wakeCurrent = Channel<Unit>(Channel.CONFLATED)

    fun requestSync() { wakeCurrent.trySend(Unit) }

    fun start() {
        if (BuildConfig.USE_MOCK_DATA || !started.compareAndSet(false, true)) return
        scope.launch {
            tokens.tokens.map { it?.userId }.distinctUntilChanged().collectLatest { owner ->
                switchOwner(owner)
                if (owner != null) runOwner(owner)
            }
        }
    }
    private suspend fun switchOwner(owner: String?) {
        dataStore.edit { it.switchPreferenceOwner(owner) }
    }
    private suspend fun runOwner(owner: String) = coroutineScope {
        val wake = wakeCurrent
        wake.trySend(Unit)
        launch {
            dataStore.data.map { it.syncState(owner).pending }.distinctUntilChanged().collect {
                if (it.isNotEmpty()) wake.trySend(Unit)
            }
        }
        launch {
            ProcessLifecycleOwner.get().lifecycle.currentStateFlow.collect {
                if (it.isAtLeast(Lifecycle.State.STARTED)) wake.trySend(Unit)
            }
        }
        launch {
            while (isActive) {
                delay(60_000)
                if (ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) wake.trySend(Unit)
            }
        }
        var retry = 2_000L
        for (signal in wake) {
            try {
                delay(400)
                if (tokens.read()?.userId != owner) return@coroutineScope
                receive(owner, api.get())
                while (true) {
                    if (tokens.read()?.userId != owner) return@coroutineScope
                    val sent = dataStore.data.first().syncState(owner).pending.values.sortedBy { it.key }.take(100)
                    if (sent.isEmpty()) break
                    receive(owner, api.patch(PreferencesPatch(owner, sent)), sent)
                }
                retry = 2_000
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                delay(retry)
                retry = (retry * 2).coerceAtMost(60_000)
                wake.trySend(Unit)
            }
        }
    }
    private suspend fun receive(owner: String, reply: PreferencesSnapshot, sent: List<PreferenceOperation> = emptyList()) {
        if (reply.ownerId != owner || tokens.read()?.userId != owner) return
        dataStore.edit { p ->
            if (p[preferenceOwner] != owner) return@edit
            val state = p.syncState(owner).receive(reply, sent)
            p.saveState(owner, state)
            PreferencesAdapter.write(state.values(), p)
        }
    }
}
