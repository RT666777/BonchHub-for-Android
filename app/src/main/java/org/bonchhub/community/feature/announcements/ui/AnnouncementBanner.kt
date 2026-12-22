package org.bonchhub.community.feature.announcements.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.rememberBonchSheetHandle
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.groupboard.domain.GroupBannerHead
import org.bonchhub.community.feature.groupboard.ui.GroupPostSheet
import java.time.LocalDate
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.openUrl
import org.bonchhub.community.feature.announcements.domain.Announcement
import org.bonchhub.community.feature.username.ui.LocalOpenUsername
import org.bonchhub.community.navigation.AppLink
import kotlinx.coroutines.launch

@Composable
fun AnnouncementBannerHost(
    state: AnnouncementsUiState,
    onDismiss: () -> Unit,
    onOpenAppLink: (AppLink) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    onGroupRead: (Long) -> Unit = {},
    onEditGroupPost: (Long) -> Unit = {},
    onOpenDay: (LocalDate) -> Unit = {},
    onMessage: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val follow: (AnnouncementLinkTarget) -> Unit = { target ->
        when (target) {
            is AnnouncementLinkTarget.InApp -> onOpenAppLink(target.link)
            is AnnouncementLinkTarget.Web -> context.openUrl(target.url)
        }
    }

    var openId by rememberSaveable { mutableStateOf<Int?>(null) }
    var openGroupPost by rememberSaveable { mutableStateOf<Long?>(null) }

    val current: BannerSlot? = state.group?.let(BannerSlot::Group) ?: state.current?.let(BannerSlot::App)
    var shown by remember { mutableStateOf(current) }
    if (current != null) shown = current

    AnimatedVisibility(
        visible = current != null,
        modifier = modifier,
        enter = expandVertically(BonchMotion.Expand, expandFrom = Alignment.Top) + fadeIn(BonchMotion.Effects),
        exit = shrinkVertically(BonchMotion.Expand, shrinkTowards = Alignment.Top) + fadeOut(BonchMotion.Effects),
    ) {
        val visible = shown ?: return@AnimatedVisibility
        AnimatedContent(
            targetState = visible,
            contentKey = BannerSlot::key,
            transitionSpec = {
                fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) using
                    SizeTransform(clip = false) { _, _ -> BonchMotion.Expand }
            },
            label = "announcement",
        ) { slot ->
            when (slot) {
                is BannerSlot.Group -> GroupAnnouncementBanner(
                    modifier = Modifier.padding(contentPadding),
                    head = slot.head,
                    onActivate = {
                        openGroupPost = slot.head.post.id
                        onGroupRead(slot.head.post.id)
                    },
                    onDismiss = { onGroupRead(slot.head.post.id) },
                )

                is BannerSlot.App -> {
                    val announcement = slot.announcement
                    val target = remember(announcement.link) { announcementLinkTarget(announcement.link) }
                    AnnouncementBanner(
                        modifier = Modifier.padding(contentPadding),
                        announcement = announcement,
                        target = target,
                        onActivate = when {
                            announcement.hasDetails -> { { openId = announcement.id } }
                            target != null -> { { follow(target) } }
                            else -> null
                        },
                        onDismiss = onDismiss,
                    )
                }
            }
        }
    }

    openGroupPost?.let { id ->
        GroupPostSheet(
            postId = id,
            seed = state.group?.post?.takeIf { it.id == id },
            onDismiss = { openGroupPost = null },
            onEdit = { post -> onEditGroupPost(post.id) },
            onMessage = onMessage,
            onOpenDay = onOpenDay,
        )
    }

    val open = openId?.let { id -> state.current?.takeIf { it.id == id } }
    if (open != null) {
        AnnouncementSheet(
            announcement = open,
            onFollow = follow,
            onDone = {
                openId = null
                onDismiss()
            },
            onClose = { openId = null },
        )
    }
}

private sealed interface BannerSlot {
    val key: String

    data class Group(val head: GroupBannerHead) : BannerSlot {
        override val key: String get() = "group-${head.post.id}"
    }

    data class App(val announcement: Announcement) : BannerSlot {
        override val key: String get() = "app-${announcement.id}"
    }
}

@Composable
private fun GroupAnnouncementBanner(
    modifier: Modifier,
    head: GroupBannerHead,
    onActivate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalHaptics.current
    val scheme = MaterialTheme.colorScheme
    val post = head.post
    val accent = with(LocalAccentPalette.current) { if (post.isImportant) orange else indigo }
    val container = if (post.isImportant) accent.container else scheme.surfaceContainerHigh
    val onContainer = if (post.isImportant) accent.onContainer else scheme.onSurface
    val secondary = if (post.isImportant) accent.onContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant

    Card(
        onClick = onActivate,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = container, contentColor = onContainer),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.Top,
        ) {
            BonchRowIcon(
                icon = if (post.isImportant) BonchIcons.Warning else BonchIcons.Campaign,
                container = if (post.isImportant) scheme.surface.copy(alpha = 0.6f) else accent.container,
                tint = if (post.isImportant) accent.accent else accent.onContainer,
            )
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f).padding(top = 1.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(if (post.isImportant) R.string.group_board_important else R.string.group_board_post_announcement),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (post.isImportant) accent.onContainer else accent.accent,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (head.total > 1) {
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = stringResource(R.string.group_board_banner_counter, head.position, head.total),
                            style = MaterialTheme.typography.labelMedium,
                            color = secondary,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
                Text(
                    text = post.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (post.bannerPreview.isNotEmpty()) {
                    Text(
                        text = post.bannerPreview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = secondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(
                onClick = {
                    haptics.confirm()
                    onDismiss()
                },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.group_board_banner_dismiss),
                    tint = secondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun AnnouncementBanner(
    modifier: Modifier,
    announcement: Announcement,
    target: AnnouncementLinkTarget?,
    onActivate: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val haptics = LocalHaptics.current
    val scheme = MaterialTheme.colorScheme
    val colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHigh)

    val body: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.Top,
        ) {
            BonchRowIcon(
                icon = BonchIcons.Campaign,
                container = scheme.primaryContainer,
                tint = scheme.onPrimaryContainer,
            )
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 1.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = announcement.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (announcement.description.isNotEmpty()) {
                    Text(
                        text = announcement.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BannerFooter(announcement = announcement, target = target)
            }
            IconButton(
                onClick = {
                    haptics.confirm()
                    onDismiss()
                },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.announcement_dismiss),
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }

    val shape = MaterialTheme.shapes.large
    if (onActivate != null) {
        Card(onClick = onActivate, modifier = modifier.fillMaxWidth(), shape = shape, colors = colors) { body() }
    } else {
        Card(modifier = modifier.fillMaxWidth(), shape = shape, colors = colors) { body() }
    }
}

@Composable
private fun BannerFooter(announcement: Announcement, target: AnnouncementLinkTarget?) {
    val action = when {
        announcement.hasDetails -> stringResource(R.string.announcement_more)
        target is AnnouncementLinkTarget.InApp -> stringResource(R.string.announcement_follow)
        target is AnnouncementLinkTarget.Web -> target.host
        else -> return
    }

    Row(
        modifier = Modifier.padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = action,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(start = 4.dp)
                .size(14.dp),
        )
    }
}

@Composable
internal fun AnnouncementSheet(
    announcement: Announcement,
    onFollow: (AnnouncementLinkTarget) -> Unit,
    onDone: (() -> Unit)?,
    onClose: () -> Unit,
) {
    val handle = rememberBonchSheetHandle()
    val scope = rememberCoroutineScope()
    val haptics = LocalHaptics.current
    val openUsername = LocalOpenUsername.current
    val target = remember(announcement.link) { announcementLinkTarget(announcement.link) }

    val leave: (() -> Unit) -> Unit = { next ->
        scope.launch {
            handle.close()
            onClose()
            next()
        }
    }
    val followFromText: (String) -> Unit = { address ->
        announcementLinkTarget(address)?.let { linked -> leave { onFollow(linked) } }
    }

    BonchModalSheet(onDismissRequest = onClose, handle = handle) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp, bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BonchRowIcon(
                    icon = BonchIcons.Campaign,
                    container = MaterialTheme.colorScheme.primaryContainer,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.announcement_eyebrow),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = announcement.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            if (announcement.description.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = announcement.description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (announcement.hasDetails) {
                Spacer(Modifier.height(20.dp))
                AnnouncementRichTextView(
                    content = announcement.details,
                    onLink = followFromText,
                    onMention = { name -> leave { openUsername(name) } },
                )
            }

            val done = {
                haptics.confirm()
                scope.launch {
                    handle.close()
                    onDone?.invoke()
                }
                Unit
            }
            if (target != null || onDone != null) Spacer(Modifier.height(28.dp))
            if (target != null) {
                Button(
                    onClick = { leave { onFollow(target) } },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = when (target) {
                            is AnnouncementLinkTarget.InApp -> Icons.AutoMirrored.Filled.ArrowForward
                            is AnnouncementLinkTarget.Web -> BonchIcons.Link
                        },
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize),
                    )
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(
                        text = when (target) {
                            is AnnouncementLinkTarget.InApp -> stringResource(R.string.announcement_follow)
                            is AnnouncementLinkTarget.Web -> stringResource(R.string.announcement_open_site, target.host)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (onDone != null) {
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = done, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.announcement_done))
                    }
                }
            } else if (onDone != null) {
                Button(onClick = done, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.announcement_done))
                }
            }
        }
    }
}
