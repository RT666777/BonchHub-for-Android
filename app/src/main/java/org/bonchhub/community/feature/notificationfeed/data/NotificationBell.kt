package org.bonchhub.community.feature.notificationfeed.data

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.notifications.PushType
import org.bonchhub.community.feature.announcements.data.AnnouncementsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationBellSource @Inject constructor(
    private val accounts: AccountRepository,
    private val feed: NotificationFeedRepository,
    private val announcements: AnnouncementsRepository,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val userId: Flow<String?> = accounts.account.map { it?.userId }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeUnread(): Flow<Int> = userId.flatMapLatest { id ->
        if (id == null) {
            flowOf(0)
        } else {
            combine(
                feed.observeUnreadCount(id),
                announcements.section.observe(id).map { it?.unread?.size ?: 0 },
            ) { events, notices -> events + notices }
        }
    }.distinctUntilChanged()

    suspend fun refreshIfStale() {
        val id = userId.first() ?: return
        announcements.refreshIfStale(id)
        try {
            feed.refreshIfStale(id)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
        }
    }

    fun onPushReceived(type: PushType) {
        if (type == PushType.MESSENGER_MESSAGE) return
        feed.invalidate()
        scope.launch {
            val inForeground = withContext(Dispatchers.Main) {
                ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            }
            if (!inForeground) return@launch
            val id = userId.first() ?: return@launch
            try {
                feed.refresh(id)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
            }
        }
    }
}
