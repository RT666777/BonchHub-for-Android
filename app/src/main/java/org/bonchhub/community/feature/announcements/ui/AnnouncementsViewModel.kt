package org.bonchhub.community.feature.announcements.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.feature.announcements.data.AnnouncementsRepository
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.announcements.domain.Announcement
import org.bonchhub.community.feature.groupboard.data.GroupBoardRepository
import org.bonchhub.community.feature.groupboard.domain.GroupBannerHead
import org.bonchhub.community.feature.groupboard.domain.GroupBoardRules
import org.bonchhub.community.feature.groupboard.domain.groupBannerHead
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class AnnouncementsUiState(
    val current: Announcement? = null,
    val group: GroupBannerHead? = null,
)

@HiltViewModel
class AnnouncementsViewModel @Inject constructor(
    private val repository: AnnouncementsRepository,
    private val accounts: AccountRepository,
    private val groupBoard: GroupBoardRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val userId = accounts.account.map { it?.userId }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<AnnouncementsUiState> = combine(
        userId.flatMapLatest { id -> id?.let(repository.section::observe) ?: flowOf(null) },
        groupBoard.observe(),
    ) { snapshot, board ->
        AnnouncementsUiState(
            current = snapshot?.unread?.firstOrNull(),
            group = groupBannerHead(GroupBoardRules.bannerAnnouncements(board.posts.values, clock.instant())),
        )
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnnouncementsUiState())

    init {
        viewModelScope.launch {
            userId.collect { id -> if (id != null) repository.refreshIfStale(id) }
        }
    }

    fun onScreenResumed() {
        viewModelScope.launch {
            val id = userId.first() ?: return@launch
            repository.refreshIfStale(id)
        }
    }

    fun onGroupRead(postId: Long) = groupBoard.markRead(listOf(postId))

    fun onDismiss() {
        viewModelScope.launch {
            val id = userId.first() ?: return@launch
            repository.dismissAll(id)
        }
    }
}
