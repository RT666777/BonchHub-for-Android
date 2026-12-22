package org.bonchhub.community.feature.notificationfeed.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.core.ui.LoadTrigger
import org.bonchhub.community.core.ui.ScreenLoader
import org.bonchhub.community.feature.announcements.data.AnnouncementsRepository
import org.bonchhub.community.feature.announcements.domain.AnnouncementsSnapshot
import org.bonchhub.community.feature.messenger.data.MessengerRepository
import org.bonchhub.community.feature.messenger.domain.ChatSummary
import org.bonchhub.community.feature.notificationfeed.data.NotificationFeedRepository
import org.bonchhub.community.feature.notificationfeed.domain.FeedSnapshot
import org.bonchhub.community.feature.notificationfeed.domain.NotificationCategory
import org.bonchhub.community.feature.notificationfeed.domain.NotificationCenterFeed
import org.bonchhub.community.feature.notificationfeed.domain.NotificationDay
import org.bonchhub.community.feature.notificationfeed.domain.NotificationRow
import org.bonchhub.community.feature.notificationfeed.domain.NotificationSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@Immutable
data class NotificationFeedUiState(
    val isSignedIn: Boolean? = null,
    val currentUserId: String? = null,
    val days: List<NotificationDay> = emptyList(),
    val allRows: List<NotificationRow> = emptyList(),
    val categories: List<NotificationCategory> = emptyList(),
    val unreadByCategory: Map<NotificationCategory, Int> = emptyMap(),
    val filter: NotificationCategory? = null,
    val isFeedLoaded: Boolean = false,
    val hasMore: Boolean = false,
    val isLoadingMore: Boolean = false,
    val loadMoreFailed: Boolean = false,
    val canMarkAllRead: Boolean = false,
    val canClear: Boolean = false,
    val today: LocalDate = LocalDate.of(1970, 1, 1),
    val status: LoadStatus = LoadStatus(),
) {
    val hasVisibleRows: Boolean get() = days.isNotEmpty()
}

@HiltViewModel
class NotificationFeedViewModel @Inject constructor(
    private val accounts: AccountRepository,
    private val feed: NotificationFeedRepository,
    private val announcements: AnnouncementsRepository,
    messenger: MessengerRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val loader = ScreenLoader(viewModelScope)
    private val filter = MutableStateFlow<NotificationCategory?>(null)
    private val paging = MutableStateFlow(Paging())

    private data class Paging(val isLoading: Boolean = false, val failed: Boolean = false)

    private val userId: Flow<String?> = accounts.account.map { it?.userId }.distinctUntilChanged()

    private data class Sources(
        val userId: String?,
        val feed: FeedSnapshot?,
        val announcements: AnnouncementsSnapshot?,
        val chats: List<ChatSummary>,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val sources: Flow<Sources?> = userId
        .flatMapLatest { id ->
            if (id == null) {
                flowOf(Sources(null, null, null, emptyList()))
            } else {
                combine(
                    feed.observe(id),
                    announcements.section.observe(id),
                    messenger.observeChats(),
                ) { snapshot, notices, chats -> Sources(id, snapshot, notices, chats) }
            }
        }

    val uiState: StateFlow<NotificationFeedUiState> = combine(
        sources,
        filter,
        paging,
        loader.status,
    ) { source, chosen, page, status ->
        if (source == null) return@combine NotificationFeedUiState()
        if (source.userId == null) return@combine NotificationFeedUiState(isSignedIn = false)

        val now = clock.instant()
        val rows = NotificationCenterFeed.rows(
            events = source.feed?.events.orEmpty(),
            announcements = source.announcements?.unread.orEmpty(),
            readAnnouncements = source.announcements?.read.orEmpty(),
            chats = source.chats,
            includeChats = true,
            now = now,
        )
        val categories = NotificationCenterFeed.availableCategories(rows)
        val effective = chosen?.takeIf { it in categories }
        val visible = if (effective == null) rows else rows.filter { it.category == effective }
        val events = source.feed?.events.orEmpty()
        NotificationFeedUiState(
            isSignedIn = true,
            currentUserId = source.userId,
            days = NotificationCenterFeed.days(visible, UniversityZone),
            allRows = rows,
            categories = categories,
            unreadByCategory = NotificationCenterFeed.unreadByCategory(rows),
            filter = effective,
            isFeedLoaded = source.feed != null,
            hasMore = source.feed?.hasMore == true,
            isLoadingMore = page.isLoading,
            loadMoreFailed = page.failed,
            canMarkAllRead = (source.feed?.unreadCount ?: 0) > 0 || events.any { it.isUnread } ||
                source.announcements?.unread.orEmpty().isNotEmpty(),
            canClear = events.isNotEmpty() || source.announcements?.read.orEmpty().isNotEmpty(),
            today = clock.today(),
            status = status,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotificationFeedUiState())

    init {
        viewModelScope.launch {
            userId.collect { id -> if (id != null) load(id) }
        }
    }

    fun onResumed() {
        viewModelScope.launch {
            val id = userId.first() ?: return@launch
            load(id)
        }
    }

    fun onRefresh() {
        viewModelScope.launch {
            val id = userId.first() ?: return@launch
            paging.value = Paging()
            loader.load(LoadTrigger.USER, hasContent = uiState.value.hasVisibleRows) {
                announcements.refreshQuietly(id)
                feed.refresh(id)
            }
        }
    }

    private suspend fun load(id: String) {
        val cached = feed.hasCached(id)
        loader.load(if (cached) LoadTrigger.BACKGROUND else LoadTrigger.INITIAL, hasContent = cached) {
            announcements.refreshIfStale(id)
            feed.refreshIfStale(id)
        }
    }

    fun onFilterSelected(category: NotificationCategory?) {
        filter.value = category
    }

    fun onReachedEnd() {
        val state = uiState.value
        if (!state.hasMore || state.isLoadingMore || state.loadMoreFailed) return
        loadMore()
    }

    fun onRetryLoadMore() = loadMore()

    private fun loadMore() {
        viewModelScope.launch {
            val id = userId.first() ?: return@launch
            if (paging.value.isLoading) return@launch
            paging.value = Paging(isLoading = true)
            try {
                feed.loadMore(id)
                paging.value = Paging()
            } catch (cancellation: CancellationException) {
                paging.value = Paging()
                throw cancellation
            } catch (_: Exception) {
                paging.value = Paging(failed = true)
            }
        }
    }

    fun onOpened(row: NotificationRow) = markRead(row)

    fun markRead(row: NotificationRow) {
        val id = uiState.value.currentUserId ?: return
        when (val source = row.source) {
            is NotificationSource.Event -> if (source.event.isUnread) feed.markRead(id, source.event.id)
            is NotificationSource.Notice -> if (row.isUnread) announcements.markRead(id, source.announcement.id)
            is NotificationSource.Chat -> Unit
        }
    }

    fun delete(row: NotificationRow) {
        val id = uiState.value.currentUserId ?: return
        when (val source = row.source) {
            is NotificationSource.Event -> feed.dismiss(id, source.event.id)
            is NotificationSource.Notice -> if (!row.isUnread) announcements.forget(id, source.announcement.id)
            is NotificationSource.Chat -> Unit
        }
    }

    fun markAllRead() {
        val id = uiState.value.currentUserId ?: return
        feed.markAllRead(id)
        announcements.dismissAll(id)
    }

    fun clear() {
        val id = uiState.value.currentUserId ?: return
        feed.clear(id)
        announcements.clearReadHistory(id)
        filter.update { null }
    }

    fun clearLoadError() = loader.clearError()
}

val NotificationRow.isDeletable: Boolean
    get() = when (source) {
        is NotificationSource.Event -> true
        is NotificationSource.Notice -> !isUnread
        is NotificationSource.Chat -> false
    }
