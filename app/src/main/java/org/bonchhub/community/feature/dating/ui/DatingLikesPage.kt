package org.bonchhub.community.feature.dating.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchConfirmation
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.feature.dating.data.DatingLoad
import org.bonchhub.community.feature.dating.data.DatingState
import org.bonchhub.community.feature.dating.domain.DatingIncomingLike
import org.bonchhub.community.feature.dating.domain.DatingLikeTarget
import org.bonchhub.community.feature.dating.domain.DatingMatch
import org.bonchhub.community.feature.dating.domain.DatingMode
import org.bonchhub.community.feature.dating.domain.DatingProfile
import org.bonchhub.community.feature.dating.domain.DatingRules
import org.bonchhub.community.feature.dating.domain.DatingSentLike
import org.bonchhub.community.feature.feed.ui.feedRelativeText
import java.time.Instant
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatingLikesPage(state: DatingState, viewModel: DatingViewModel, navigation: DatingRootNavigation, isShown: Boolean = true) {
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val isEmpty = state.likes.isEmpty() && state.matches.isEmpty() && state.sentLikes.isEmpty()
    val phase = when (state.likesLoad) {
        DatingLoad.Loading -> 0
        is DatingLoad.Failed -> 1
        DatingLoad.Loaded -> if (isEmpty) 2 else 3
    }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                viewModel.reloadLikesNow()
                refreshing = false
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        AnimatedContent(
            targetState = phase,
            transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
            label = "likes-phase",
            modifier = Modifier.fillMaxSize(),
        ) { shown ->
            when (shown) {
                0 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                1 -> DatingMessage(
                    icon = BonchIcons.Warning,
                    title = stringResource(R.string.dating_likes_failed),
                    body = (state.likesLoad as? DatingLoad.Failed)?.error?.let { datingErrorText(it) },
                    scrollable = true,
                    action = { Button(onClick = viewModel::reloadLikes) { Text(stringResource(R.string.dating_retry)) } },
                )
                2 -> DatingMessage(
                    icon = Icons.Outlined.FavoriteBorder,
                    title = stringResource(R.string.dating_likes_empty_title),
                    body = stringResource(R.string.dating_likes_empty_body),
                    scrollable = true,
                    action = { OutlinedButton(onClick = navigation.onOpenSettings) { Text(stringResource(R.string.dating_likes_to_profile)) } },
                )
                else -> LikesList(state, viewModel, navigation, isShown)
            }
        }
    }
}

@Composable
private fun LikesList(state: DatingState, viewModel: DatingViewModel, navigation: DatingRootNavigation, isShown: Boolean) {
    val listState = rememberLazyListState()
    var menuFor by remember { mutableStateOf<DatingIncomingLike?>(null) }
    var matchMenuFor by remember { mutableStateOf<DatingMatch?>(null) }
    val ownPreview = rememberOwnPreview(state)
    val topSections = state.matches.isNotEmpty() to state.sentLikes.isNotEmpty()
    val lastTopSections = remember { arrayOf(topSections) }
    if (lastTopSections[0] != topSections) {
        if (listState.firstVisibleItemIndex <= TOP_ITEMS && listState.firstVisibleItemScrollOffset == 0) {
            listState.requestScrollToItem(0)
        }
        lastTopSections[0] = topSections
    }
    val arrivingNew = state.likes.filter { it.isNew }.map { it.id }.toSet()
    var newIds by remember { mutableStateOf(arrivingNew) }
    LaunchedEffect(arrivingNew, isShown) {
        newIds = if (isShown) newIds + arrivingNew else arrivingNew
    }

    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(
            start = DatingMetrics.PageMargin,
            end = DatingMetrics.PageMargin,
            top = 4.dp,
            bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
        ),
        modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
    ) {
        if (state.matches.isNotEmpty()) {
            item(key = "matches-header") { SectionHeader(stringResource(R.string.dating_likes_matches), state.matches.size, Modifier.animateItem()) }
            item(key = "matches") {
                if (state.matches.size == 1) {
                    val match = state.matches.single()
                    MatchRow(
                        match = match,
                        onOpen = { navigation.onOpenProfile(match.peerUserId) },
                        onLongPress = { matchMenuFor = match },
                        modifier = Modifier.animateItem(),
                    )
                } else {
                    MatchesRail(
                        matches = state.matches,
                        onOpen = { navigation.onOpenProfile(it.peerUserId) },
                        onLongPress = { matchMenuFor = it },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
        if (state.sentLikes.isNotEmpty()) {
            item(key = "sent") {
                SentLikesEntry(state.sentLikes, onClick = navigation.onOpenSentLikes, modifier = Modifier.animateItem())
            }
        }
        if (state.matches.isNotEmpty() || state.sentLikes.isNotEmpty()) {
            item(key = "incoming-header") { SectionHeader(stringResource(R.string.dating_likes_incoming), state.likes.size, Modifier.animateItem()) }
        }
        if (state.likes.isEmpty()) {
            item(key = "incoming-none") { NoNewLikes(Modifier.animateItem()) }
        }
        items(state.likes, key = { it.id }) { like ->
            DatingLikeRow(
                like = like,
                isNew = like.id in newIds,
                own = ownPreview,
                onClick = { navigation.onOpenLike(like.id) },
                onLongClick = { menuFor = like },
                modifier = Modifier.animateItem(),
            )
        }
    }

    menuFor?.let { like ->
        BonchActionSheet(
            title = nameLine(like.profile),
            actions = listOf(dismissAction(like) { viewModel.dismiss(like) }),
            onDismiss = { menuFor = null },
        )
    }
    matchMenuFor?.let { match ->
        BonchActionSheet(
            title = nameLine(match.profile),
            actions = listOf(
                BonchAction(BonchIcons.Chat, stringResource(R.string.dating_write)) { viewModel.openChat(match.peerUserId) },
                BonchAction(BonchIcons.Description, stringResource(R.string.dating_open_profile)) { navigation.onOpenProfile(match.peerUserId) },
            ),
            onDismiss = { matchMenuFor = null },
        )
    }
}

private const val TOP_ITEMS = 4

@Composable
fun dismissAction(like: DatingIncomingLike, onConfirm: () -> Unit) = BonchAction(
    icon = Icons.Filled.Close,
    label = stringResource(R.string.dating_skip),
    isDestructive = true,
    confirm = BonchConfirmation(
        title = stringResource(R.string.dating_dismiss_title),
        body = stringResource(R.string.dating_dismiss_body, like.profile.firstName),
        confirmLabel = stringResource(R.string.dating_skip),
    ),
    onClick = onConfirm,
)

@Composable
fun withdrawAction(like: DatingSentLike, onConfirm: () -> Unit) = BonchAction(
    icon = BonchIcons.HeartBroken,
    label = stringResource(R.string.dating_withdraw),
    isDestructive = true,
    confirm = BonchConfirmation(
        title = stringResource(R.string.dating_withdraw_title),
        body = stringResource(R.string.dating_withdraw_body, like.profile.firstName),
        confirmLabel = stringResource(R.string.dating_withdraw),
    ),
    onClick = onConfirm,
)

@Composable
fun rememberOwnPreview(state: DatingState): DatingProfile? {
    val own = state.own ?: return null
    return remember(own, state.viewerAcademic, state.viewerVerified) {
        DatingRules.preview(
            draft = own.content,
            userId = own.userId,
            firstName = own.firstName,
            academic = own.academic ?: state.viewerAcademic,
            isVerifiedStudent = own.isVerifiedStudent,
            today = java.time.LocalDate.now(org.bonchhub.community.core.time.UniversityZone),
        )
    }
}

@Composable
private fun SectionHeader(title: String, count: Int, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier.padding(top = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (count > 0) {
            Text(count.toString(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun NoNewLikes(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(DatingMetrics.CardShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(16.dp),
    ) {
        Icon(Icons.Outlined.FavoriteBorder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.dating_likes_none_new), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MatchesRail(
    matches: List<DatingMatch>,
    onOpen: (DatingMatch) -> Unit,
    onLongPress: (DatingMatch) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHaptics.current
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(horizontal = DatingMetrics.PageMargin),
        modifier = modifier.fillMaxWidth().offsetToEdges(),
    ) {
        items(matches, key = { it.id }) { match ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .width(80.dp)
                    .clip(DatingMetrics.InnerShape)
                    .combinedClickable(
                        onClickLabel = stringResource(R.string.dating_open_profile),
                        onLongClick = {
                            haptics.threshold()
                            onLongPress(match)
                        },
                        onClick = { onOpen(match) },
                    )
                    .animateItem(),
            ) {
                DatingPhotoView(
                    photo = match.profile.mainPhoto,
                    contentDescription = nameLine(match.profile),
                    modifier = Modifier.size(width = 76.dp, height = 95.dp).clip(DatingMetrics.InnerShape),
                )
                Text(
                    match.profile.firstName,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun MatchRow(match: DatingMatch, onOpen: () -> Unit, onLongPress: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHaptics.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(DatingMetrics.CardShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .combinedClickable(
                onClickLabel = stringResource(R.string.dating_open_profile),
                onLongClick = {
                    haptics.threshold()
                    onLongPress()
                },
                onClick = onOpen,
            )
            .padding(16.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        DatingPhotoView(
            photo = match.profile.mainPhoto,
            modifier = Modifier.size(width = 64.dp, height = 80.dp).clip(DatingMetrics.ThumbShape),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(nameLine(match.profile), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(BonchIcons.Chat, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Text(
                    stringResource(R.string.dating_write),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
    }
}

private fun Modifier.offsetToEdges(): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val extra = DatingMetrics.PageMargin.roundToPx() * 2
        val placeable = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + extra, minWidth = constraints.minWidth + extra))
        layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
    },
)

@Composable
private fun SentLikesEntry(sent: List<DatingSentLike>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val stack = sent.take(3)
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(DatingMetrics.CardShape)
            .background(surface)
            .combinedClickable(onClick = onClick)
            .padding(16.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Box(Modifier.width(36.dp + 16.dp * (stack.size - 1))) {
            stack.asReversed().forEachIndexed { reversedIndex, like ->
                val index = stack.size - 1 - reversedIndex
                DatingPhotoView(
                    photo = like.profile.mainPhoto,
                    modifier = Modifier
                        .offset(x = 16.dp * index)
                        .size(36.dp)
                        .clip(CircleShape)
                        .border(2.dp, surface, CircleShape),
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.dating_sent_likes), style = MaterialTheme.typography.titleMedium)
            Text(
                pluralStringResource(R.plurals.dating_waiting_answer, sent.size, sent.size),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun LikeRowFrame(
    profile: DatingProfile,
    mode: DatingMode,
    createdAt: Instant,
    isNew: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    context: @Composable () -> Unit,
) {
    val haptics = LocalHaptics.current
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(DatingMetrics.CardShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .combinedClickable(
                onClickLabel = stringResource(R.string.dating_open_profile),
                onLongClick = {
                    haptics.threshold()
                    onLongClick()
                },
                onClick = onClick,
            )
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            DatingPhotoView(
                photo = profile.mainPhoto,
                modifier = Modifier.size(width = 64.dp, height = 80.dp).clip(DatingMetrics.ThumbShape),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(nameLine(profile), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (profile.isVerifiedStudent) DatingVerifiedBadge(compact = true, tint = datingVerifiedTint())
                }
                DatingModeLabel(mode)
                Text(feedRelativeText(createdAt, Instant.now()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            }
            AnimatedVisibility(visible = isNew, enter = fadeIn(BonchMotion.Effects), exit = fadeOut(BonchMotion.Effects)) {
                val newLabel = stringResource(R.string.dating_likes_new)
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .semantics { contentDescription = newLabel },
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
        }
        context()
    }
}

@Composable
fun DatingLikeRow(
    like: DatingIncomingLike,
    own: DatingProfile?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isNew: Boolean = like.isNew,
) {
    LikeRowFrame(like.profile, like.mode, like.createdAt, isNew, onClick, onLongClick, modifier) {
        DatingLikeContext(
            caption = stringResource(incomingCaption(like.target)),
            profile = own,
            target = like.target,
            comment = like.comment,
        )
    }
}

@Composable
fun DatingSentLikeRow(like: DatingSentLike, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    val mainLiked = (like.target as? DatingLikeTarget.Photo)?.id == like.profile.mainPhoto?.id
    LikeRowFrame(like.profile, like.mode, like.createdAt, isNew = false, onClick = onClick, onLongClick = onLongClick, modifier = modifier) {
        DatingLikeContext(
            caption = stringResource(
                when {
                    mainLiked -> R.string.dating_you_liked_main_photo
                    like.target is DatingLikeTarget.Photo -> R.string.dating_you_liked_photo
                    else -> R.string.dating_you_liked_answer
                },
            ),
            profile = like.profile,
            target = like.target,
            comment = like.comment,
            isOwnComment = true,
            hidesPhoto = mainLiked,
        )
    }
}

fun incomingCaption(target: DatingLikeTarget): Int =
    if (target is DatingLikeTarget.Photo) R.string.dating_liked_your_photo else R.string.dating_liked_your_answer
