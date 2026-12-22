package org.bonchhub.community.feature.teacherchats.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.BonchTextField
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.feature.teacherchats.data.AttachmentProblem
import org.bonchhub.community.feature.teacherchats.data.LetterProblem
import org.bonchhub.community.feature.teacherchats.data.TeacherAttachment
import org.bonchhub.community.feature.teacherchats.data.attachmentProblem
import org.bonchhub.community.feature.teacherchats.data.letterProblem
import org.bonchhub.community.feature.teacherchats.domain.TeacherRecipient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun TeacherComposeRoute(
    onBack: () -> Unit,
    viewModel: TeacherComposeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val failureMessages = mapOf(
        LoadError.NETWORK to stringResource(R.string.state_error_network_title),
        LoadError.UNAUTHORIZED to stringResource(R.string.state_error_unauthorized_title),
        LoadError.UNKNOWN to stringResource(R.string.teacher_compose_error_send),
    )
    val maybeSentMessage = stringResource(R.string.teacher_compose_maybe_sent)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is TeacherChatsEvent.Failure ->
                    failureMessages[event.error]?.let { snackbarHostState.showSnackbar(it) }
                TeacherChatsEvent.LetterMaybeSent ->
                    snackbarHostState.showSnackbar(maybeSentMessage, duration = SnackbarDuration.Long)
            }
        }
    }

    TeacherComposeScreen(
        uiState = uiState,
        initialRecipientId = viewModel.initialRecipientId,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onSend = viewModel::onSend,
        readAttachments = viewModel::readAttachments,
    )
}

@Composable
fun TeacherComposeScreen(
    uiState: TeacherComposeUiState,
    initialRecipientId: String,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onSend: (TeacherRecipient, String, String, List<TeacherAttachment>) -> Unit,
    readAttachments: suspend (List<Uri>) -> List<TeacherAttachment>,
) {
    DetailScaffold(
        title = stringResource(R.string.teacher_compose_title),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            AnimatedContent(
                targetState = uiState.sentTo,
                transitionSpec = {
                    fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects)
                },
                label = "letter-sent",
            ) { sentTo ->
                if (sentTo != null) {
                    LetterSent(recipientName = sentTo, onDone = onBack)
                } else {
                    LetterForm(
                        uiState = uiState,
                        initialRecipientId = initialRecipientId,
                        onSend = onSend,
                        readAttachments = readAttachments,
                    )
                }
            }
        }
    }
}

@Composable
private fun LetterForm(
    uiState: TeacherComposeUiState,
    initialRecipientId: String,
    onSend: (TeacherRecipient, String, String, List<TeacherAttachment>) -> Unit,
    readAttachments: suspend (List<Uri>) -> List<TeacherAttachment>,
) {
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current

    var recipientId by rememberSaveable { mutableStateOf(initialRecipientId) }
    var picking by remember { mutableStateOf(false) }
    var subject by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    var attachments by remember { mutableStateOf(emptyList<TeacherAttachment>()) }
    var rejected by remember { mutableStateOf<String?>(null) }
    var isReadingAttachments by remember { mutableStateOf(false) }

    val recipient = uiState.recipients.firstOrNull { it.id == recipientId }
    val extensionProblem = stringResource(R.string.teacher_compose_error_extension, "%s")
    val sizeProblem = stringResource(R.string.teacher_compose_error_size, "%s")
    val readProblem = stringResource(R.string.teacher_compose_error_read)

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        isReadingAttachments = true
        scope.launch {
            try {
                val picked = try {
                    readAttachments(uris)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    rejected = readProblem
                    return@launch
                }
                val refused = picked.firstNotNullOfOrNull { attachment ->
                    attachmentProblem(attachment.fileName, attachment.bytes.size.toLong())
                        ?.let { it to attachment.fileName }
                }
                rejected = when (refused?.first) {
                    AttachmentProblem.EXTENSION -> extensionProblem.format(refused.second)
                    AttachmentProblem.TOO_LARGE -> sizeProblem.format(refused.second)
                    null -> null
                }
                if (refused == null) attachments = attachments + picked
            } finally {
                isReadingAttachments = false
            }
        }
    }

    val problem = letterProblem(
        recipientId = recipient?.id,
        subject = subject,
        text = text,
        attachmentCount = attachments.size,
    )
    val canSend = problem == null && !uiState.isSending && !isReadingAttachments

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .collapsingAppBarScroll()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp)
            .padding(bottom = 32.dp),
    ) {
        BonchSectionHeader(stringResource(R.string.teacher_compose_recipient))
        BonchListRow(
            shape = BonchListDefaults.RowShape,
            onClick = { picking = true }.takeIf { uiState.recipients.isNotEmpty() },
        ) {
            BonchRowText(
                title = recipient?.name ?: stringResource(
                    if (uiState.recipients.isEmpty()) {
                        R.string.teacher_compose_no_recipients
                    } else {
                        R.string.teacher_compose_recipient_hint
                    },
                ),
                titleColor = if (recipient == null) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            if (uiState.recipients.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        BonchSectionHeader(stringResource(R.string.teacher_compose_letter_header))
        BonchTextField(
            value = subject,
            onValueChange = { subject = it },
            label = stringResource(R.string.teacher_compose_subject),
            enabled = !uiState.isSending,
            shape = BonchListDefaults.rowShape(index = 0, count = 2),
        )
        Spacer(Modifier.height(BonchListDefaults.RowSpacing))
        BonchTextField(
            value = text,
            onValueChange = { text = it },
            label = stringResource(R.string.teacher_compose_text),
            singleLine = false,
            enabled = !uiState.isSending,
            shape = BonchListDefaults.rowShape(index = 1, count = 2),
            modifier = Modifier.heightIn(min = 160.dp),
        )

        BonchSectionHeader(stringResource(R.string.teacher_compose_attachments_header))
        if (attachments.isNotEmpty()) {
            BonchListSection(items = attachments.withIndex().toList()) { (index, attachment), shape ->
                BonchListRow(shape = shape) {
                    Icon(
                        imageVector = BonchIcons.AttachFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = attachment.fileName,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { attachments = attachments.filterIndexed { position, _ -> position != index } },
                        enabled = !uiState.isSending,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = stringResource(
                                R.string.teacher_compose_remove_attachment,
                            ),
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        OutlinedButton(
            onClick = { picker.launch(arrayOf("*/*")) },
            enabled = !uiState.isSending && !isReadingAttachments,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (isReadingAttachments) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Icon(BonchIcons.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.teacher_compose_attach))
        }
        BonchSectionFooter(stringResource(R.string.teacher_compose_rules))

        rejected?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp),
            )
        }

        Spacer(Modifier.height(24.dp))
        Button(
            onClick = {
                val chosen = recipient ?: return@Button
                keyboard?.hide()
                onSend(chosen, subject, text, attachments)
            },
            enabled = canSend,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (uiState.isSending) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Text(stringResource(R.string.teacher_compose_send))
            }
        }

        if (problem != null && !uiState.isSending) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(problem.hintRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (picking) {
        RecipientSheet(
            recipients = uiState.recipients,
            selectedId = recipientId,
            onSelect = {
                recipientId = it
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun RecipientSheet(
    recipients: List<TeacherRecipient>,
    selectedId: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalHaptics.current

    BonchModalSheet(onDismissRequest = onDismiss) {
        BonchSheetColumn(title = stringResource(R.string.teacher_compose_recipient_title)) {
            BonchListSection(items = recipients) { candidate, shape ->
                BonchListRow(
                    shape = shape,
                    onClick = {
                        haptics.tick()
                        onSelect(candidate.id)
                    },
                ) {
                    BonchRowText(title = candidate.name)
                    if (candidate.id == selectedId) {
                        Spacer(Modifier.width(12.dp))
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(BonchListDefaults.RowSpacing))
        }
    }
}

@Composable
private fun LetterSent(recipientName: String, onDone: () -> Unit) {
    val haptics = LocalHaptics.current

    LaunchedEffect(Unit) { haptics.confirm() }

    Box(
        modifier = Modifier.fillMaxSize().padding(bottom = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        MessageState(
            icon = Icons.Default.CheckCircle,
            title = stringResource(R.string.teacher_compose_sent_title),
            body = stringResource(R.string.teacher_chats_sent, recipientName),
            action = {
                TextButton(onClick = onDone) {
                    Text(stringResource(R.string.suggestion_sent_done))
                }
            },
        )
    }
}

private val LetterProblem.hintRes: Int
    get() = when (this) {
        LetterProblem.NO_RECIPIENT -> R.string.teacher_compose_error_recipient
        LetterProblem.NO_SUBJECT -> R.string.teacher_compose_error_subject
        LetterProblem.EMPTY -> R.string.teacher_compose_error_empty
    }
