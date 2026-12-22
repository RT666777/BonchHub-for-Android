package org.bonchhub.community.feature.teacherchats.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.ErrorState
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.SectionSkeleton
import org.bonchhub.community.core.designsystem.component.bonchListSection
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.ui.formatChatTime
import org.bonchhub.community.core.ui.formatShortDate
import org.bonchhub.community.feature.teacherchats.domain.TeacherThread
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeacherThreadsSection(
    uiState: TeacherThreadsUiState,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onOpenThread: (String) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHaptics.current

    if (!uiState.isSignedIn) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MessageState(
                icon = BonchIcons.Mail,
                title = stringResource(R.string.teacher_chats_signed_out_title),
                body = stringResource(R.string.teacher_chats_signed_out_body),
                action = { Button(onClick = onSignIn) { Text(stringResource(R.string.messages_sign_in)) } },
            )
        }
        return
    }

    val threads = uiState.threads

    PullToRefreshBox(
        isRefreshing = uiState.status.isRefreshing,
        onRefresh = {
            haptics.threshold()
            onRefresh()
        },
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
            contentPadding = contentPadding,
        ) {
            when {
                !threads.isNullOrEmpty() -> bonchListSection(
                    items = threads,
                    sectionKey = "teacher-threads",
                    key = { it.id },
                ) { thread, shape ->
                    TeacherThreadRow(
                        thread = thread,
                        today = uiState.today,
                        shape = shape,
                        onClick = { onOpenThread(thread.id) },
                    )
                }

                uiState.status.isLoading -> item(key = "skeleton") {
                    SectionSkeleton(rows = 5, showsAvatar = true)
                }

                uiState.status.error != null -> item(key = "error") {
                    ErrorState(
                        error = uiState.status.error,
                        onRetry = onRetry,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 56.dp),
                    )
                }

                threads != null -> item(key = "empty") {
                    MessageState(
                        icon = BonchIcons.Mail,
                        title = stringResource(R.string.teacher_chats_empty_title),
                        body = stringResource(R.string.teacher_chats_empty_body),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 56.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TeacherThreadRow(
    thread: TeacherThread,
    today: LocalDate,
    shape: Shape,
    onClick: () -> Unit,
) {
    val latest = thread.latest

    BonchListRow(shape = shape, onClick = onClick) {
        BonchAvatar(
            name = thread.counterparty.displayName,
            size = 48.dp,
            photoUrl = thread.counterparty.avatarUrl,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = thread.counterparty.displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                latest?.sentAt?.let { sentAt ->
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = letterStamp(sentAt, today),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.padding(top = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (latest?.hasAttachment == true) {
                    Icon(
                        imageVector = BonchIcons.AttachFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = latest?.previewLine().orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun org.bonchhub.community.feature.teacherchats.domain.TeacherLetter.previewLine(): String {
    val text = displayText.replace('\n', ' ').trim()
    return if (isOutgoing) stringResource(R.string.messages_preview_own, text) else text
}

@Composable
private fun letterStamp(instant: Instant, today: LocalDate): String {
    val date = instant.atZone(UniversityZone).toLocalDate()
    return when {
        date == today -> formatChatTime(instant)
        date == today.minusDays(1) -> stringResource(R.string.chat_day_yesterday)
        else -> formatShortDate(date)
    }
}
