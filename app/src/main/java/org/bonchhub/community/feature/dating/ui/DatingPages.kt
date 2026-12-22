package org.bonchhub.community.feature.dating.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.BonchSwitchRow
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.PhotoViewer
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.animation.AnimatedVisibility
import org.bonchhub.community.core.ui.rememberLastNonNull
import org.bonchhub.community.feature.dating.data.DatingLoad
import org.bonchhub.community.feature.dating.data.DatingState
import org.bonchhub.community.feature.dating.domain.DatingOwnProfile
import org.bonchhub.community.feature.dating.domain.DatingProfile
import org.bonchhub.community.feature.dating.domain.DatingProfileStatus

@Composable
private fun DatingProfilePage(
    title: String,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    onMenu: (() -> Unit)?,
    bottomBar: @Composable () -> Unit,
    content: LazyListScope.() -> Unit,
) {
    DetailScaffold(
        title = title,
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        actions = {
            onMenu?.let {
                IconButton(onClick = it) { Icon(BonchIcons.MoreHoriz, contentDescription = stringResource(R.string.dating_more)) }
            }
        },
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(top = padding.calculateTopPadding())) {
            DatingBottomBarLayout(bar = { DatingBottomBar { bottomBar() } }) { barPadding ->
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(DatingMetrics.BlockSpacing),
                    contentPadding = PaddingValues(
                        start = DatingMetrics.PageMargin,
                        end = DatingMetrics.PageMargin,
                        top = 4.dp,
                        bottom = barPadding.calculateBottomPadding() + 4.dp,
                    ),
                    modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun ButtonContent(icon: androidx.compose.ui.graphics.vector.ImageVector?, text: String, busy: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (busy) {
            CircularProgressIndicator(strokeWidth = 2.dp, color = androidx.compose.material3.LocalContentColor.current, modifier = Modifier.size(20.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        }
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun DatingLikeRoute(likeId: String, onBack: () -> Unit, viewModel: DatingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    DatingEvents(viewModel, snackbarHostState, onClose = onBack)
    val like = rememberLastNonNull(state.likes.firstOrNull { it.id == likeId })
    var viewerIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var dismissAsked by remember { mutableStateOf(false) }
    val own = rememberOwnPreview(state)
    val shared = remember(state.own) { state.own?.content?.interestIds.orEmpty().toSet() }

    DatingTheme {
        if (like == null) {
            GonePage(onBack, snackbarHostState, loading = state.likesLoad != DatingLoad.Loaded)
            return@DatingTheme
        }
        DatingProfilePage(
            title = stringResource(R.string.dating_like_page_title),
            onBack = onBack,
            snackbarHostState = snackbarHostState,
            onMenu = { menuOpen = true },
            bottomBar = {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = { dismissAsked = true },
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.weight(1f).height(56.dp),
                    ) {
                        ButtonContent(Icons.Filled.Close, stringResource(R.string.dating_skip), busy = false)
                    }
                    Button(
                        onClick = { viewModel.respond(like) },
                        modifier = Modifier.weight(1f).height(56.dp),
                    ) {
                        ButtonContent(Icons.Filled.Favorite, stringResource(R.string.dating_respond), busy = "respond" in busy)
                    }
                }
            },
        ) {
            item(key = "summary") {
                DatingLikeContext(
                    caption = stringResource(incomingCaption(like.target)),
                    profile = own,
                    target = like.target,
                    comment = like.comment,
                    modifier = Modifier
                        .clip(DatingMetrics.CardShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(16.dp),
                )
            }
            datingProfileCard(like.profile, shared, DatingCardActions(onOpenPhoto = { viewerIndex = it }))
        }

        viewerIndex?.let { ProfileViewer(like.profile, it) { viewerIndex = null } }
        if (menuOpen) {
            DatingProfileMenu(
                profile = like.profile,
                reportFooter = stringResource(R.string.dating_report_footer),
                blockBody = stringResource(R.string.dating_block_like_body, like.profile.firstName),
                onReport = { viewModel.report(like.profile, it, screen = "dating_likes", leavesDeck = false) },
                onBlock = { viewModel.block(like.profile, closePage = true) },
                onDismiss = { menuOpen = false },
            )
        }
        if (dismissAsked) {
            BonchActionSheet(
                title = nameLine(like.profile),
                actions = listOf(dismissAction(like) { viewModel.dismiss(like, closePage = true) }),
                onDismiss = { dismissAsked = false },
            )
        }
    }
}

@Composable
fun DatingProfileRoute(
    userId: String,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    viewModel: DatingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    DatingEvents(viewModel, snackbarHostState, onOpenChat = onOpenChat, onClose = onBack)
    val match = rememberLastNonNull(state.matches.firstOrNull { it.peerUserId == userId })
    val sent = state.sentLikes.firstOrNull { it.id == userId }
    val profile = rememberLastNonNull(match?.profile ?: sent?.profile)
    var viewerIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var withdrawAsked by remember { mutableStateOf(false) }
    val shared = remember(state.own) { state.own?.content?.interestIds.orEmpty().toSet() }

    DatingTheme {
        if (profile == null) {
            GonePage(onBack, snackbarHostState, loading = state.likesLoad != DatingLoad.Loaded)
            return@DatingTheme
        }
        DatingProfilePage(
            title = stringResource(if (match != null) R.string.dating_profile_match_title else R.string.dating_profile_sent_title),
            onBack = onBack,
            snackbarHostState = snackbarHostState,
            onMenu = null,
            bottomBar = {
                when {
                    match != null -> Button(
                        onClick = { viewModel.openChat(match.peerUserId) },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) {
                        ButtonContent(BonchIcons.Chat, stringResource(R.string.dating_write), busy = "chat" in busy)
                    }
                    sent != null -> OutlinedButton(
                        onClick = { withdrawAsked = true },
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) {
                        ButtonContent(BonchIcons.HeartBroken, stringResource(R.string.dating_withdraw), busy = false)
                    }
                }
            },
        ) {
            datingProfileCard(profile, shared, DatingCardActions(onOpenPhoto = { viewerIndex = it }))
        }
        viewerIndex?.let { ProfileViewer(profile, it) { viewerIndex = null } }
        if (withdrawAsked && sent != null) {
            BonchActionSheet(
                title = nameLine(sent.profile),
                actions = listOf(withdrawAction(sent) { viewModel.withdraw(sent, closePage = true) }),
                onDismiss = { withdrawAsked = false },
            )
        }
    }
}

@Composable
private fun ProfileViewer(profile: DatingProfile, index: Int, onDismiss: () -> Unit) {
    PhotoViewer(
        photos = profile.photos.map { it.fullUrl },
        initialIndex = index,
        onDismiss = onDismiss,
        contentDescription = nameLine(profile),
        imageLoader = rememberDatingImageLoader(),
    )
}

@Composable
private fun GonePage(onBack: () -> Unit, snackbarHostState: SnackbarHostState, loading: Boolean) {
    DetailScaffold(title = stringResource(R.string.dating_title), onBack = onBack, snackbarHostState = snackbarHostState) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            if (loading) {
                CircularProgressIndicator()
            } else {
                DatingMessage(icon = Icons.Outlined.FavoriteBorder, title = stringResource(R.string.dating_profile_gone))
            }
        }
    }
}

@Composable
fun DatingSentLikesRoute(onBack: () -> Unit, onOpenProfile: (String) -> Unit, viewModel: DatingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    DatingEvents(viewModel, snackbarHostState)
    var withdrawFor by remember { mutableStateOf<org.bonchhub.community.feature.dating.domain.DatingSentLike?>(null) }
    LaunchedEffect(Unit) { viewModel.reloadConnections() }

    DatingTheme {
        DetailScaffold(title = stringResource(R.string.dating_sent_likes), onBack = onBack, snackbarHostState = snackbarHostState) { padding ->
            CenteredContent(modifier = Modifier.padding(padding)) {
                AnimatedContent(
                    targetState = state.sentLikes.isEmpty(),
                    transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
                    label = "sent-phase",
                ) { empty ->
                    if (empty) {
                        DatingMessage(
                            icon = Icons.Outlined.FavoriteBorder,
                            title = stringResource(R.string.dating_sent_empty_title),
                            body = stringResource(R.string.dating_sent_empty_body),
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(start = DatingMetrics.PageMargin, end = DatingMetrics.PageMargin, top = 4.dp, bottom = 24.dp),
                            modifier = Modifier.collapsingAppBarScroll().fillMaxSize().navigationBarsPadding(),
                        ) {
                            items(state.sentLikes, key = { it.id }) { like ->
                                DatingSentLikeRow(
                                    like = like,
                                    onClick = { onOpenProfile(like.id) },
                                    onLongClick = { withdrawFor = like },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                            item(key = "footer") { BonchSectionFooter(stringResource(R.string.dating_sent_footer), Modifier.animateItem()) }
                        }
                    }
                }
            }
        }
        withdrawFor?.let { like ->
            BonchActionSheet(
                title = nameLine(like.profile),
                actions = listOf(withdrawAction(like) { viewModel.withdraw(like) }),
                onDismiss = { withdrawFor = null },
            )
        }
    }
}

@Composable
fun DatingSettingsRoute(
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpenBlocked: () -> Unit,
    viewModel: DatingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    DatingEvents(viewModel, snackbarHostState, onClose = onBack)
    var pendingVisible by remember { mutableStateOf<Boolean?>(null) }
    var pendingClassmates by remember { mutableStateOf<Boolean?>(null) }
    var previewOpen by rememberSaveable { mutableStateOf(false) }
    var deleteAsked by remember { mutableStateOf(false) }
    LaunchedEffect("paused" in busy) { if ("paused" !in busy) pendingVisible = null }
    LaunchedEffect("classmates" in busy) { if ("classmates" !in busy) pendingClassmates = null }
    val own = rememberLastNonNull(state.own)

    DatingTheme {
        DetailScaffold(title = stringResource(R.string.dating_my_profile), onBack = onBack, snackbarHostState = snackbarHostState) { padding ->
            CenteredContent(modifier = Modifier.padding(padding)) {
                if (own == null) return@CenteredContent
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .collapsingAppBarScroll()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = DatingMetrics.PageMargin, vertical = 8.dp),
                ) {
                    SettingsHeader(own, state)

                    BonchListSection {
                        BonchListRow(shape = BonchListDefaults.rowShape(0, 2), onClick = onEdit) {
                            BonchRowIcon(Icons.Filled.Edit, LocalAccentPalette.current.pink.container, LocalAccentPalette.current.pink.onContainer)
                            Spacer(Modifier.width(14.dp))
                            BonchRowText(title = stringResource(R.string.dating_settings_edit))
                            RowChevron()
                        }
                        BonchListRow(shape = BonchListDefaults.rowShape(1, 2), onClick = { previewOpen = true }) {
                            BonchRowIcon(BonchIcons.Visibility, LocalAccentPalette.current.blue.container, LocalAccentPalette.current.blue.onContainer)
                            Spacer(Modifier.width(14.dp))
                            BonchRowText(title = stringResource(R.string.dating_settings_preview))
                            RowChevron()
                        }
                    }

                    BonchListSection(footer = stringResource(R.string.dating_settings_visible_footer)) {
                        BonchSwitchRow(
                            shape = BonchListDefaults.rowShape(0, 1),
                            checked = pendingVisible ?: (own.status == DatingProfileStatus.Active),
                            onCheckedChange = { visible ->
                                pendingVisible = visible
                                viewModel.setVisible(visible)
                            },
                            enabled = !own.isHiddenByModeration,
                        ) {
                            BonchRowText(title = stringResource(R.string.dating_settings_visible))
                        }
                    }

                    BonchListSection(footer = stringResource(R.string.dating_settings_classmates_footer)) {
                        BonchSwitchRow(
                            shape = BonchListDefaults.rowShape(0, 1),
                            checked = pendingClassmates ?: own.content.hidesFromClassmates,
                            onCheckedChange = { hides ->
                                pendingClassmates = hides
                                viewModel.setHidesFromClassmates(hides)
                            },
                        ) {
                            BonchRowText(title = stringResource(R.string.dating_settings_classmates))
                        }
                    }

                    BonchListSection {
                        BonchListRow(shape = BonchListDefaults.rowShape(0, 1), onClick = onOpenBlocked) {
                            BonchRowIcon(BonchIcons.Block, LocalAccentPalette.current.orange.container, LocalAccentPalette.current.orange.onContainer)
                            Spacer(Modifier.width(14.dp))
                            BonchRowText(title = stringResource(R.string.dating_settings_blocked))
                            RowChevron()
                        }
                    }

                    BonchListSection(footer = stringResource(R.string.dating_settings_delete_footer)) {
                        BonchListRow(shape = BonchListDefaults.rowShape(0, 1), onClick = { if ("delete" !in busy) deleteAsked = true }) {
                            BonchRowIcon(Icons.Filled.Delete, MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(14.dp))
                            BonchRowText(title = stringResource(R.string.dating_settings_delete), titleColor = MaterialTheme.colorScheme.error)
                            if ("delete" in busy) CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }

        if (deleteAsked) {
            BonchConfirmSheet(
                icon = Icons.Filled.Delete,
                title = stringResource(R.string.dating_settings_delete_title),
                body = stringResource(R.string.dating_settings_delete_body),
                confirmLabel = stringResource(R.string.dating_settings_delete),
                isDestructive = true,
                onConfirm = {
                    deleteAsked = false
                    viewModel.deleteProfile()
                },
                onDismiss = { deleteAsked = false },
            )
        }
        if (previewOpen) {
            rememberOwnPreview(state)?.let { preview ->
                BonchModalSheet(onDismissRequest = { previewOpen = false }) {
                    BonchSheetColumn(title = stringResource(R.string.dating_settings_preview)) {
                        DatingProfileCardColumn(preview)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsHeader(own: DatingOwnProfile, state: DatingState) {
    val status = own.status
    if (status is DatingProfileStatus.HiddenByModeration) {
        val orange = LocalAccentPalette.current.orange
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(DatingMetrics.InnerShape)
                .background(orange.container)
                .padding(16.dp),
        ) {
            Icon(BonchIcons.VisibilityOff, contentDescription = null, tint = orange.onContainer)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.dating_status_hidden), style = MaterialTheme.typography.titleMedium, color = orange.onContainer)
                Text(
                    status.reason?.takeIf { it.isNotBlank() } ?: stringResource(R.string.dating_status_hidden_reason),
                    style = MaterialTheme.typography.bodyMedium,
                    color = orange.onContainer,
                )
            }
        }
        return
    }
    val preview = rememberOwnPreview(state)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {},
    ) {
        DatingPhotoView(
            photo = own.content.photos.firstOrNull(),
            modifier = Modifier.size(width = 84.dp, height = 105.dp).clip(DatingMetrics.InnerShape),
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(preview?.let { nameLine(it) } ?: own.firstName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                own.content.modes.map { stringResource(it.titleRes) }.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AnimatedVisibility(visible = status != DatingProfileStatus.Active) {
                val colour = LocalAccentPalette.current.orange.accent
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(BonchIcons.Pause, contentDescription = null, tint = colour, modifier = Modifier.size(16.dp))
                    Text(
                        stringResource(R.string.dating_status_paused),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colour,
                    )
                }
            }
        }
    }
}

@Composable
fun DatingBlockedRoute(onBack: () -> Unit, viewModel: DatingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    DatingEvents(viewModel, snackbarHostState)
    LaunchedEffect(Unit) { viewModel.loadBlocked() }

    DatingTheme {
        DetailScaffold(title = stringResource(R.string.dating_settings_blocked), onBack = onBack, snackbarHostState = snackbarHostState) { padding ->
            CenteredContent(modifier = Modifier.padding(padding)) {
                when (val load = state.blockedLoad) {
                    DatingLoad.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    is DatingLoad.Failed -> DatingMessage(
                        icon = BonchIcons.Warning,
                        title = datingErrorText(load.error),
                        action = { Button(onClick = viewModel::loadBlocked) { Text(stringResource(R.string.dating_retry)) } },
                    )
                    DatingLoad.Loaded -> if (state.blocked.isEmpty()) {
                        DatingMessage(
                            icon = BonchIcons.Block,
                            title = stringResource(R.string.dating_blocked_empty_title),
                            body = stringResource(R.string.dating_blocked_empty_body),
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(BonchListDefaults.RowSpacing),
                            contentPadding = PaddingValues(DatingMetrics.PageMargin),
                            modifier = Modifier.collapsingAppBarScroll().fillMaxSize().navigationBarsPadding(),
                        ) {
                            items(state.blocked, key = { it.id }) { profile ->
                                val index = state.blocked.indexOf(profile)
                                BonchListRow(
                                    shape = BonchListDefaults.rowShape(index, state.blocked.size),
                                    modifier = Modifier.animateItem(),
                                ) {
                                    DatingPhotoView(
                                        photo = profile.mainPhoto,
                                        modifier = Modifier.size(width = 44.dp, height = 55.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)),
                                    )
                                    Spacer(Modifier.size(12.dp))
                                    BonchRowText(title = nameLine(profile))
                                    TextButton(onClick = { viewModel.unblock(profile) }, enabled = "unblock:${profile.id}" !in busy) {
                                        Text(stringResource(R.string.dating_unblock))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowChevron() {
    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
}
