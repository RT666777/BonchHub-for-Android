package org.bonchhub.community.feature.groupboard.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.R
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.groupboard.data.GroupBoardRepository
import org.bonchhub.community.feature.groupboard.domain.GroupBoardRules
import org.bonchhub.community.feature.groupboard.domain.GroupBoardState
import org.bonchhub.community.feature.groupboard.domain.GroupOverview
import org.bonchhub.community.feature.groupboard.domain.GroupPost
import org.bonchhub.community.feature.groupboard.domain.HomeworkLayout
import org.bonchhub.community.feature.tasks.data.TasksRepository
import org.bonchhub.community.feature.tasks.domain.TaskItem
import org.bonchhub.community.navigation.GroupBoardDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

enum class GroupBoardTab { ANNOUNCEMENTS, HOMEWORK }

const val GROUP_BOARD_NOTICE = "group_board_notice"

@Singleton
class GroupBoardTabMemory @Inject constructor() {
    @Volatile var tab: GroupBoardTab = GroupBoardTab.ANNOUNCEMENTS
}

@Immutable
data class GroupBoardUiState(
    val board: GroupBoardState = GroupBoardState.Unknown,
    val tab: GroupBoardTab = GroupBoardTab.ANNOUNCEMENTS,
    val announcements: List<GroupPost> = emptyList(),
    val proposals: List<GroupPost> = emptyList(),
    val rejected: List<GroupPost> = emptyList(),
    val homework: HomeworkLayout = HomeworkLayout(emptyList(), emptyList(), emptyList()),
    val copies: Map<Long, TaskItem> = emptyMap(),
    val hiddenExpanded: Boolean = false,
    val isRefreshing: Boolean = false,
    val failed: Boolean = false,
    val busyPostId: Long? = null,
    val today: LocalDate = LocalDate.MIN,
    val now: Instant = Instant.EPOCH,
) {
    val overview: GroupOverview? get() = board.overview
    val isStaff: Boolean get() = board.isStaff
}

sealed interface GroupBoardEvent {
    data class Message(@param:StringRes val text: Int, val args: List<Any> = emptyList()) : GroupBoardEvent

    data class ServerMessage(val text: String) : GroupBoardEvent

    data class OpenTask(val clientId: String) : GroupBoardEvent
}

@HiltViewModel
class GroupBoardViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: GroupBoardRepository,
    private val tasks: TasksRepository,
    private val tabMemory: GroupBoardTabMemory,
    private val clock: AppClock,
    @param:ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<GroupBoardDestination>()
    private val tab = MutableStateFlow(tabMemory.tab)
    private val hiddenExpanded = MutableStateFlow(false)
    private val isRefreshing = MutableStateFlow(false)
    private val busy = MutableStateFlow<Long?>(null)

    private val events = Channel<GroupBoardEvent>(Channel.BUFFERED)
    val eventFlow: Flow<GroupBoardEvent> = events.receiveAsFlow()

    private val _sheetPostId = MutableStateFlow(savedStateHandle.get<Long>(KEY_SHEET))
    val sheetPostId: StateFlow<Long?> = _sheetPostId
    private val handle = savedStateHandle

    private val copies = tasks.observe().map { snapshot ->
        snapshot?.tasks.orEmpty().mapNotNull { task -> task.shared?.postId?.let { it to task } }.toMap()
    }

    private val ui = combine(tab, hiddenExpanded, isRefreshing, busy, repository.problem) { tab, hidden, refreshing, busy, problem ->
        Ui(tab, hidden, refreshing, busy, problem != null)
    }

    private data class Ui(val tab: GroupBoardTab, val hidden: Boolean, val refreshing: Boolean, val busy: Long?, val failed: Boolean)

    val uiState: StateFlow<GroupBoardUiState> = combine(repository.observe(), copies, ui) { board, copies, ui ->
        val now = clock.instant()
        val today = clock.today()
        val posts = board.posts.values
        GroupBoardUiState(
            board = board,
            tab = ui.tab,
            announcements = GroupBoardRules.announcementHistory(posts),
            proposals = GroupBoardRules.proposals(posts),
            rejected = GroupBoardRules.rejected(posts, board.isStaff, today),
            homework = GroupBoardRules.homework(posts, today),
            copies = copies,
            hiddenExpanded = ui.hidden,
            isRefreshing = ui.refreshing,
            failed = ui.failed,
            busyPostId = ui.busy,
            today = today,
            now = now,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GroupBoardUiState(tab = tabMemory.tab))

    init {
        repository.sync()
        tasks.sync()
        if (route.postId > 0 && handle.get<Boolean>(KEY_FOCUSED) != true) {
            handle[KEY_FOCUSED] = true
            viewModelScope.launch { focus(route.postId) }
        }
    }

    private suspend fun focus(postId: Long) {
        val board = repository.observe().filter { it.isLoaded }.first()
        val post = board.posts[postId] ?: run {
            repository.refresh()
            repository.post(postId)
        }
        if (post != null) onTab(if (post.isHomework) GroupBoardTab.HOMEWORK else GroupBoardTab.ANNOUNCEMENTS)
        val copy = tasks.findByPost(postId)
        if (copy != null) {
            events.trySend(GroupBoardEvent.OpenTask(copy.clientId))
        } else {
            openPost(postId)
        }
    }

    fun onTab(value: GroupBoardTab) {
        tab.value = value
        tabMemory.tab = value
    }

    fun openPost(postId: Long) {
        _sheetPostId.value = postId
        handle[KEY_SHEET] = postId
    }

    fun closePost() {
        _sheetPostId.value = null
        handle[KEY_SHEET] = null
    }

    fun onHiddenExpanded(expanded: Boolean) {
        hiddenExpanded.value = expanded
    }

    fun onRefresh() {
        if (isRefreshing.value) return
        isRefreshing.value = true
        viewModelScope.launch {
            val failure = repository.refresh()
            tasks.refresh()
            isRefreshing.value = false
            if (failure != null && failureText(failure, "") != null) {
                events.trySend(GroupBoardEvent.Message(R.string.group_board_refresh_failed))
            }
        }
    }

    fun onRetry() = repository.sync()

    fun onToggleCopy(copy: TaskItem) {
        appScope.launch { tasks.setCompleted(copy.clientId, !copy.isCompleted) }
    }

    fun onResolve(post: GroupPost, approve: Boolean) = act(post.id) {
        repository.resolve(post.id, approve)
        events.trySend(GroupBoardEvent.Message(if (approve) R.string.group_board_approved else R.string.group_board_rejected))
    }

    fun onWithdraw(post: GroupPost) = act(post.id) { repository.delete(post.id) }

    fun onRestore(post: GroupPost) = act(post.id) {
        repository.restore(post.id)
        events.trySend(GroupBoardEvent.Message(R.string.group_board_restored))
    }

    private fun act(postId: Long, block: suspend () -> Unit) {
        if (busy.value != null) return
        busy.value = postId
        appScope.launch {
            val failure = attempt(block)
            if (failure == null) withTimeoutOrNull(SETTLE_MILLIS) { uiState.drop(1).first() }
            busy.value = null
            report(failure)
        }
    }

    private fun report(failure: Throwable?) {
        if (failure == null) return
        val text = failureText(failure, "") ?: return
        events.trySend(if (text.isEmpty()) GroupBoardEvent.Message(R.string.group_board_failed_action) else GroupBoardEvent.ServerMessage(text))
    }

    private val pendingSubgroupFlow = MutableStateFlow<Int?>(null)
    val pendingSubgroup: StateFlow<Int?> = pendingSubgroupFlow.asStateFlow()

    fun onSubgroup(value: Int) {
        pendingSubgroupFlow.value = value
        appScope.launch {
            val failure = attempt { repository.setSubgroup(value.takeIf { it in 1..4 }) }
            pendingSubgroupFlow.compareAndSet(value, null)
            if (failure != null && failureText(failure, "") != null) {
                events.trySend(GroupBoardEvent.Message(R.string.group_board_subgroup_failed))
            }
        }
    }

    private companion object {
        const val SETTLE_MILLIS = 600L
        const val KEY_SHEET = "sheet_post"
        const val KEY_FOCUSED = "focused"
    }
}
