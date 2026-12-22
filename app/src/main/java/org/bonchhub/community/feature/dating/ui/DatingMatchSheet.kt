package org.bonchhub.community.feature.dating.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.rememberBonchSheetHandle
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.dating.domain.DatingLikeTarget
import org.bonchhub.community.feature.dating.domain.DatingMatch
import org.bonchhub.community.feature.dating.domain.DatingPhoto
import kotlinx.coroutines.launch

@Composable
fun DatingMatchSheet(
    match: DatingMatch,
    ownPhoto: DatingPhoto?,
    onAppear: () -> Unit,
    prepareChat: suspend () -> Boolean,
    onOpenChat: () -> Unit,
    onDismissed: () -> Unit,
) {
    val haptics = LocalHaptics.current
    val handle = rememberBonchSheetHandle()
    val scope = rememberCoroutineScope()
    var isOpeningChat by remember(match.id) { mutableStateOf(false) }
    var chatFailed by remember(match.id) { mutableStateOf(false) }
    LaunchedEffect(match.id) {
        haptics.confirm()
        onAppear()
    }

    BonchModalSheet(onDismissRequest = onDismissed, handle = handle) {
        BonchSheetColumn {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 20.dp),
            ) {
                Photos(match, ownPhoto)
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.dating_match_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.dating_match_body, match.profile.firstName, originLine(match)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                match.comment?.takeIf { it.isNotBlank() }?.let { comment ->
                    Spacer(Modifier.height(16.dp))
                    DatingCommentBubble(text = comment, isOwn = match.startedByMe, modifier = Modifier.widthIn(max = 300.dp))
                }
                AnimatedVisibility(visible = chatFailed) {
                    Text(
                        stringResource(R.string.dating_chat_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = {
                    if (isOpeningChat) return@Button
                    isOpeningChat = true
                    chatFailed = false
                    scope.launch {
                        if (prepareChat()) {
                            handle.close()
                            onDismissed()
                            onOpenChat()
                        } else {
                            isOpeningChat = false
                            chatFailed = true
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(DatingMetrics.ControlHeight),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isOpeningChat) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Icon(BonchIcons.Chat, contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                    Text(stringResource(R.string.dating_write), style = MaterialTheme.typography.titleMedium)
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = {
                    scope.launch {
                        handle.close()
                        onDismissed()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(DatingMetrics.ControlHeight),
            ) {
                Text(stringResource(R.string.dating_match_later), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun Photos(match: DatingMatch, ownPhoto: DatingPhoto?) {
    val pair = stringResource(R.string.dating_match_pair, match.profile.firstName)
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.clearAndSetSemantics { contentDescription = pair },
    ) {
        DatingPhotoView(ownPhoto, Modifier.size(76.dp).clip(CircleShape))
        DatingPhotoView(match.profile.mainPhoto, Modifier.size(76.dp).clip(CircleShape))
    }
}

@Composable
private fun originLine(match: DatingMatch): String = when (val target = match.target) {
    is DatingLikeTarget.Prompt -> stringResource(
        if (match.startedByMe) R.string.dating_match_you_answer else R.string.dating_match_they_answer,
        stringResource(DatingCatalogText.prompt(target.id)),
    )
    is DatingLikeTarget.Photo -> stringResource(
        if (match.startedByMe) R.string.dating_match_you_photo else R.string.dating_match_they_photo,
    )
}
