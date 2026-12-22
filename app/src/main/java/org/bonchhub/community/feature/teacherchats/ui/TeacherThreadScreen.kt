package org.bonchhub.community.feature.teacherchats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BubbleMaxWidthFraction
import org.bonchhub.community.core.designsystem.component.BubblePosition
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.ChatDayHeader
import org.bonchhub.community.core.designsystem.component.ChatScaffold
import org.bonchhub.community.core.designsystem.component.ChatSkeleton
import org.bonchhub.community.core.designsystem.component.InPlaceSelectableText
import org.bonchhub.community.core.designsystem.component.InPlaceTextSelection
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.bubbleShape
import org.bonchhub.community.core.designsystem.component.bubbleTopSpacing
import org.bonchhub.community.core.designsystem.component.inPlaceSelectionHost
import org.bonchhub.community.core.designsystem.component.rememberInPlaceTextSelection
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.copyPlainText
import org.bonchhub.community.core.ui.formatChatTime
import org.bonchhub.community.core.ui.formatFullDate
import org.bonchhub.community.core.ui.openUrl
import org.bonchhub.community.feature.messenger.ui.components.ComposerNotice
import org.bonchhub.community.feature.teacherchats.domain.LinkCopy
import org.bonchhub.community.feature.teacherchats.domain.TeacherLetter
import org.bonchhub.community.feature.teacherchats.domain.TeacherLetterAttachment
import org.bonchhub.community.feature.teacherchats.domain.TeacherTimelineItem
import org.bonchhub.community.feature.teacherchats.domain.buildTeacherThreadTimeline
import org.bonchhub.community.feature.teacherchats.domain.linkCopyFor
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun TeacherThreadRoute(
    onBack: () -> Unit,
    onOpenTeacher: (Int) -> Unit,
    onReply: (String) -> Unit,
    viewModel: TeacherThreadViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    TeacherThreadScreen(
        uiState = uiState,
        onBack = onBack,
        onOpenTeacher = onOpenTeacher,
        onReply = onReply,
        onLetterOpened = viewModel::onLetterOpened,
    )
}

@Composable
fun TeacherThreadScreen(
    uiState: TeacherThreadUiState,
    onBack: () -> Unit,
    onOpenTeacher: (Int) -> Unit,
    onReply: (String) -> Unit,
    onLetterOpened: (TeacherLetter) -> Unit,
) {
    val thread = uiState.thread
    val listState = rememberLazyListState()
    val timeline = remember(thread) {
        thread?.letters?.let(::buildTeacherThreadTimeline).orEmpty().asReversed()
    }
    val counterparty = thread?.counterparty
    val textSelection = rememberInPlaceTextSelection()
    var actionsFor by rememberSaveable { mutableStateOf<String?>(null) }

    ChatScaffold(
        title = counterparty?.displayName ?: stringResource(R.string.chat_title_fallback),
        onBack = onBack,
        avatar = {
            BonchAvatar(
                name = counterparty?.displayName.orEmpty(),
                size = TitleAvatarSize,
                photoUrl = counterparty?.avatarUrl,
            )
        },
        actions = {
            counterparty?.teacherId?.let { teacherId ->
                IconButton(onClick = { onOpenTeacher(teacherId) }) {
                    Icon(
                        imageVector = BonchIcons.School,
                        contentDescription = stringResource(R.string.teacher_chats_open_teacher),
                    )
                }
            }
        },
        bottomBar = {
            val recipient = uiState.replyTo
            if (recipient != null) {
                ReplyBar(onClick = { onReply(recipient.id) })
            } else if (thread != null) {
                ComposerNotice(
                    icon = BonchIcons.Mail,
                    text = stringResource(R.string.teacher_chats_no_reply),
                )
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                thread != null -> LetterTimeline(
                    timeline = timeline,
                    today = uiState.today,
                    loadingBodies = uiState.loadingBodies,
                    listState = listState,
                    textSelection = textSelection,
                    onLetterOpened = onLetterOpened,
                    onLetterLongPressed = { letter ->
                        textSelection.end()
                        actionsFor = letter.id
                    },
                )

                !uiState.hasSettled -> ChatSkeleton()

                else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    MessageState(
                        icon = BonchIcons.Mail,
                        title = stringResource(R.string.teacher_chats_empty_title),
                        body = stringResource(R.string.teacher_chats_empty_body),
                    )
                }
            }
        }
    }

    val letter = actionsFor?.let { id -> thread?.letters?.firstOrNull { it.id == id } }
    if (letter != null) {
        LetterActionsSheet(
            letter = letter,
            onSelectText = { textSelection.begin(letter.id) },
            onDismiss = { actionsFor = null },
        )
    }
}

@Composable
private fun LetterActionsSheet(
    letter: TeacherLetter,
    onSelectText: () -> Unit,
    onDismiss: () -> Unit,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHaptics.current
    val text = letter.copyableText()
    val links = remember(text) { linkCopyFor(text) }

    fun copy(value: String) {
        scope.launch { clipboard.copyPlainText(value) }
        haptics.confirm()
        onDismiss()
    }

    val actions = buildList {
        add(
            BonchAction(
                icon = BonchIcons.ContentCopy,
                label = stringResource(R.string.chat_action_copy),
                onClick = { copy(text) },
            ),
        )
        add(
            BonchAction(
                icon = BonchIcons.SelectAll,
                label = stringResource(R.string.message_action_select_text),
                onClick = {
                    onDismiss()
                    onSelectText()
                },
            ),
        )
        when (links) {
            is LinkCopy.One -> add(
                BonchAction(
                    icon = BonchIcons.Link,
                    label = stringResource(R.string.message_action_copy_link),
                    onClick = { copy(links.url) },
                ),
            )

            is LinkCopy.Several -> add(
                BonchAction(
                    icon = BonchIcons.Link,
                    label = stringResource(R.string.message_action_copy_links),
                    onClick = { copy(links.joined) },
                ),
            )

            null -> Unit
        }
    }

    BonchActionSheet(actions = actions, onDismiss = onDismiss)
}

private fun TeacherLetter.copyableText(): String {
    val body = body?.takeIf { it.isNotBlank() }?.trim()
    val subject = subject.trim().takeIf { it.isNotEmpty() && it != body }
    return listOfNotNull(subject, body).joinToString("\n\n")
}

@Composable
private fun ReplyBar(onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
            Icon(BonchIcons.Reply, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.teacher_chats_reply))
        }
    }
}

@Composable
private fun LetterTimeline(
    timeline: List<TeacherTimelineItem>,
    today: LocalDate,
    loadingBodies: Set<String>,
    listState: LazyListState,
    textSelection: InPlaceTextSelection,
    onLetterOpened: (TeacherLetter) -> Unit,
    onLetterLongPressed: (TeacherLetter) -> Unit,
) {
    CenteredContent {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val maxBubbleWidth = maxWidth * BubbleMaxWidthFraction

            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.fillMaxSize().inPlaceSelectionHost(textSelection),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                items(
                    items = timeline,
                    key = { it.key },
                    contentType = {
                        when (it) {
                            is TeacherTimelineItem.Letter -> "letter"
                            is TeacherTimelineItem.DayHeader -> "day"
                        }
                    },
                ) { item ->
                    when (item) {
                        is TeacherTimelineItem.DayHeader -> ChatDayHeader(
                            label = item.date?.let { dayLabel(it, today) }
                                ?: stringResource(R.string.chat_title_fallback),
                        )

                        is TeacherTimelineItem.Letter -> LetterBubble(
                            letter = item.letter,
                            position = item.position,
                            showsMeta = item.showsMeta,
                            isLoadingBody = item.letter.id in loadingBodies,
                            maxWidth = maxBubbleWidth,
                            textSelection = textSelection,
                            onClick = { onLetterOpened(item.letter) },
                            onLongClick = { onLetterLongPressed(item.letter) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LetterBubble(
    letter: TeacherLetter,
    position: BubblePosition,
    showsMeta: Boolean,
    isLoadingBody: Boolean,
    maxWidth: Dp,
    textSelection: InPlaceTextSelection,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHaptics.current
    val isOutgoing = letter.isOutgoing
    val shape = bubbleShape(position, isOutgoing)
    val container = if (isOutgoing) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val content = if (isOutgoing) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    val body = letter.body?.takeIf { it.isNotBlank() }
    val showsSubject = letter.subject.isNotBlank() && letter.subject != body

    Row(
        modifier = Modifier.fillMaxWidth().padding(top = bubbleTopSpacing(position)),
        horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start,
    ) {
        Column(horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start) {
            Column(
                modifier = Modifier
                    .widthIn(max = maxWidth)
                    .clip(shape)
                    .background(container)
                    .combinedClickable(
                        enabled = !textSelection.isActive(letter.id),
                        onClick = onClick,
                        onLongClick = {
                            haptics.confirm()
                            onLongClick()
                        },
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                if (showsSubject) {
                    if (body == null) {
                        InPlaceSelectableText(
                            text = letter.subject,
                            key = letter.id,
                            selection = textSelection,
                            style = MaterialTheme.typography.titleSmall,
                            color = content,
                        )
                    } else {
                        Text(
                            text = letter.subject,
                            style = MaterialTheme.typography.titleSmall,
                            color = content,
                        )
                    }
                    Spacer(Modifier.size(4.dp))
                }

                when {
                    body != null -> InPlaceSelectableText(
                        text = body,
                        key = letter.id,
                        selection = textSelection,
                        style = MaterialTheme.typography.bodyLarge,
                        color = content,
                    )

                    isLoadingBody -> Text(
                        text = stringResource(R.string.teacher_chats_loading_body),
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = content.copy(alpha = SecondaryTextAlpha),
                    )

                    !showsSubject -> Text(
                        text = stringResource(R.string.teacher_chats_body_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = content.copy(alpha = SecondaryTextAlpha),
                    )
                }

                TeacherLetterAttachments(
                    attachments = letter.attachments,
                    isOutgoing = isOutgoing,
                    onOpenFile = { context.openUrl(it) },
                )
            }

            if (showsMeta) {
                Text(
                    text = letter.sentAt?.let { formatChatTime(it) } ?: letter.rawTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, start = 6.dp, end = 6.dp),
                )
            }
        }
    }
}

@Composable
internal fun TeacherLetterAttachments(
    attachments: List<TeacherLetterAttachment>,
    isOutgoing: Boolean,
    onOpenFile: (String) -> Unit,
) {
    attachments.forEach { attachment ->
        Spacer(Modifier.size(10.dp))
        AttachmentRow(
            fileName = attachment.fileName ?: stringResource(R.string.teacher_chats_attachment),
            isOutgoing = isOutgoing,
            isAvailable = attachment.fileUrl != null,
            onClick = { attachment.fileUrl?.let(onOpenFile) },
        )
    }
}

@Composable
private fun AttachmentRow(fileName: String, isOutgoing: Boolean, isAvailable: Boolean, onClick: () -> Unit) {
    val container = if (isOutgoing) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AttachmentCorner))
            .background(container)
            .clickable(enabled = isAvailable, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = BonchIcons.Download,
            contentDescription = stringResource(R.string.group_files_open),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                text = fileName,
                style = MaterialTheme.typography.labelLarge,
                color = if (isAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!isAvailable) {
                Text(
                    text = stringResource(R.string.teacher_chats_attachment_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> stringResource(R.string.chat_day_today)
    today.minusDays(1) -> stringResource(R.string.chat_day_yesterday)
    else -> formatFullDate(date)
}

private val TitleAvatarSize = 36.dp

private val AttachmentCorner = 12.dp

private const val SecondaryTextAlpha = 0.7f
