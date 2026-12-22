package org.bonchhub.community.feature.dating.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.rememberLastNonNull
import org.bonchhub.community.feature.dating.data.DatingPhase
import org.bonchhub.community.feature.dating.data.DatingState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.ui.graphics.lerp
import org.bonchhub.community.core.ui.LocalCollapsingAppBar
import kotlin.math.ceil
import kotlin.math.floor
import kotlinx.coroutines.launch

enum class DatingSection { DECK, LIKES }

class DatingRootNavigation(
    val onBack: () -> Unit,
    val onOpenWizard: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenLike: (likeId: String) -> Unit,
    val onOpenProfile: (userId: String) -> Unit,
    val onOpenSentLikes: () -> Unit,
    val onOpenChat: (peerUserId: String) -> Unit,
    val onSignIn: () -> Unit,
)

@Composable
fun DatingRoute(
    navigation: DatingRootNavigation,
    notice: Int = 0,
    onNoticeShown: () -> Unit = {},
    viewModel: DatingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    val noticeScope = rememberCoroutineScope()
    LaunchedEffect(notice) {
        if (notice != 0) {
            val text = resources.getString(notice)
            noticeScope.launch { snackbarHostState.showSnackbar(text) }
            onNoticeShown()
        }
    }
    DatingEvents(viewModel, snackbarHostState, onOpenChat = navigation.onOpenChat)

    DatingTheme {
        DatingScreen(state, viewModel, snackbarHostState, navigation)

        state.presentedMatch?.let { match ->
            DatingMatchSheet(
                match = match,
                ownPhoto = state.own?.content?.photos?.firstOrNull(),
                onAppear = { viewModel.sendFirstMessageIfNeeded(match) },
                prepareChat = { viewModel.prepareChat(match.peerUserId) },
                onOpenChat = { navigation.onOpenChat(match.peerUserId) },
                onDismissed = viewModel::dismissMatch,
            )
        }
    }
}

@Composable
fun DatingEvents(
    viewModel: DatingViewModel,
    snackbarHostState: SnackbarHostState,
    onOpenChat: (String) -> Unit = {},
    onClose: () -> Unit = {},
) {
    val resources = LocalResources.current
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is DatingEvent.Message -> launch {
                    snackbarHostState.showSnackbar(resources.getString(event.text, *event.args.toTypedArray()))
                }
                is DatingEvent.Failure -> launch { snackbarHostState.showSnackbar(datingErrorText(resources, event.error)) }
                is DatingEvent.OpenChat -> onOpenChat(event.peerUserId)
                DatingEvent.Close -> onClose()
            }
        }
    }
}

private enum class RootPhase { LOADING, SIGNED_OUT, WELCOME, FAILED, READY }

private val DatingState.rootPhase: RootPhase
    get() = when (phase) {
        DatingPhase.Idle, DatingPhase.Loading -> RootPhase.LOADING
        DatingPhase.SignedOut -> RootPhase.SIGNED_OUT
        DatingPhase.NeedsProfile -> RootPhase.WELCOME
        is DatingPhase.Failed -> RootPhase.FAILED
        DatingPhase.Ready -> RootPhase.READY
    }

@Composable
private fun DatingScreen(
    state: DatingState,
    viewModel: DatingViewModel,
    snackbarHostState: SnackbarHostState,
    navigation: DatingRootNavigation,
) {
    val haptics = LocalHaptics.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 0) { DatingSection.entries.size }
    var filtersOpen by rememberSaveable { mutableStateOf(false) }
    val settled = DatingSection.entries[pagerState.settledPage]
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (DatingSection.entries[page] == DatingSection.LIKES) viewModel.markLikesSeen()
        }
    }
    val ready = state.rootPhase == RootPhase.READY
    val wizard by viewModel.wizard.collectAsStateWithLifecycle()

    DetailScaffold(
        title = stringResource(R.string.dating_title),
        onBack = navigation.onBack,
        snackbarHostState = snackbarHostState,
        actions = {
            AnimatedVisibility(
                visible = ready && settled == DatingSection.DECK,
                enter = fadeIn(BonchMotion.Effects) + scaleIn(initialScale = 0.8f),
                exit = fadeOut(BonchMotion.Effects) + scaleOut(targetScale = 0.8f),
            ) {
                FiltersButton(isDefault = state.filters.isDefault, onClick = { filtersOpen = true })
            }
            if (ready) {
                OwnProfileButton(state, onClick = navigation.onOpenSettings)
            }
        },
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(top = padding.calculateTopPadding())) {
            AnimatedContent(
                targetState = state.rootPhase,
                transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
                label = "dating-phase",
                modifier = Modifier.fillMaxSize(),
            ) { phase ->
                when (phase) {
                    RootPhase.LOADING -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    RootPhase.SIGNED_OUT -> DatingMessage(
                        icon = Icons.Outlined.Info,
                        title = stringResource(R.string.dating_title),
                        body = stringResource(R.string.dating_error_sign_in),
                        action = { Button(onClick = navigation.onSignIn) { Text(stringResource(R.string.profile_sign_in)) } },
                    )
                    RootPhase.WELCOME -> DatingWelcome(
                        resume = !wizard.draft.isEmpty,
                        onPrimary = navigation.onOpenWizard,
                    )
                    RootPhase.FAILED -> DatingMessage(
                        icon = BonchIcons.Warning,
                        title = stringResource(R.string.dating_failed_title),
                        body = (state.phase as? DatingPhase.Failed)?.error?.let { datingErrorText(it) },
                        action = { Button(onClick = viewModel::retry) { Text(stringResource(R.string.dating_retry)) } },
                    )
                    RootPhase.READY -> Column(Modifier.fillMaxSize()) {
                        DatingTabs(
                            pagerState = pagerState,
                            unseenLikes = state.unseenLikes,
                            onSelect = { section ->
                                if (section.ordinal != pagerState.currentPage) haptics.tick()
                                scope.launch { pagerState.animateScrollToPage(section.ordinal) }
                            },
                        )
                        HorizontalPager(
                            state = pagerState,
                            beyondViewportPageCount = 1,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        ) { page ->
                            when (DatingSection.entries[page]) {
                                DatingSection.DECK -> DatingDeckPage(
                                    state = state,
                                    viewModel = viewModel,
                                    onOpenFilters = { filtersOpen = true },
                                )
                                DatingSection.LIKES -> DatingLikesPage(
                                    state = state,
                                    viewModel = viewModel,
                                    navigation = navigation,
                                    isShown = settled == DatingSection.LIKES,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (filtersOpen) {
        DatingFiltersSheet(
            current = state.filters,
            availableModes = state.availableModes,
            onApply = viewModel::setFilters,
            onDismiss = { filtersOpen = false },
        )
    }
}

@Composable
private fun FiltersButton(isDefault: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        BadgedBox(badge = { if (!isDefault) Badge(containerColor = MaterialTheme.colorScheme.primary) }) {
            Icon(
                BonchIcons.FilterList,
                contentDescription = stringResource(if (isDefault) R.string.dating_filters else R.string.dating_filters_on),
                tint = if (isDefault) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun OwnProfileButton(state: DatingState, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        val photo = state.own?.content?.photos?.firstOrNull()
        if (photo != null) {
            DatingPhotoView(
                photo = photo,
                contentDescription = stringResource(R.string.dating_my_profile),
                modifier = Modifier.size(32.dp).clip(CircleShape),
            )
        } else {
            Icon(Icons.Filled.Person, contentDescription = stringResource(R.string.dating_my_profile))
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun DatingTabs(pagerState: PagerState, unseenLikes: Int, onSelect: (DatingSection) -> Unit) {
    val collapse = LocalCollapsingAppBar.current?.state?.collapsedFraction ?: 0f
    val container = lerp(
        MaterialTheme.colorScheme.surface,
        MaterialTheme.colorScheme.surfaceContainer,
        FastOutLinearInEasing.transform(collapse),
    )
    PrimaryTabRow(
        selectedTabIndex = pagerState.currentPage,
        containerColor = container,
        indicator = {
            TabRowDefaults.PrimaryIndicator(
                modifier = Modifier.tabIndicatorLayout { measurable, constraints, positions ->
                    val position = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                        .coerceIn(0f, (positions.size - 1).toFloat())
                    val from = positions[floor(position).toInt()]
                    val to = positions[ceil(position).toInt()]
                    val t = position - floor(position)
                    val width = lerp(from.contentWidth, to.contentWidth, t).roundToPx()
                    val centre = lerp(from.left + from.width / 2, to.left + to.width / 2, t).roundToPx()
                    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                    layout(constraints.maxWidth, placeable.height) { placeable.place(centre - width / 2, 0) }
                },
                width = Dp.Unspecified,
            )
        },
    ) {
        DatingSection.entries.forEach { section ->
            Tab(
                selected = pagerState.currentPage == section.ordinal,
                onClick = { onSelect(section) },
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(if (section == DatingSection.DECK) R.string.dating_tab_deck else R.string.dating_tab_likes))
                        if (section == DatingSection.LIKES) TabCount(unseenLikes)
                    }
                },
            )
        }
    }
}

@Composable
private fun TabCount(count: Int) {
    val shown = rememberLastNonNull(count.takeIf { it > 0 }) ?: count
    AnimatedVisibility(
        visible = count > 0,
        enter = fadeIn(BonchMotion.Effects) + scaleIn(initialScale = 0.4f) + expandHorizontally(BonchMotion.Expand, expandFrom = Alignment.Start),
        exit = fadeOut(BonchMotion.Effects) + scaleOut(targetScale = 0.4f) + shrinkHorizontally(BonchMotion.Expand, shrinkTowards = Alignment.Start),
    ) {
        Row {
            Spacer(Modifier.width(6.dp))
            Badge(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
                AnimatedContent(
                    targetState = shown,
                    transitionSpec = {
                        val up = targetState > initialState
                        (slideInVertically(BonchMotion.Nav) { if (up) it else -it } + fadeIn(BonchMotion.Effects)) togetherWith
                            (slideOutVertically(BonchMotion.Nav) { if (up) -it else it } + fadeOut(BonchMotion.Effects)) using
                            SizeTransform(clip = true) { _, _ -> BonchMotion.Expand }
                    },
                    label = "likes-count",
                ) { value -> Text(value.toString()) }
            }
        }
    }
}
