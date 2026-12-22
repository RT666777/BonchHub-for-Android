package org.bonchhub.community.feature.groupboard.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.BonchSearchField
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.SearchQueryEffect
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.search.SearchQuery
import org.bonchhub.community.core.search.filterBySearch
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.feature.groupboard.data.GroupBoardRepository
import org.bonchhub.community.feature.groupboard.domain.GroupMember
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class GroupAssistantsUiState(
    val members: List<GroupMember>? = null,
    val failed: Boolean = false,
    val maxAssistants: Int = 2,
    val busyUserId: String? = null,
) {
    val assistantCount: Int get() = members.orEmpty().count(GroupMember::isAssistant)
}

@HiltViewModel
class GroupAssistantsViewModel @Inject constructor(
    private val repository: GroupBoardRepository,
) : ViewModel() {
    private val state = MutableStateFlow(GroupAssistantsUiState())
    private val messages = Channel<String>(Channel.BUFFERED)
    val messageFlow = messages.receiveAsFlow()

    val uiState: StateFlow<GroupAssistantsUiState> = combine(state, repository.observe()) { current, board ->
        current.copy(maxAssistants = board.overview?.maxAssistants ?: current.maxAssistants)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), state.value)

    init {
        load()
    }

    fun load() {
        state.update { it.copy(failed = false) }
        viewModelScope.launch {
            val failure = attempt {
                val members = repository.members().filterNot(GroupMember::isStarosta)
                state.update { it.copy(members = members) }
            }
            if (failure != null) state.update { it.copy(failed = it.members == null) }
        }
    }

    fun onToggle(member: GroupMember, added: String, removed: String, failed: String) {
        if (state.value.busyUserId != null) return
        state.update { it.copy(busyUserId = member.userId) }
        viewModelScope.launch {
            val makeAssistant = !member.isAssistant
            val failure = attempt {
                repository.setAssistant(member.userId, makeAssistant)
                val members = repository.members().filterNot(GroupMember::isStarosta)
                state.update { it.copy(members = members) }
            }
            state.update { it.copy(busyUserId = null) }
            val text = if (failure == null) (if (makeAssistant) added else removed) else failureText(failure, failed)
            text?.let { messages.trySend(it) }
        }
    }
}

@Composable
fun GroupAssistantsRoute(onBack: () -> Unit, viewModel: GroupAssistantsViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val search = rememberTextFieldState()
    var query by remember { mutableStateOf("") }
    SearchQueryEffect(search) { query = it.trim() }
    LaunchedEffect(viewModel) { viewModel.messageFlow.collect { snackbarHostState.showSnackbar(it) } }

    DetailScaffold(
        title = stringResource(R.string.group_board_assistants_title),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            val members = uiState.members
            val phase = when {
                members == null && uiState.failed -> AssistantsPhase.FAILED
                members == null -> AssistantsPhase.LOADING
                members.isEmpty() -> AssistantsPhase.EMPTY
                else -> AssistantsPhase.LIST
            }
            AnimatedContent(
                targetState = phase,
                transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
                label = "assistants-phase",
            ) { shown ->
                when (shown) {
                    AssistantsPhase.FAILED -> MessageState(
                        icon = BonchIcons.Group,
                        title = stringResource(R.string.group_board_failed_title),
                        body = stringResource(R.string.group_board_failed_body),
                        modifier = Modifier.fillMaxWidth().padding(top = 96.dp),
                        action = { FilledTonalButton(onClick = viewModel::load) { Text(stringResource(R.string.group_board_retry)) } },
                    )

                    AssistantsPhase.LOADING -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }

                    AssistantsPhase.EMPTY -> MessageState(
                        icon = BonchIcons.Group,
                        title = stringResource(R.string.group_board_assistants_empty_title),
                        body = stringResource(R.string.group_board_assistants_empty_body),
                        modifier = Modifier.fillMaxWidth().padding(top = 96.dp),
                    )

                    AssistantsPhase.LIST -> AssistantsList(uiState, members.orEmpty(), search, query, viewModel)
                }
            }
        }
    }
}

private enum class AssistantsPhase { LOADING, FAILED, EMPTY, LIST }

@Composable
private fun AssistantsList(
    uiState: GroupAssistantsUiState,
    members: List<GroupMember>,
    search: TextFieldState,
    query: String,
    viewModel: GroupAssistantsViewModel,
) {
    val resources = LocalContext.current.resources
    val assistants = members.filter(GroupMember::isAssistant)
    val classmates = members.filterNot(GroupMember::isAssistant)
    val shown = remember(classmates, query) { classmates.filterBySearch(SearchQuery.of(query)) { listOf(it.name) } }
    val full = uiState.assistantCount >= uiState.maxAssistants
    val toggle = { member: GroupMember ->
        viewModel.onToggle(
            member,
            added = resources.getString(R.string.group_board_assistant_added, member.name),
            removed = resources.getString(R.string.group_board_assistant_removed, member.name),
            failed = resources.getString(R.string.group_board_failed_action),
        )
    }

    val searching = query.isNotEmpty()
    Column(Modifier.fillMaxSize()) {
        if (classmates.size > SEARCH_FROM) {
            BonchSearchField(state = search, placeholder = stringResource(R.string.group_board_assistants_search))
        }
        LazyColumn(
            modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 0.dp, bottom = 24.dp),
        ) {
            if (!searching) {
                item(key = "about") {
                    BonchSectionFooter(
                        pluralStringResource(R.plurals.group_board_assistants_about, uiState.maxAssistants, uiState.maxAssistants),
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }

                item(key = "assistants-header") {
                    BonchSectionHeader(
                        modifier = Modifier.animateItem(),
                        text = stringResource(R.string.group_board_assistants_section),
                        trailing = stringResource(R.string.group_board_assistants_count, assistants.size, uiState.maxAssistants),
                    )
                }
                if (assistants.isEmpty()) {
                    item(key = "assistants-none") {
                        BonchListRow(shape = BonchListDefaults.RowShape, modifier = Modifier.animateItem()) {
                            BonchRowText(
                                title = stringResource(R.string.group_board_assistants_nobody),
                                titleColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                itemsIndexed(assistants, key = { _, member -> "m-${member.userId}" }) { index, member ->
                    MemberRow(
                        member = member,
                        shape = BonchListDefaults.animatedRowShape(index, assistants.size),
                        isBusy = uiState.busyUserId == member.userId,
                        modifier = Modifier.animateItem().padding(bottom = if (index == assistants.lastIndex) 0.dp else BonchListDefaults.RowSpacing),
                    ) {
                        OutlinedButton(onClick = { toggle(member) }, enabled = uiState.busyUserId == null) {
                            Text(stringResource(R.string.group_board_assistant_remove), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            item(key = "classmates-header") {
                Column(Modifier.animateItem()) {
                    if (!searching) Spacer(Modifier.height(16.dp))
                    BonchSectionHeader(stringResource(R.string.group_board_assistants_classmates), trailing = shown.size.toString())
                    AnimatedVisibility(
                        visible = full,
                        enter = expandVertically(BonchMotion.Expand) + fadeIn(BonchMotion.Effects),
                        exit = shrinkVertically(BonchMotion.Expand) + fadeOut(BonchMotion.Effects),
                    ) {
                        BonchSectionFooter(
                            stringResource(R.string.group_board_assistants_full),
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                }
            }
            if (shown.isEmpty() && classmates.isNotEmpty()) {
                item(key = "classmates-none") {
                    MessageState(
                        icon = Icons.Default.Search,
                        title = stringResource(R.string.group_board_assistants_not_found),
                        modifier = Modifier.animateItem().fillMaxWidth().padding(vertical = 32.dp),
                    )
                }
            }
            itemsIndexed(shown, key = { _, member -> "m-${member.userId}" }) { index, member ->
                MemberRow(
                    member = member,
                    shape = BonchListDefaults.animatedRowShape(index, shown.size),
                    isBusy = uiState.busyUserId == member.userId,
                    modifier = Modifier.animateItem().padding(bottom = if (index == shown.lastIndex) 0.dp else BonchListDefaults.RowSpacing),
                ) {
                    AnimatedVisibility(
                        visible = !full,
                        enter = fadeIn(BonchMotion.Effects) + scaleIn(initialScale = 0.85f),
                        exit = fadeOut(BonchMotion.Effects) + scaleOut(targetScale = 0.85f),
                    ) {
                        FilledTonalButton(onClick = { toggle(member) }, enabled = uiState.busyUserId == null) {
                            Text(stringResource(R.string.group_board_assistant_add))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberRow(
    member: GroupMember,
    shape: Shape,
    isBusy: Boolean,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit,
) {
    BonchListRow(shape = shape, modifier = modifier) {
        BonchAvatar(name = member.name, size = 40.dp, photoUrl = member.avatarUrl)
        Spacer(Modifier.width(14.dp))
        BonchRowText(title = member.name)
        Spacer(Modifier.width(8.dp))
        AnimatedContent(
            targetState = isBusy,
            transitionSpec = {
                (fadeIn(BonchMotion.Effects) + scaleIn(initialScale = 0.85f)) togetherWith
                    (fadeOut(BonchMotion.Effects) + scaleOut(targetScale = 0.85f)) using
                    SizeTransform(clip = false) { _, _ -> BonchMotion.Expand }
            },
            contentAlignment = Alignment.CenterEnd,
            label = "member-busy",
        ) { busy ->
            if (busy) CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp) else action()
        }
    }
}

private const val SEARCH_FROM = 12
