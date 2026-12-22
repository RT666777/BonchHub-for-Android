package org.bonchhub.community.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.media.StatusEmoji
import org.bonchhub.community.core.media.UserBadge
import org.bonchhub.community.core.ui.LocalHaptics

private val BadgeCircleSize = 96.dp
private val BadgeGlyphSize = 52.dp

@Composable
fun BadgeSheet(
    emoji: StatusEmoji,
    title: String,
    body: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BonchModalSheet(onDismissRequest = onDismiss, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp, bottom = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(BadgeCircleSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                StatusEmojiIcon(emoji, size = BadgeGlyphSize)
            }

            Spacer(Modifier.height(20.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )

            if (body.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun UserBadgeSheet(badge: UserBadge, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    BadgeSheet(
        emoji = badge.emoji,
        title = badge.title,
        body = badge.description,
        onDismiss = onDismiss,
        modifier = modifier,
    )
}

@Composable
fun UserBadgeRow(
    badges: List<UserBadge>,
    modifier: Modifier = Modifier,
    onBadgeClick: ((UserBadge) -> Unit)? = null,
    size: Dp = StatusEmojiSize,
) {
    if (badges.isEmpty()) return
    val haptics = LocalHaptics.current

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(BadgeSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        badges.forEach { badge ->
            val spoken = stringResource(R.string.badge_content_description, badge.title)
            val pressable = onBadgeClick?.let { click ->
                Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button) {
                        haptics.tick()
                        click(badge)
                    }
                    .padding(BadgeTouchPadding)
            } ?: Modifier

            StatusEmojiIcon(
                emoji = badge.emoji,
                size = size,
                modifier = pressable.semantics { contentDescription = spoken },
            )
        }
    }
}

private val BadgeSpacing = 4.dp
private val BadgeTouchPadding = 6.dp
