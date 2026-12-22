package org.bonchhub.community.feature.groupboard.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import org.bonchhub.community.core.designsystem.component.SkeletonBlock
import org.bonchhub.community.core.designsystem.component.SkeletonLine
import org.bonchhub.community.core.designsystem.component.bonchSheetPaneTransform
import org.bonchhub.community.core.designsystem.component.rememberSkeletonAlpha
import org.bonchhub.community.core.ui.rememberLastNonNull
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.R
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionRow
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.BonchTextField
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.rememberBonchSheetHandle
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.feed.ui.feedRelativeText
import org.bonchhub.community.feature.groupboard.data.GroupBoardException
import org.bonchhub.community.feature.groupboard.data.GroupBoardReports
import org.bonchhub.community.feature.groupboard.data.GroupBoardRepository
import org.bonchhub.community.feature.groupboard.domain.GroupPost
import org.bonchhub.community.feature.tasks.ui.components.TaskLessonSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

@Immutable
data class GroupPostSheetState(
    val post: GroupPost? = null,
    val isGone: Boolean = false,
    val now: Instant = Instant.EPOCH,
)

@HiltViewModel
class GroupPostSheetViewModel @Inject constructor(
    private val repository: GroupBoardRepository,
    private val reports: GroupBoardReports,
    private val clock: AppClock,
    @param:ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val postId = MutableStateFlow<Long?>(null)
    private val fallback = MutableStateFlow<GroupPost?>(null)

    private val checked = MutableStateFlow(false)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<GroupPostSheetState> = postId.flatMapLatest { id ->
        if (id == null) {
            flowOf(GroupPostSheetState())
        } else {
            combine(repository.observe(), fallback, checked) { state, seed, asked ->
                val post = state.posts[id]
                GroupPostSheetState(
                    post = post ?: seed?.takeIf { it.id == id && !asked },
                    isGone = post == null && asked,
                    now = clock.instant(),
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GroupPostSheetState())

    fun open(id: Long, seed: GroupPost?) {
        fallback.value = seed
        checked.value = false
        postId.value = id
        viewModelScope.launch {
            var post = seed ?: repository.post(id)
            if (post == null) {
                repository.refresh()
                post = repository.post(id)
            }
            checked.value = true
            if (post != null && post.isAnnouncement && !post.isRead && !post.isMine) repository.markRead(listOf(id))
        }
    }

    suspend fun delete(id: Long): Throwable? = appScope.async { attempt { repository.delete(id) } }.await()

    suspend fun report(post: GroupPost, subject: String, description: String): Throwable? = appScope.async {
        attempt {
            reports.report(subject, description, post.id, post.groupId, post.title, post.body, post.author?.userId)
        }
    }.await()
}

internal suspend fun attempt(block: suspend () -> Unit): Throwable? = try {
    block()
    null
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (error: Exception) {
    error
}

internal fun failureText(error: Throwable?, fallback: String): String? = when {
    error == null -> null
    error.isShownAsRateLimitAlert -> null
    error is GroupBoardException.Refused && !error.serverMessage.isNullOrBlank() -> error.serverMessage
    else -> fallback
}

private enum class SheetMode { DETAILS, DELETE, REPORT }

@Composable
fun GroupPostSheet(
    postId: Long,
    seed: GroupPost?,
    onDismiss: () -> Unit,
    onEdit: (GroupPost) -> Unit,
    onMessage: (String) -> Unit,
    onOpenDay: ((LocalDate) -> Unit)? = null,
    viewModel: GroupPostSheetViewModel = hiltViewModel(key = "group-post-sheet"),
) {
    LaunchedEffect(postId) { viewModel.open(postId, seed) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val handle = rememberBonchSheetHandle()
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(SheetMode.DETAILS) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val haptics = LocalHaptics.current
    val resources = LocalContext.current.resources
    val failed = stringResource(R.string.group_board_failed_action)

    val leave: (() -> Unit) -> Unit = { next ->
        scope.launch {
            handle.close()
            onDismiss()
            next()
        }
    }

    BonchModalSheet(onDismissRequest = onDismiss, handle = handle) {
        val visiblePost = state.post ?: seed?.takeIf { it.id == postId && !state.isGone }
        val phase = when {
            visiblePost != null -> PostPhase.POST
            state.isGone -> PostPhase.GONE
            else -> PostPhase.LOADING
        }
        AnimatedContent(
            targetState = phase,
            transitionSpec = { bonchSheetPaneTransform() },
            label = "group-post-phase",
        ) { shown ->
            when (shown) {
                PostPhase.LOADING -> PostSkeleton()
                PostPhase.GONE -> MessageState(
                    icon = BonchIcons.Campaign,
                    title = stringResource(R.string.group_board_post_gone_title),
                    body = stringResource(R.string.group_board_post_gone_body),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                )
                PostPhase.POST -> {
                    val post = (state.post ?: seed?.takeIf { it.id == postId && !state.isGone }) ?: return@AnimatedContent
                    AnimatedContent(
                        targetState = mode,
                        transitionSpec = { bonchSheetPaneTransform() },
                        label = "group-post-sheet",
                    ) { current ->
                        when (current) {
                            SheetMode.DETAILS -> PostDetails(
                                post = post,
                                now = state.now,
                                onMessage = onMessage,
                                onOpenDay = onOpenDay?.let { open -> { day: LocalDate -> leave { open(day) } } },
                                onEdit = { leave { onEdit(post) } },
                                onReport = { mode = SheetMode.REPORT },
                                onDelete = { mode = SheetMode.DELETE },
                            )

                            SheetMode.DELETE -> ConfirmPane(
                                title = stringResource(R.string.group_board_delete_confirm),
                                body = stringResource(R.string.group_board_delete_body),
                                confirm = stringResource(R.string.group_board_delete_for_all),
                                busy = busy,
                                error = error,
                                onConfirm = {
                                    busy = true
                                    error = null
                                    scope.launch {
                                        val failure = viewModel.delete(post.id)
                                        busy = false
                                        if (failure == null) {
                                            haptics.confirm()
                                            leave { onMessage(resources.getString(R.string.group_board_deleted)) }
                                        } else {
                                            error = failureText(failure, failed)
                                        }
                                    }
                                },
                                onCancel = {
                                    error = null
                                    mode = SheetMode.DETAILS
                                },
                            )

                            SheetMode.REPORT -> ReportPane(
                                busy = busy,
                                error = error,
                                onSend = { text ->
                                    busy = true
                                    error = null
                                    scope.launch {
                                        val subject = resources.getString(
                                            if (post.isAnnouncement) R.string.group_board_report_subject_announcement else R.string.group_board_report_subject_homework,
                                        )
                                        val failure = viewModel.report(post, subject, text)
                                        busy = false
                                        if (failure == null) {
                                            leave { onMessage(resources.getString(R.string.group_board_report_sent)) }
                                        } else {
                                            error = failureText(failure, failed)
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class PostPhase { LOADING, GONE, POST }

@Composable
private fun PostSkeleton() {
    val alpha = rememberSkeletonAlpha()
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SkeletonBlock(width = 40.dp, height = 40.dp, alpha = alpha, modifier = Modifier.clip(CircleShape))
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SkeletonBlock(width = 140.dp, height = 14.dp, alpha = alpha)
                SkeletonBlock(width = 90.dp, height = 12.dp, alpha = alpha)
            }
        }
        SkeletonBlock(width = 220.dp, height = 22.dp, alpha = alpha)
        SkeletonLine(height = 14.dp, alpha = alpha)
        SkeletonLine(height = 14.dp, alpha = alpha)
        SkeletonBlock(width = 180.dp, height = 14.dp, alpha = alpha)
    }
}

@Composable
private fun PostDetails(
    post: GroupPost,
    now: Instant,
    onMessage: (String) -> Unit,
    onOpenDay: ((LocalDate) -> Unit)?,
    onEdit: () -> Unit,
    onReport: () -> Unit,
    onDelete: () -> Unit,
) {
    val resources = LocalContext.current.resources
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp)
            .padding(bottom = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val name = GroupBoardText.headerName(resources, post)
            GroupAuthorHeader(
                name = name,
                avatarName = post.author?.name ?: name,
                caption = GroupBoardText.role(resources, post.author?.role) +
                    stringResource(R.string.group_board_meta_separator) + feedRelativeText(post.createdAt, now),
            )
            if (post.isImportant) GroupImportantBadge()
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(post.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    post.body?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                }
            }
            post.subgroup?.let { subgroup ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(BonchIcons.Group, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.group_board_subgroup_line, subgroup),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (post.attachments.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            BonchSectionHeader(stringResource(R.string.group_board_attachments))
            GroupAttachmentsView(attachments = post.attachments, onMessage = onMessage)
        }

        post.lesson?.let { lesson ->
            Spacer(Modifier.height(8.dp))
            BonchSectionHeader(stringResource(R.string.group_board_lesson))
            BonchListRow(
                shape = BonchListDefaults.RowShape,
                onClick = onOpenDay?.let { open -> { open(lesson.day) } },
            ) {
                TaskLessonSummary(lesson = lesson, showsDay = true, modifier = Modifier.weight(1f))
                if (onOpenDay != null) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.group_board_open_day),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        val read = post.readCount
        val audience = post.audienceCount
        if (post.isAnnouncement && read != null && audience != null) {
            Spacer(Modifier.height(BonchListDefaults.RowSpacing * 4))
            BonchListRow(shape = BonchListDefaults.RowShape) { GroupReadProgress(read, audience) }
        }

        val actions = buildList {
            if (post.canEdit && post.isPublished) {
                add(BonchAction(Icons.Default.Edit, resources.getString(R.string.group_board_edit), onClick = onEdit))
            }
            if (!post.canEdit && !post.isMine) {
                add(BonchAction(BonchIcons.Flag, resources.getString(R.string.group_board_report), onClick = onReport))
            }
            if (post.canDelete) {
                add(BonchAction(Icons.Default.Delete, resources.getString(R.string.group_board_delete_for_all), isDestructive = true, onClick = onDelete))
            }
        }
        if (actions.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            BonchListSection(items = actions) { action, shape -> BonchActionRow(action = action, shape = shape) }
        }
    }
}

@Composable
private fun ConfirmPane(
    title: String,
    body: String,
    confirm: String,
    busy: Boolean,
    error: String?,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val shownError = rememberLastNonNull(error)
        AnimatedVisibility(
            visible = error != null,
            enter = expandVertically(BonchMotion.Expand) + fadeIn(BonchMotion.Effects),
            exit = shrinkVertically(BonchMotion.Expand) + fadeOut(BonchMotion.Effects),
        ) {
            Text(
                shownError.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onConfirm,
            enabled = !busy,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            ButtonBusy(busy, spinnerColor = MaterialTheme.colorScheme.onError) { Text(confirm) }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_cancel))
        }
    }
}

@Composable
private fun ReportPane(busy: Boolean, error: String?, onSend: (String) -> Unit) {
    val text = rememberTextFieldState()
    val canSend by remember { derivedStateOf { text.text.isNotBlank() } }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 24.dp)) {
        Text(
            stringResource(R.string.group_board_report_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
        BonchTextField(state = text, placeholder = stringResource(R.string.group_board_report_hint), minHeight = 120.dp)
        BonchSectionFooter(error ?: stringResource(R.string.group_board_report_footer))
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { onSend(text.text.toString().trim()) },
            enabled = canSend && !busy,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
        ) {
            ButtonBusy(busy, spinnerColor = MaterialTheme.colorScheme.onSurfaceVariant) { Text(stringResource(R.string.group_board_report_send)) }
        }
    }
}

@Composable
private fun ButtonBusy(busy: Boolean, spinnerColor: androidx.compose.ui.graphics.Color, label: @Composable () -> Unit) {
    AnimatedContent(
        targetState = busy,
        transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
        contentAlignment = Alignment.Center,
        label = "button-busy",
    ) { sending ->
        if (sending) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = spinnerColor)
        } else {
            label()
        }
    }
}
