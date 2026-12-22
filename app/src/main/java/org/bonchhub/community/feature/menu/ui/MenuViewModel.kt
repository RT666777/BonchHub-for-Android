package org.bonchhub.community.feature.menu.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.notifications.push.PushTokenRegistrar
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.dating.domain.DatingBadgeSource
import org.bonchhub.community.feature.groupboard.data.GroupBoardRepository
import org.bonchhub.community.feature.groupboard.domain.GroupBoardRules
import org.bonchhub.community.feature.groupboard.domain.GroupMenuBadge
import org.bonchhub.community.feature.notificationfeed.data.NotificationBellSource
import org.bonchhub.community.feature.tasks.domain.TaskBadgeSource
import org.bonchhub.community.feature.tasks.domain.MenuTaskBadge
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class MenuUiState(
    val accountName: String? = null,
    val groupName: String? = null,
    val tasks: MenuTaskBadge? = null,
    val groupBoard: GroupMenuBadge = GroupMenuBadge(),
    val datingLikes: Int = 0,
    val notificationsUnread: Int = 0,
) {
    val isAccountLinked: Boolean get() = accountName != null

    fun isLocked(entry: MenuEntry): Boolean = entry.requiresAccount && !isAccountLinked
}

@HiltViewModel
class MenuViewModel @Inject constructor(
    private val accounts: AccountRepository,
    private val pushTokens: PushTokenRegistrar,
    userPreferences: UserPreferencesRepository,
    taskBadges: TaskBadgeSource,
    groupBoard: GroupBoardRepository,
    datingBadges: DatingBadgeSource,
    private val bell: NotificationBellSource,
    clock: AppClock,
) : ViewModel() {
    val uiState: StateFlow<MenuUiState> = combine(
        accounts.account,
        userPreferences.selectedGroup,
        taskBadges.observe(),
        groupBoard.observe(),
        if (MenuEntry.DATING.isAvailable) datingBadges.observeUnseenLikes() else flowOf(0),
    ) { account, group, badges, board, datingLikes ->
        MenuUiState(
            accountName = account?.displayName,
            groupName = group?.name,
            tasks = badges?.menu,
            groupBoard = GroupBoardRules.menuBadge(board.posts.values, board.isStaff, clock.instant()),
            datingLikes = datingLikes,
        )
    }.combine(bell.observeUnread()) { state, unread ->
        state.copy(notificationsUnread = unread)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MenuUiState(),
    )

    fun onResumed() {
        viewModelScope.launch { bell.refreshIfStale() }
    }

    fun onSignOut() {
        viewModelScope.launch {
            val deviceToken = runCatching { pushTokens.currentToken() }.getOrNull()
            accounts.signOut(deviceToken)
            pushTokens.forgetRegistration()
        }
    }
}
