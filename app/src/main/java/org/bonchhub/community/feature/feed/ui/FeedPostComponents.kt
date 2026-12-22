package org.bonchhub.community.feature.feed.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.feed.domain.FeedAudience
import org.bonchhub.community.feature.feed.domain.FeedAuthor
import org.bonchhub.community.feature.feed.domain.FeedLesson
import org.bonchhub.community.feature.feed.domain.FeedPoll
import org.bonchhub.community.feature.feed.domain.FeedPollDeadline
import org.bonchhub.community.feature.feed.domain.FeedPost
import org.bonchhub.community.feature.feed.domain.FeedRelativeTime
import org.bonchhub.community.feature.feed.domain.FeedReplyPreviewReason
import org.bonchhub.community.feature.feed.domain.FeedTopReply
import org.bonchhub.community.feature.feed.domain.details
import org.bonchhub.community.feature.feed.domain.feedRelativeTime
import org.bonchhub.community.feature.feed.domain.isClosed
import org.bonchhub.community.feature.feed.domain.pollDeadline
import org.bonchhub.community.feature.feed.domain.share
import org.bonchhub.community.feature.wall.domain.ReactionCatalog
import org.bonchhub.community.feature.wall.domain.ReactionSummary
import org.bonchhub.community.feature.wall.ui.components.PhotoMosaic
import org.bonchhub.community.feature.wall.ui.components.rememberReactionDoubleTap
import org.bonchhub.community.feature.wall.ui.components.WallPostText
import org.bonchhub.community.feature.wall.ui.components.wallDateText
import java.time.Instant
import kotlin.math.roundToInt

internal object FeedMetrics {
    val RowInset = 16.dp
    val Avatar = 40.dp
    val ReplyAvatar = 36.dp
    val ColumnSpacing = 12.dp

    val TextLeading = RowInset + Avatar + ColumnSpacing
    val PillHeight = 32.dp
}

@Composable
fun feedRelativeText(at: Instant, now: Instant): String = when (val value = feedRelativeTime(at, now)) {
    FeedRelativeTime.Now -> "сейчас"
    is FeedRelativeTime.Minutes -> pluralStringResource(R.plurals.feed_relative_minutes, value.n, value.n)
    is FeedRelativeTime.Hours -> pluralStringResource(R.plurals.feed_relative_hours, value.n, value.n)
    is FeedRelativeTime.Days -> pluralStringResource(R.plurals.feed_relative_days, value.n, value.n)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FeedPostItem(
    post: FeedPost,
    now: Instant,
    onOpen: () -> Unit,
    onShowReplies: () -> Unit,
    onOpenMenu: () -> Unit,
    onShare: () -> Unit,
    onToggleReaction: (String) -> Unit,
    onVote: (Long) -> Unit,
    onRetractVote: () -> Unit,
    onOpenPhoto: (Int) -> Unit,
    onOpenAuthor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHaptics.current
    val menuLabel = stringResource(R.string.feed_post_actions)
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val preview = post.topReply
    val doubleTap = rememberReactionDoubleTap(post.capabilities.canReact, post.reactions.knownMine, onToggleReaction)
    Column(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(doubleTap.modifier)
                .combinedClickable(
                    onClick = onOpen,
                    onLongClick = {
                        haptics.tick()
                        onOpenMenu()
                    },
                    onLongClickLabel = menuLabel,
                    onDoubleClick = doubleTap.onDoubleClick,
                )
                .semantics {
                    customActions = listOf(CustomAccessibilityAction(menuLabel) { onOpenMenu(); true })
                }
                .padding(horizontal = FeedMetrics.RowInset, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.drawBehind {
                    if (preview != null) drawThreadLine(lineColor, top = FeedMetrics.Avatar.toPx() + 6.dp.toPx())
                },
            ) {
                FeedAuthorAvatar(author = post.author, size = FeedMetrics.Avatar, onOpen = onOpenAuthor)
                Spacer(Modifier.width(FeedMetrics.ColumnSpacing))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(bottom = if (preview != null) 10.dp else 0.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FeedAuthorLine(
                        author = post.author,
                        time = feedRelativeText(post.createdAt, now),
                        edited = post.editedAt != null,
                        onOpenMenu = onOpenMenu,
                        modifier = Modifier.offset(y = (-2).dp),
                    )
                    FeedPostBody(
                        post = post,
                        now = now,
                        detailed = false,
                        onVote = onVote,
                        onRetractVote = onRetractVote,
                        onOpenPhoto = onOpenPhoto,
                        onDoubleTapPhoto = doubleTap.onDoubleClick,
                    )
                    FeedPostActions(
                        post = post,
                        onToggleReaction = onToggleReaction,
                        onAddReaction = onOpenMenu,
                        onReplies = onShowReplies,
                        onShare = onShare,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            if (preview != null) {
                FeedTopReplyRow(
                    preview = preview,
                    post = post,
                    now = now,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        FeedHairline()
    }
}

@Composable
internal fun FeedHairline(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawThreadLine(color: Color, top: Float) {
    val width = 2.dp.toPx()
    val x = FeedMetrics.Avatar.toPx() / 2 - width / 2
    val height = size.height - top
    if (height <= 0f) return
    drawRoundRect(
        color = color,
        topLeft = Offset(x, top),
        size = Size(width, height),
        cornerRadius = CornerRadius(width / 2),
    )
}

@Composable
private fun FeedTopReplyRow(preview: FeedTopReply, post: FeedPost, now: Instant, modifier: Modifier = Modifier) {
    val reply = preview.reply
    Row(modifier = modifier.fillMaxWidth()) {
        FeedAuthorAvatar(author = reply.author, size = FeedMetrics.Avatar, onOpen = null)
        Spacer(Modifier.width(FeedMetrics.ColumnSpacing))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            preview.reason?.let { reason -> FeedReplyReason(reason) }
            FeedAuthorLine(
                author = reply.author,
                time = feedRelativeText(reply.createdAt, now),
                isPostAuthor = reply.author.userId == post.author.userId,
            )
            Text(
                text = if (reply.isDeleted) stringResource(R.string.feed_reply_deleted) else reply.body,
                style = MaterialTheme.typography.bodyLarge,
                color = if (reply.isDeleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            val more = post.replyCount - 1
            if (more > 0) {
                Text(
                    text = pluralStringResource(R.plurals.feed_replies_more, more, more),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun FeedReplyReason(reason: FeedReplyPreviewReason) {
    val (icon, text) = when (reason) {
        FeedReplyPreviewReason.FRIEND -> BonchIcons.People to R.string.feed_reply_preview_friend
        FeedReplyPreviewReason.ANSWERED -> BonchIcons.Reply to R.string.feed_reply_preview_answered
        FeedReplyPreviewReason.FOLLOWING -> BonchIcons.HowToReg to R.string.feed_reply_preview_following
        FeedReplyPreviewReason.AUTHOR, FeedReplyPreviewReason.POPULAR -> return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = stringResource(text),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun FeedAuthorAvatar(author: FeedAuthor, size: Dp, onOpen: (() -> Unit)?, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.feed_open_profile, author.name)
    val interaction = remember { MutableInteractionSource() }
    BonchAvatar(
        name = author.name,
        size = size,
        photoUrl = author.avatarUrl,
        modifier = modifier.then(
            if (onOpen != null && author.profileVisible) {
                Modifier
                    .feedPress(interactionSource = interaction)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = interaction,
                        indication = ripple(),
                        role = Role.Button,
                        onClickLabel = label,
                        onClick = onOpen,
                    )
            } else {
                Modifier
            },
        ),
    )
}

@Composable
internal fun FeedAuthorLine(
    author: FeedAuthor,
    time: String,
    modifier: Modifier = Modifier,
    edited: Boolean = false,
    isPostAuthor: Boolean = false,
    onOpenMenu: (() -> Unit)? = null,
) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val badgeLabel = stringResource(R.string.feed_author_badge)
    val officialLabel = stringResource(R.string.feed_official)
    val nameStyle = MaterialTheme.typography.titleSmall
    val line = remember(author, isPostAuthor, secondary, accent, badgeLabel) {
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(author.name) }
            if (author.isOfficial) {
                append('\u2009')
                appendInlineContent(OFFICIAL_MARK, officialLabel)
            }
            if (isPostAuthor) {
                append("  ")
                withStyle(SpanStyle(color = accent, fontWeight = FontWeight.Medium, fontSize = 13.sp)) { append(badgeLabel) }
            } else {
                author.group?.takeIf(String::isNotBlank)?.let { group ->
                    append("  ")
                    withStyle(SpanStyle(color = secondary, fontWeight = FontWeight.Normal)) { append(group) }
                }
            }
        }
    }
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = line,
            style = nameStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            inlineContent = OfficialMarkContent,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (edited) "$time · ${stringResource(R.string.feed_edited)}" else time,
            style = MaterialTheme.typography.bodyMedium,
            color = secondary,
            maxLines = 1,
            modifier = Modifier.padding(start = 8.dp),
        )
        if (onOpenMenu != null) {
            Box(
                modifier = Modifier
                    .padding(start = 2.dp)
                    .offset(x = 6.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onOpenMenu),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = BonchIcons.MoreHoriz,
                    contentDescription = stringResource(R.string.feed_post_actions),
                    tint = secondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

private const val OFFICIAL_MARK = "official"

private val OfficialMarkContent = mapOf(
    OFFICIAL_MARK to InlineTextContent(
        Placeholder(width = 15.sp, height = 15.sp, placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter),
    ) {
        Icon(
            imageVector = BonchIcons.Verified,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxSize(),
        )
    },
)

@Composable
internal fun FeedPostBody(
    post: FeedPost,
    now: Instant,
    detailed: Boolean,
    onVote: (Long) -> Unit,
    onRetractVote: () -> Unit,
    onOpenPhoto: (Int) -> Unit,
    onDoubleTapPhoto: (() -> Unit)?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (post.body.isNotBlank()) {
            WallPostText(text = post.body, collapsible = !detailed)
        }
        if (post.photos.isNotEmpty()) {
            PhotoMosaic(photos = post.photos, onOpen = onOpenPhoto, onDoubleTap = onDoubleTapPhoto)
        }
        post.poll?.let { poll ->
            FeedPollCard(
                poll = poll,
                now = now,
                enabled = post.capabilities.canReact,
                onVote = onVote,
                onRetractVote = onRetractVote,
            )
        }
        post.lesson?.let { FeedLessonCard(it) }
    }
}

@Composable
internal fun FeedPostActions(
    post: FeedPost,
    onToggleReaction: (String) -> Unit,
    onAddReaction: () -> Unit,
    onReplies: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val repliesLabel = if (post.replyCount > 0) {
        pluralStringResource(R.plurals.feed_replies_count, post.replyCount, post.replyCount)
    } else {
        stringResource(R.string.feed_action_reply)
    }
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        FeedReactionPills(
            reactions = post.reactions,
            canReact = post.capabilities.canReact,
            showsAdd = true,
            onToggle = onToggleReaction,
            onAdd = onAddReaction,
            modifier = Modifier.weight(1f),
        )
        if (post.acceptsReplies || post.replyCount > 0) {
            FeedPill(
                onClick = onReplies,
                contentDescription = repliesLabel,
                modifier = Modifier.padding(start = 6.dp),
            ) {
                Icon(imageVector = BonchIcons.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                if (post.replyCount > 0) FeedCount(post.replyCount)
            }
        }
        FeedPill(
            onClick = onShare,
            contentDescription = stringResource(R.string.feed_action_share),
            modifier = Modifier.padding(start = 6.dp),
        ) {
            Icon(imageVector = BonchIcons.Share, contentDescription = null, modifier = Modifier.size(16.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FeedReactionPills(
    reactions: ReactionSummary,
    canReact: Boolean,
    showsAdd: Boolean,
    onToggle: (String) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHaptics.current
    val addsReaction = showsAdd && canReact && reactions.isEmpty
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        reactions.counts.forEach { reaction ->
            val selected = reaction.emoji == reactions.knownMine
            FeedPill(
                selected = selected,
                enabled = canReact,
                onClick = {
                    haptics.toggle(!selected)
                    onToggle(reaction.emoji)
                },
                contentDescription = stringResource(
                    R.string.wall_reaction_chip,
                    ReactionCatalog.display(reaction.emoji),
                    reaction.count,
                ),
            ) {
                Text(text = ReactionCatalog.display(reaction.emoji), fontSize = 15.sp)
                FeedCount(reaction.count)
            }
        }
        if (addsReaction) {
            FeedPill(onClick = onAdd, contentDescription = stringResource(R.string.wall_reactions_add)) {
                Icon(imageVector = BonchIcons.AddReaction, contentDescription = null, modifier = Modifier.size(17.dp))
            }
        }
    }
}

@Composable
private fun FeedCount(value: Int) {
    AnimatedContent(
        targetState = value,
        transitionSpec = {
            val up = targetState > initialState
            (slideInVertically(BonchMotion.Slide) { if (up) it else -it } + fadeIn(BonchMotion.Effects)) togetherWith
                (slideOutVertically(BonchMotion.Slide) { if (up) -it else it } + fadeOut(BonchMotion.Effects))
        },
        label = "feed-count",
    ) { count ->
        Text(text = countText(count), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun FeedPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    contentDescription: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val container by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = BonchMotion.EffectsColor,
        label = "pill-container",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = BonchMotion.EffectsColor,
        label = "pill-content",
    )
    Row(
        modifier = modifier
            .feedPress(interactionSource = interaction)
            .height(FeedMetrics.PillHeight)
            .defaultMinSize(minWidth = FeedMetrics.PillHeight + 8.dp)
            .clip(CircleShape)
            .background(container)
            .clickable(
                interactionSource = interaction,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) { content() }
    }
}

@Composable
internal fun Modifier.feedPress(
    scale: Float = 0.92f,
    interactionSource: MutableInteractionSource? = null,
): Modifier {
    if (interactionSource == null) return this
    val pressed by interactionSource.collectIsPressedAsState()
    val value by animateFloatAsState(
        targetValue = if (pressed) scale else 1f,
        animationSpec = BonchMotion.Rebound,
        label = "feed-press",
    )
    return graphicsLayer {
        scaleX = value
        scaleY = value
    }
}

@Composable
internal fun FeedFollowButton(following: Boolean, inFlight: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val container by animateColorAsState(
        targetValue = if (following) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.primary,
        animationSpec = BonchMotion.EffectsColor,
        label = "follow-container",
    )
    val content by animateColorAsState(
        targetValue = if (following) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimary,
        animationSpec = BonchMotion.EffectsColor,
        label = "follow-content",
    )
    val haptics = LocalHaptics.current
    Row(
        modifier = Modifier
            .feedPress(interactionSource = interaction)
            .height(30.dp)
            .clip(CircleShape)
            .background(container)
            .clickable(
                interactionSource = interaction,
                indication = ripple(),
                enabled = !inFlight,
                role = Role.Button,
                onClick = {
                    haptics.toggle(!following)
                    onClick()
                },
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = if (following) Icons.Default.Check else Icons.Default.Add,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = stringResource(if (following) R.string.feed_following_author else R.string.feed_follow),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = content,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FeedPostHero(
    post: FeedPost,
    now: Instant,
    onOpenMenu: () -> Unit,
    onReply: () -> Unit,
    onShare: () -> Unit,
    onToggleReaction: (String) -> Unit,
    onVote: (Long) -> Unit,
    onRetractVote: () -> Unit,
    onOpenPhoto: (Int) -> Unit,
    onOpenAuthor: () -> Unit,
    follow: Boolean?,
    followInFlight: Boolean,
    onToggleFollow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHaptics.current
    val menuLabel = stringResource(R.string.feed_post_actions)
    val doubleTap = rememberReactionDoubleTap(post.capabilities.canReact, post.reactions.knownMine, onToggleReaction)
    Column(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(doubleTap.modifier)
                .combinedClickable(
                    interactionSource = null,
                    indication = null,
                    onClick = {},
                    onLongClick = {
                        haptics.tick()
                        onOpenMenu()
                    },
                    onLongClickLabel = menuLabel,
                    onDoubleClick = doubleTap.onDoubleClick,
                )
                .padding(start = FeedMetrics.RowInset, end = FeedMetrics.RowInset, top = 12.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.padding(bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FeedAuthorAvatar(author = post.author, size = 44.dp, onOpen = onOpenAuthor)
                Spacer(Modifier.width(FeedMetrics.ColumnSpacing))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = post.author.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (post.author.isOfficial) {
                            Icon(
                                imageVector = BonchIcons.Verified,
                                contentDescription = stringResource(R.string.feed_official),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 4.dp).size(17.dp),
                            )
                        }
                    }
                    val subtitle = listOfNotNull(
                        post.author.username?.let { "@$it" },
                        post.author.group?.takeIf(String::isNotBlank),
                    ).joinToString(" · ")
                    if (subtitle.isNotEmpty()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (follow != null) {
                    Spacer(Modifier.width(8.dp))
                    FeedFollowButton(following = follow, inFlight = followInFlight, onClick = onToggleFollow)
                }
                Box(
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .offset(x = 8.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onOpenMenu),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = BonchIcons.MoreHoriz,
                        contentDescription = menuLabel,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            FeedPostBody(
                post = post,
                now = now,
                detailed = true,
                onVote = onVote,
                onRetractVote = onRetractVote,
                onOpenPhoto = onOpenPhoto,
                onDoubleTapPhoto = doubleTap.onDoubleClick,
            )
            FeedPostMeta(post = post, now = now)
            FeedPostActions(
                post = post,
                onToggleReaction = onToggleReaction,
                onAddReaction = onOpenMenu,
                onReplies = onReply,
                onShare = onShare,
            )
        }
        FeedHairline()
    }
}

@Composable
private fun FeedPostMeta(post: FeedPost, now: Instant) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val text = buildString {
        append(wallDateText(post.createdAt, now))
        if (post.editedAt != null) append(" · ").append(stringResource(R.string.feed_edited_long))
        append(" · ")
        append(pluralStringResource(R.plurals.feed_views_count, post.views, countText(post.views)))
        append(" ·")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(
            imageVector = when (post.audience) {
                FeedAudience.EVERYONE -> BonchIcons.Language
                FeedAudience.GROUP -> BonchIcons.Group
                FeedAudience.FOLLOWERS -> BonchIcons.People
            },
            contentDescription = null,
            tint = secondary,
            modifier = Modifier.padding(horizontal = 4.dp).size(13.dp),
        )
        Text(
            text = stringResource(
                when (post.audience) {
                    FeedAudience.EVERYONE -> R.string.feed_audience_everyone
                    FeedAudience.GROUP -> R.string.feed_audience_group
                    FeedAudience.FOLLOWERS -> R.string.feed_audience_followers
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = secondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun FeedPollCard(
    poll: FeedPoll,
    now: Instant,
    enabled: Boolean,
    onVote: (Long) -> Unit,
    onRetractVote: () -> Unit,
) {
    val closed = poll.isClosed(now)
    val results = closed || poll.hasVoted
    val haptics = LocalHaptics.current
    val leader = if (results) poll.options.maxOfOrNull { it.votes }?.takeIf { it > 0 } else null
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(modifier = Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = BonchIcons.BarChart,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(R.string.feed_add_poll),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 6.dp).weight(1f),
            )
            Text(
                text = pollDeadlineText(poll, now),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        poll.options.forEach { option ->
            val mine = poll.myVote == option.id
            val share = if (results) poll.share(option) else 0f
            val fraction by animateFloatAsState(
                targetValue = share,
                animationSpec = BonchMotion.Rebound,
                label = "poll-share",
            )
            val interaction = remember { MutableInteractionSource() }
            val fill = if (mine) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
            Box(
                modifier = Modifier
                    .feedPress(0.98f, interaction)
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable(
                        interactionSource = interaction,
                        indication = ripple(),
                        enabled = enabled && !closed && !poll.hasVoted,
                        role = Role.Button,
                    ) {
                        haptics.tick()
                        onVote(option.id)
                    },
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .drawBehind { drawRect(fill, size = Size(size.width * fraction, size.height)) },
                )
                Row(
                    modifier = Modifier.align(Alignment.CenterStart).padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!results || mine) {
                        Icon(
                            imageVector = if (mine) BonchIcons.CheckCircle else BonchIcons.RadioUnchecked,
                            contentDescription = null,
                            tint = if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.padding(end = 10.dp).size(20.dp),
                        )
                    }
                    Text(
                        text = option.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (mine || option.votes == leader) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (results) {
                        Text(
                            text = "${(share * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.padding(horizontal = 4.dp).heightIn(min = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val votes = pluralStringResource(R.plurals.feed_votes, poll.totalVotes, poll.totalVotes)
            Text(
                text = if (poll.hasVoted) votes else "${stringResource(R.string.feed_poll_one_option)} · $votes",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (poll.hasVoted && !closed && enabled) {
                Text(
                    text = stringResource(R.string.feed_poll_retract),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) {
                            haptics.tick()
                            onRetractVote()
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun pollDeadlineText(poll: FeedPoll, now: Instant): String = when (val value = pollDeadline(poll, now)) {
    FeedPollDeadline.None -> ""
    FeedPollDeadline.Closed -> stringResource(R.string.feed_poll_closed)
    FeedPollDeadline.LessThanHour -> stringResource(R.string.feed_poll_less_than_hour)
    is FeedPollDeadline.Hours -> pluralStringResource(R.plurals.feed_poll_hours, value.n, value.n)
    is FeedPollDeadline.Days -> pluralStringResource(R.plurals.feed_poll_days, value.n, value.n)
}

@Composable
private fun FeedLessonCard(lesson: FeedLesson) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = BonchIcons.Schedule,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = lesson.subject,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (lesson.details.isNotEmpty()) {
                Text(
                    text = lesson.details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
internal fun FeedRowSkeleton(alpha: Float, lines: Int) {
    val tone = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
    Column {
        Row(modifier = Modifier.padding(horizontal = FeedMetrics.RowInset, vertical = 14.dp)) {
            Box(
                modifier = Modifier
                    .size(FeedMetrics.Avatar)
                    .graphicsLayer { this.alpha = alpha }
                    .clip(CircleShape)
                    .background(tone),
            )
            Spacer(Modifier.width(FeedMetrics.ColumnSpacing))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SkeletonBar(0.45f, 12.dp, alpha, tone)
                repeat(lines) { index ->
                    SkeletonBar(if (index == lines - 1) 0.6f else 1f, 14.dp, alpha, tone)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                    repeat(2) {
                        Box(
                            modifier = Modifier
                                .size(width = 52.dp, height = FeedMetrics.PillHeight)
                                .graphicsLayer { this.alpha = alpha }
                                .clip(CircleShape)
                                .background(tone),
                        )
                    }
                }
            }
        }
        FeedHairline()
    }
}

@Composable
private fun SkeletonBar(fraction: Float, height: Dp, alpha: Float, tone: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth(fraction)
            .height(height)
            .graphicsLayer { this.alpha = alpha }
            .clip(RoundedCornerShape(6.dp))
            .background(tone),
    )
}
