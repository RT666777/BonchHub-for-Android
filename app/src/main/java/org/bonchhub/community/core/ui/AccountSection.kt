package org.bonchhub.community.core.ui

import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.database.cache.DocumentSection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant

class AccountSection<Domain : Any>(
    private val scope: CoroutineScope,
    private val accounts: AccountRepository,
    private val section: DocumentSection<*, Domain>,
) {
    private val loader = ScreenLoader(scope)

    val status: StateFlow<LoadStatus> get() = loader.status

    private val _fetchedAt = MutableStateFlow<Instant?>(null)
    val fetchedAt: StateFlow<Instant?> get() = _fetchedAt

    @OptIn(ExperimentalCoroutinesApi::class)
    val content: StateFlow<Domain?> = accounts.account
        .map { it?.userId }
        .distinctUntilChanged()
        .flatMapLatest { userId ->
            if (userId == null) flowOf(null) else section.observe(userId)
        }
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), null)

    fun onOpened() {
        scope.launch {
            val userId = currentUserId() ?: return@launch
            val cached = section.peek(userId)
            _fetchedAt.value = section.fetchedAt(userId)
            when {
                cached == null -> load(LoadTrigger.INITIAL)
                !section.isFresh(userId) -> load(LoadTrigger.BACKGROUND)
            }
        }
    }

    fun onRefresh() = load(LoadTrigger.USER)

    fun onRetry() = load(LoadTrigger.INITIAL)

    private fun load(trigger: LoadTrigger) {
        scope.launch {
            val userId = currentUserId() ?: return@launch
            loader.load(trigger, hasContent = content.value != null) {
                section.refresh(userId)
                _fetchedAt.value = section.fetchedAt(userId)
            }
        }
    }

    private suspend fun currentUserId(): String? = accounts.account.first()?.userId
}
