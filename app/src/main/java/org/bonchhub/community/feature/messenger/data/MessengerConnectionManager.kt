package org.bonchhub.community.feature.messenger.data

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MessengerConnectionManager @Inject constructor(
    private val repository: MessengerRepository,
    private val accounts: AccountRepository,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val started = AtomicBoolean(false)

    fun start() {
        if (!started.compareAndSet(false, true)) return

        repository.startObservingRealtime()

        scope.launch {
            val foreground = ProcessLifecycleOwner.get().lifecycle.currentStateFlow
                .map { it.isAtLeast(Lifecycle.State.STARTED) }
                .distinctUntilChanged()

            combine(
                accounts.account.map { it?.userId }.distinctUntilChanged(),
                foreground,
            ) { userId, isForeground -> userId.takeIf { isForeground } }
                .distinctUntilChanged()
                .collect { owner ->
                    if (owner == null) {
                        repository.disconnectRealtime()
                    } else {
                        repository.connectRealtime()
                        runCatching { repository.refreshChats() }
                        runCatching { repository.catchUp() }
                        runCatching { repository.drainOutbox() }
                        runCatching { repository.refreshRelations() }
                    }
                }
        }
    }
}
