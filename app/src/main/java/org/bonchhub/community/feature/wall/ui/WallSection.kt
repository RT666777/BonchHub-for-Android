package org.bonchhub.community.feature.wall.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.PhotoViewer
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.copyPlainText
import org.bonchhub.community.feature.wall.domain.WallPost
import org.bonchhub.community.feature.wall.ui.components.ReactionMenuSheet
import org.bonchhub.community.feature.wall.ui.components.WallComposerCard
import org.bonchhub.community.feature.wall.ui.components.WallPostCard
import org.bonchhub.community.feature.wall.ui.components.WallReportSheet
import org.bonchhub.community.feature.wall.ui.components.wallErrorMessage
import org.bonchhub.community.feature.wall.ui.components.wallErrorText
import kotlinx.coroutines.flow.Flow

@Stable
interface WallActions {
    fun publish()
    fun beginEditing(post: WallPost)
    fun cancelEditing()
    fun saveEditing()
    fun delete(post: WallPost)
    fun togglePin(post: WallPost)
    fun toggleReaction(emoji: String, postId: Long)
    fun report(post: WallPost, description: String)
    fun loadMore()
    fun reload()
}

@Stable
class WallSheetsState internal constructor(
    menu: Long?,
    deleting: Long?,
    reporting: Long?,
    viewing: Pair<Long, Int>?,
) {
    var menuPostId by mutableStateOf(menu)
    var deletingPostId by mutableStateOf(deleting)
    var reportingPostId by mutableStateOf(reporting)
    var viewingPhoto by mutableStateOf(viewing)

    internal companion object {
        val Saver: Saver<WallSheetsState, Any> = listSaver(
            save = { listOf(it.menuPostId, it.deletingPostId, it.reportingPostId, it.viewingPhoto?.first, it.viewingPhoto?.second) },
            restore = { saved ->
                val photoPost = saved[3] as Long?
                val photoIndex = saved[4] as Int?
                WallSheetsState(
                    menu = saved[0] as Long?,
                    deleting = saved[1] as Long?,
                    reporting = saved[2] as Long?,
                    viewing = if (photoPost != null && photoIndex != null) photoPost to photoIndex else null,
                )
            },
        )
    }
}

@Composable
fun rememberWallSheetsState(): WallSheetsState =
    rememberSaveable(saver = WallSheetsState.Saver) { WallSheetsState(null, null, null, null) }

fun LazyListScope.wallSection(
    state: WallUiState,
    composer: WallComposer?,
    editor: WallComposer?,
    sheets: WallSheetsState,
    actions: WallActions,
    showsHeader: Boolean,
    onOpenAuthor: (String) -> Unit,
    onOpenPost: (Long) -> Unit,
) {
    val capabilities = state.capabilities

    if (showsHeader) {
        item(key = "wall-header", contentType = "wall-header") {
            BonchSectionHeader(
                text = stringResource(R.string.wall_title),
                trailing = state.postsCount?.takeIf { it > 0 }?.toString(),
                modifier = Modifier.semantics { heading() },
            )
        }
    }

    when (state.phase) {
        WallPhase.LOADING -> item(key = "wall-loading", contentType = "wall-status") {
            val description = stringResource(R.string.wall_loading)
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.semantics { contentDescription = description })
            }
        }

        WallPhase.FAILED -> item(key = "wall-failed", contentType = "wall-status") {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = state.failure?.let { wallErrorText(it) } ?: stringResource(R.string.wall_error_network),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                OutlinedButton(onClick = actions::reload, modifier = Modifier.padding(top = 12.dp)) {
                    Text(stringResource(R.string.wall_retry))
                }
            }
        }

        WallPhase.LOADED -> {
            if (capabilities.canPost && composer != null) {
                item(key = "wall-composer", contentType = "wall-composer") {
                    WallComposerCard(
                        composer = composer,
                        placeholder = stringResource(
                            if (capabilities.isOwner) R.string.wall_composer_placeholder_own else R.string.wall_composer_placeholder_other,
                        ),
                        onSubmit = actions::publish,
                        modifier = Modifier.padding(top = if (showsHeader) 0.dp else 16.dp),
                    )
                }
            } else {
                capabilities.postDenial?.let { denial ->
                    item(key = "wall-denial", contentType = "wall-note") {
                        WallNote(text = denial.message, showsLock = true)
                    }
                }
            }

            if (state.posts.isEmpty()) {
                item(key = "wall-empty", contentType = "wall-note") {
                    WallNote(
                        text = stringResource(
                            when {
                                capabilities.isOwner -> R.string.wall_empty_own
                                capabilities.canPost -> R.string.wall_empty_other
                                else -> R.string.wall_empty_closed
                            },
                        ),
                        showsLock = false,
                    )
                }
            }

            items(state.posts, key = { "wall-post-${it.id}" }, contentType = { "wall-post" }) { post ->
                if (post.id == state.posts.last().id && state.canLoadMore) {
                    LaunchedEffect(post.id) { actions.loadMore() }
                }
                val isEditing = editor != null && editor.editingPostId == post.id
                Box(modifier = Modifier.animateItem().padding(top = 12.dp)) {
                    if (isEditing) {
                        WallComposerCard(
                            composer = editor,
                            placeholder = stringResource(R.string.wall_composer_placeholder_edit),
                            onSubmit = actions::saveEditing,
                            onCancelEditing = actions::cancelEditing,
                        )
                    } else {
                        WallPostCard(
                            post = post,
                            now = state.now,
                            canReact = capabilities.canReact,
                            showsComments = capabilities.canComment || post.commentsCount > 0,
                            onToggleReaction = { emoji -> actions.toggleReaction(emoji, post.id) },
                            onOpenMenu = { sheets.menuPostId = post.id },
                            onOpenPhoto = { index -> sheets.viewingPhoto = post.id to index },
                            onOpenAuthor = if (post.author.userId == state.ownerUserId) {
                                null
                            } else {
                                { onOpenAuthor(post.author.userId) }
                            },
                            onOpenComments = { onOpenPost(post.id) },
                        )
                    }
                }
            }

            if (state.isLoadingMore) {
                item(key = "wall-more", contentType = "wall-status") {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WallNote(text: String, showsLock: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        if (showsLock) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun WallSheets(
    state: WallUiState,
    sheets: WallSheetsState,
    actions: WallActions,
    events: Flow<WallUiEvent>,
    reactionFailures: Flow<Exception>,
    snackbarHostState: SnackbarHostState,
) {
    val clipboard = LocalClipboard.current
    val haptics = LocalHaptics.current
    val context = LocalContext.current
    val copiedMessage = stringResource(R.string.wall_copied)
    val reportSent = stringResource(R.string.wall_report_sent)
    val reactionFailed = stringResource(R.string.wall_error_reaction)
    var copyRequest by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(events) {
        events.collect { event ->
            when (event) {
                is WallUiEvent.ActionFailed -> snackbarHostState.showSnackbar(wallErrorMessage(event.error, context))
                WallUiEvent.ReportSent -> snackbarHostState.showSnackbar(reportSent)
            }
        }
    }
    LaunchedEffect(reactionFailures) {
        reactionFailures.collect { error ->
            if (!error.isShownAsRateLimitAlert) snackbarHostState.showSnackbar(reactionFailed)
        }
    }
    copyRequest?.let { text ->
        LaunchedEffect(text) {
            copyRequest = null
            if (clipboard.copyPlainText(text)) snackbarHostState.showSnackbar(copiedMessage)
        }
    }

    val postOf: (Long?) -> WallPost? = { id -> id?.let { wanted -> state.posts.firstOrNull { it.id == wanted } } }
    val capabilities = state.capabilities

    postOf(sheets.menuPostId)?.let { post ->
        val isOwn = post.isAuthoredBy(state.viewerId)
        ReactionMenuSheet(
            chosenReaction = post.reactions.knownMine,
            canReact = capabilities.canReact,
            onReact = { emoji -> actions.toggleReaction(emoji, post.id) },
            onDismiss = { sheets.menuPostId = null },
            actions = buildList {
                if (post.body.isNotBlank()) {
                    add(BonchAction(BonchIcons.ContentCopy, stringResource(R.string.wall_action_copy)) { copyRequest = post.body })
                }
                if (post.isEditableBy(state.viewerId, state.now)) {
                    add(BonchAction(Icons.Default.Edit, stringResource(R.string.wall_action_edit)) { actions.beginEditing(post) })
                }
                if (capabilities.isOwner) {
                    add(
                        BonchAction(
                            if (post.isPinned) BonchIcons.KeepOff else BonchIcons.PushPin,
                            stringResource(if (post.isPinned) R.string.wall_action_unpin else R.string.wall_action_pin),
                        ) {
                            haptics.toggle(!post.isPinned)
                            actions.togglePin(post)
                        },
                    )
                }
                if (!isOwn && state.viewerId != null) {
                    add(BonchAction(BonchIcons.Flag, stringResource(R.string.wall_action_report)) { sheets.reportingPostId = post.id })
                }
                if (capabilities.canDelete(post, state.viewerId)) {
                    add(
                        BonchAction(Icons.Default.Delete, stringResource(R.string.wall_action_delete), isDestructive = true) {
                            sheets.deletingPostId = post.id
                        },
                    )
                }
            },
        )
    }

    postOf(sheets.deletingPostId)?.let { post ->
        BonchConfirmSheet(
            icon = Icons.Default.Delete,
            title = stringResource(R.string.wall_delete_post_title),
            body = stringResource(R.string.wall_delete_post_body),
            confirmLabel = stringResource(R.string.wall_action_delete),
            isDestructive = true,
            onConfirm = {
                sheets.deletingPostId = null
                haptics.confirm()
                actions.delete(post)
            },
            onDismiss = { sheets.deletingPostId = null },
        )
    }

    postOf(sheets.reportingPostId)?.let { post ->
        WallReportSheet(
            placeholder = stringResource(R.string.wall_report_post_placeholder),
            footer = stringResource(R.string.wall_report_post_footer),
            onSend = { description -> actions.report(post, description) },
            onDismiss = { sheets.reportingPostId = null },
        )
    }

    sheets.viewingPhoto?.let { (postId, index) ->
        val post = postOf(postId)
        if (post == null || post.photos.isEmpty()) {
            LaunchedEffect(postId) { sheets.viewingPhoto = null }
        } else {
            PhotoViewer(
                photos = post.photos.map { it.url },
                initialIndex = index,
                onDismiss = { sheets.viewingPhoto = null },
                contentDescription = stringResource(R.string.wall_post_photo),
            )
        }
    }
}
