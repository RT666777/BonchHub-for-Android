package org.bonchhub.community.feature.wall.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.wall.domain.WallPost
import java.time.Instant

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WallPostCard(
    post: WallPost,
    now: Instant,
    canReact: Boolean,
    showsComments: Boolean,
    onToggleReaction: (String) -> Unit,
    onOpenMenu: () -> Unit,
    onOpenPhoto: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
    onOpenAuthor: (() -> Unit)? = null,
    onOpenComments: (() -> Unit)? = null,
    collapsible: Boolean = true,
) {
    val haptics = LocalHaptics.current
    val withFooter = showsComments && onOpenComments != null
    val menuLabel = stringResource(R.string.wall_post_actions)
    val doubleTap = rememberReactionDoubleTap(canReact, post.reactions.knownMine, onToggleReaction)

    Column(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(if (withFooter) BonchListDefaults.rowShape(0, 2) else BonchListDefaults.RowShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .then(doubleTap.modifier)
                .combinedClickable(
                    onClick = { onOpenComments?.invoke() },
                    onLongClick = {
                        haptics.tick()
                        onOpenMenu()
                    },
                    onLongClickLabel = menuLabel,
                    onDoubleClick = doubleTap.onDoubleClick,
                )
                .semantics { customActions = listOf(CustomAccessibilityAction(menuLabel) { onOpenMenu(); true }) }
                .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 8.dp),
        ) {
            PostHeader(post = post, now = now, onOpenAuthor = onOpenAuthor, onOpenMenu = onOpenMenu)

            Column(
                modifier = Modifier.padding(end = 12.dp, top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (post.body.isNotBlank()) {
                    WallPostText(text = post.body, collapsible = collapsible)
                }
                if (post.photos.isNotEmpty()) {
                    PhotoMosaic(photos = post.photos, onOpen = onOpenPhoto, onDoubleTap = doubleTap.onDoubleClick)
                }
                ReactionChips(
                    reactions = post.reactions,
                    canReact = canReact,
                    onToggle = onToggleReaction,
                    onAddReaction = onOpenMenu,
                )
            }
        }

        if (withFooter) {
            Spacer(Modifier.height(BonchListDefaults.RowSpacing))
            CommentsRow(
                count = post.commentsCount,
                shape = BonchListDefaults.rowShape(1, 2),
                onClick = { onOpenComments?.invoke() },
            )
        }
    }
}

@Composable
private fun PostHeader(
    post: WallPost,
    now: Instant,
    onOpenAuthor: (() -> Unit)?,
    onOpenMenu: () -> Unit,
) {
    val date = wallDateText(post.createdAt, now)
    val subtitle = if (post.editedAt != null) stringResource(R.string.wall_post_edited, date) else date
    val authorModifier = if (onOpenAuthor != null) {
        Modifier.clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onOpenAuthor)
    } else {
        Modifier
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier.weight(1f).then(authorModifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BonchAvatar(name = post.author.name, size = 40.dp, photoUrl = post.author.avatarUrl)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = post.author.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }

        if (post.isPinned) {
            Icon(
                imageVector = BonchIcons.PushPin,
                contentDescription = stringResource(R.string.wall_post_pinned),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 8.dp).size(18.dp),
            )
        }
        IconButton(onClick = onOpenMenu) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.wall_post_actions),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun CommentsRow(count: Int, shape: Shape, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = BonchIcons.Forum,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = if (count > 0) {
                pluralStringResource(R.plurals.wall_comments, count, count)
            } else {
                stringResource(R.string.wall_comment_action)
            },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clip(CircleShape),
        )
    }
}
