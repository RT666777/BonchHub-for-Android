package org.bonchhub.community.feature.dating.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.request.ImageRequest
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.PhotoViewer
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.ui.rememberLastNonNull
import org.bonchhub.community.feature.dating.data.DatingLoad
import org.bonchhub.community.feature.dating.data.DatingState
import org.bonchhub.community.feature.dating.domain.DatingProfile
import org.bonchhub.community.feature.dating.domain.DatingProfileStatus
import org.bonchhub.community.feature.dating.domain.DatingRules

@Composable
fun DatingDeckPage(state: DatingState, viewModel: DatingViewModel, onOpenFilters: () -> Unit) {
    val likeDraft by viewModel.likeDraft.collectAsStateWithLifecycle()
    val sentTarget = likeDraft?.takeIf { it.isSent }

    DatingBottomBarLayout(
        bar = {
            AnimatedVisibility(
                visible = state.deckLoad == DatingLoad.Loaded && state.deck.isNotEmpty(),
                enter = fadeIn(BonchMotion.Effects),
                exit = fadeOut(BonchMotion.Effects),
            ) {
                rememberLastNonNull(state.deck.firstOrNull())?.let { profile ->
                    BottomControls(state, profile, onSkip = { viewModel.skip(profile) }, onUndo = viewModel::undoSkip)
                }
            }
        },
    ) { barPadding ->
        AnimatedContent(
            targetState = state.deckPhase(),
            transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
            contentKey = { it::class },
            label = "deck-phase",
            modifier = Modifier.fillMaxSize(),
        ) { phase ->
            when (phase) {
                DeckPhase.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                is DeckPhase.Failed -> DatingMessage(
                    icon = BonchIcons.Warning,
                    title = stringResource(R.string.dating_deck_failed),
                    body = datingErrorText(phase.error),
                    action = { Button(onClick = viewModel::reloadDeck) { Text(stringResource(R.string.dating_retry)) } },
                )
                DeckPhase.Empty -> EmptyDeck(state.deckHasSkipped, viewModel::showSkippedAgain, onOpenFilters)
                DeckPhase.Profiles -> Profiles(state, viewModel, sentTarget, barPadding)
            }
        }
    }

    val firstId = state.deck.firstOrNull()?.id
    LaunchedEffect(firstId) {
        val draft = viewModel.likeDraft.value
        if (draft != null && !draft.isSent && draft.profile.id != firstId) viewModel.finishLike()
    }

    likeDraft?.let { draft ->
        DatingLikeSheet(
            draft = draft,
            onSend = viewModel::sendLike,
            onDismissed = viewModel::finishLike,
        )
    }
}

private sealed interface DeckPhase {
    data object Loading : DeckPhase
    data class Failed(val error: Throwable) : DeckPhase
    data object Empty : DeckPhase
    data object Profiles : DeckPhase
}

private fun DatingState.deckPhase(): DeckPhase = when (val load = deckLoad) {
    DatingLoad.Loading -> DeckPhase.Loading
    is DatingLoad.Failed -> DeckPhase.Failed(load.error)
    DatingLoad.Loaded -> if (deck.isEmpty()) DeckPhase.Empty else DeckPhase.Profiles
}

@Composable
private fun Profiles(state: DatingState, viewModel: DatingViewModel, sent: DatingLikeDraft?, barPadding: PaddingValues) {
    val profile = rememberLastNonNull(state.deck.firstOrNull()) ?: return
    PrefetchUpcoming(state.deck)
    AnimatedContent(
        targetState = profile,
        contentKey = { it.id },
        transitionSpec = {
            (fadeIn(BonchMotion.Effects) + slideInVertically(BonchMotion.Slide) { it / 20 }) togetherWith
                (slideOutHorizontally(BonchMotion.Slide) { -it } + fadeOut(BonchMotion.Effects))
        },
        label = "deck-card",
        modifier = Modifier.fillMaxSize(),
    ) { shown ->
        DeckCard(
            profile = shown,
            state = state,
            viewModel = viewModel,
            likedTarget = sent?.takeIf { it.profile.id == shown.id }?.target,
            barPadding = barPadding,
        )
    }
}

@Composable
private fun DeckCard(
    profile: DatingProfile,
    state: DatingState,
    viewModel: DatingViewModel,
    likedTarget: org.bonchhub.community.feature.dating.domain.DatingLikeTarget?,
    barPadding: PaddingValues,
) {
    val listState = rememberLazyListState()
    var viewerIndex by rememberSaveable(profile.id) { mutableStateOf<Int?>(null) }
    var menuOpen by remember(profile.id) { mutableStateOf(false) }
    val shared = remember(state.own) { state.own?.content?.interestIds.orEmpty().toSet() }
    val quotaExhausted = state.quota?.isExhausted == true

    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(DatingMetrics.BlockSpacing),
        contentPadding = PaddingValues(
            start = DatingMetrics.PageMargin,
            end = DatingMetrics.PageMargin,
            top = 4.dp,
            bottom = barPadding.calculateBottomPadding() + 4.dp,
        ),
        modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
    ) {
        if (state.own?.status == DatingProfileStatus.Paused) {
            item(key = "paused") {
                DatingNotice(BonchIcons.Pause, stringResource(R.string.dating_deck_paused_title), stringResource(R.string.dating_deck_paused_body), Modifier.animateItem())
            }
        }
        state.quota?.takeIf { it.isExhausted }?.let { quota ->
            item(key = "quota") {
                DatingNotice(
                    BonchIcons.Bedtime,
                    stringResource(R.string.dating_deck_quota_title),
                    stringResource(R.string.dating_deck_quota_body, resetTimeText(quota.resetsAt)),
                    Modifier.animateItem(),
                )
            }
        }
        datingProfileCard(
            profile = profile,
            sharedInterests = shared,
            actions = DatingCardActions(
                onLike = { target -> viewModel.requestLike(profile, target) },
                likedTarget = likedTarget,
                likesDimmed = quotaExhausted,
                onOpenPhoto = { viewerIndex = it },
                onMenu = { menuOpen = true },
            ),
        )
    }

    viewerIndex?.let { index ->
        PhotoViewer(
            photos = profile.photos.map { it.fullUrl },
            initialIndex = index,
            onDismiss = { viewerIndex = null },
            contentDescription = nameLine(profile),
            imageLoader = rememberDatingImageLoader(),
        )
    }
    if (menuOpen) {
        DatingProfileMenu(
            profile = profile,
            reportFooter = stringResource(R.string.dating_report_footer_deck),
            blockBody = stringResource(R.string.dating_block_body, profile.firstName),
            onReport = { description -> viewModel.report(profile, description, screen = "dating_deck", leavesDeck = true) },
            onBlock = { viewModel.block(profile) },
            onDismiss = { menuOpen = false },
        )
    }
}

@Composable
private fun PrefetchUpcoming(deck: List<DatingProfile>) {
    val loader = rememberDatingImageLoader()
    val context = LocalContext.current
    val upcoming = deck.take(3).flatMap { profile -> profile.photos.map { it.url } }
    LaunchedEffect(upcoming) {
        upcoming.forEach { url -> loader.enqueue(ImageRequest.Builder(context).data(url).build()) }
    }
}

@Composable
private fun EmptyDeck(hasSkipped: Boolean, onShowSkipped: () -> Unit, onOpenFilters: () -> Unit) {
    DatingMessage(
        icon = BonchIcons.CheckCircle,
        title = stringResource(R.string.dating_deck_empty_title),
        body = stringResource(if (hasSkipped) R.string.dating_deck_empty_body_skipped else R.string.dating_deck_empty_body),
        action = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasSkipped) {
                    Button(onClick = onShowSkipped) { Text(stringResource(R.string.dating_deck_show_skipped)) }
                }
                OutlinedButton(onClick = onOpenFilters) { Text(stringResource(R.string.dating_deck_change_filters)) }
            }
        },
    )
}

private val ControlHeight = DatingMetrics.ControlHeight

@Composable
private fun BottomControls(state: DatingState, profile: DatingProfile, onSkip: () -> Unit, onUndo: () -> Unit) {
    val haptics = LocalHaptics.current
    val undo = state.undoCandidate
    val skipLabel = stringResource(R.string.dating_skip_named, profile.firstName)
    DatingBottomBar(light = true) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Surface(
            onClick = {
                haptics.tick()
                onSkip()
            },
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 6.dp,
            modifier = Modifier
                .heightIn(min = ControlHeight)
                .widthIn(min = ControlHeight)
                .semantics { contentDescription = skipLabel },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .height(ControlHeight)
                    .animateContentSize(BonchMotion.Expand)
                    .padding(horizontal = if (undo == null) 22.dp else 16.dp),
            ) {
                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(24.dp))
                AnimatedVisibility(
                    visible = undo == null,
                    enter = fadeIn(BonchMotion.Effects) + expandHorizontally(BonchMotion.Expand),
                    exit = fadeOut(BonchMotion.Effects) + shrinkHorizontally(BonchMotion.Expand),
                ) {
                    Text(
                        stringResource(R.string.dating_skip),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = undo != null,
            enter = fadeIn(BonchMotion.Effects) + scaleIn(initialScale = 0.8f),
            exit = fadeOut(BonchMotion.Effects) + scaleOut(targetScale = 0.8f),
        ) {
            val undoHint = stringResource(R.string.dating_undo_hint)
            Surface(
                onClick = {
                    haptics.tick()
                    onUndo()
                },
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 6.dp,
                modifier = Modifier.height(ControlHeight).semantics { contentDescription = undoHint },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    UndoCountdown(key = undo?.id)
                    Text(stringResource(R.string.dating_undo), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
    }
}

@Composable
private fun UndoCountdown(key: String?) {
    val remaining = remember(key) { Animatable(1f) }
    LaunchedEffect(key) {
        remaining.animateTo(0f, tween(DatingRules.UNDO_WINDOW_MILLIS.toInt(), easing = LinearEasing))
    }
    val track = MaterialTheme.colorScheme.outlineVariant
    val ring = MaterialTheme.colorScheme.onSurfaceVariant
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(24.dp)) {
            val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            drawArc(track, 0f, 360f, useCenter = false, style = stroke)
            drawArc(ring, -90f, 360f * remaining.value, useCenter = false, style = stroke)
        }
        Icon(BonchIcons.Undo, contentDescription = null, modifier = Modifier.size(14.dp))
    }
}
