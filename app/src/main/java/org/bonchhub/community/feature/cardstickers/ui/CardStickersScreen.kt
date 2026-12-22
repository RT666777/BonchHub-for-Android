package org.bonchhub.community.feature.cardstickers.ui

import android.animation.ValueAnimator
import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.BonchHaptics
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.awards.data.CardStickerArtwork
import org.bonchhub.community.feature.awards.domain.AwardCardPlacement
import org.bonchhub.community.feature.awards.domain.UserAward
import org.bonchhub.community.feature.awards.ui.AwardMedal
import org.bonchhub.community.feature.awards.ui.AwardMedalPlayback
import org.bonchhub.community.feature.awards.ui.awardsErrorText
import org.bonchhub.community.feature.awards.ui.rememberStickerPapers
import org.bonchhub.community.feature.awards.ui.toCardSticker
import org.bonchhub.community.feature.cardmetal.domain.CardStickerOutline
import org.bonchhub.community.feature.cardmetal.ui.CardSticker
import org.bonchhub.community.feature.cardmetal.ui.CardStickerPaper
import org.bonchhub.community.feature.cardmetal.ui.MetalCardMode
import org.bonchhub.community.feature.cardstickers.domain.CardStickerEditing
import org.bonchhub.community.feature.cardstickers.domain.EditorMetrics
import org.bonchhub.community.feature.cardstickers.domain.PlacedSticker
import org.bonchhub.community.feature.cardstickers.domain.StickerPose
import org.bonchhub.community.feature.users.ui.components.CardFriendsBand
import org.bonchhub.community.feature.users.ui.components.UniversityCard
import org.bonchhub.community.feature.users.ui.components.UniversityCardAspectRatio
import org.bonchhub.community.feature.users.ui.components.UniversityCardCorner
import org.bonchhub.community.feature.users.ui.components.UniversityCardMaxWidth
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun CardStickersRoute(
    onBack: () -> Unit,
    viewModel: CardStickersViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val haptics = LocalHaptics.current
    val resources = LocalResources.current
    val limitShake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                CardStickersEvent.Saved -> {
                    haptics.confirm()
                    onBack()
                }

                is CardStickersEvent.SaveFailed -> scope.launch {
                    snackbar.showSnackbar(
                        resources.getString(R.string.card_stickers_save_failed, awardsErrorText(event.error, resources)),
                    )
                }

                CardStickersEvent.LimitReached -> {
                    haptics.reject()
                    scope.launch {
                        limitShake.snapTo(0f)
                        limitShake.animateTo(0f, BonchMotion.Shake, initialVelocity = SHAKE_VELOCITY)
                    }
                }
            }
        }
    }

    CardStickersScreen(
        uiState = uiState,
        snackbar = snackbar,
        limitShake = { limitShake.value },
        onClose = onBack,
        onSave = viewModel::save,
        onSelect = viewModel::select,
        onLift = viewModel::lift,
        onDrop = viewModel::drop,
        onRemove = viewModel::remove,
        onPull = viewModel::addLifted,
        onAddOrSelect = viewModel::addOrSelect,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CardStickersScreen(
    uiState: CardStickersUiState,
    snackbar: SnackbarHostState,
    limitShake: () -> Float,
    onClose: () -> Unit,
    onSave: () -> Unit,
    onSelect: (Int?) -> Unit,
    onLift: (Int) -> Unit,
    onDrop: (Int, AwardCardPlacement) -> Unit,
    onRemove: (Int) -> Unit,
    onPull: (Int, AwardCardPlacement) -> Boolean,
    onAddOrSelect: (Int) -> Unit,
) {
    var confirmingDiscard by rememberSaveable { mutableStateOf(false) }
    val close = {
        if (!uiState.isSaving) {
            if (uiState.hasChanges) confirmingDiscard = true else onClose()
        }
    }
    BackHandler(enabled = uiState.hasChanges || uiState.isSaving) { close() }

    val available = uiState.available.orEmpty()
    val placedAwards = remember(uiState.placed, available) {
        uiState.placed.mapNotNull { sticker -> available.firstOrNull { it.id == sticker.userAwardId } }
    }
    val cardPapers = rememberStickerPapers(placedAwards.map { it.award.sticker }, CardStickerArtwork.Size.CARD)
    val tilePapers = rememberStickerPapers(available.map { it.award.sticker }, CardStickerArtwork.Size.TILE)
    val paperOf: (Int) -> CardStickerPaper? = { id ->
        available.firstOrNull { it.id == id }?.award?.sticker?.id?.let { cardPapers[it] ?: tilePapers[it] }
    }

    val density = LocalDensity.current
    val haptics = LocalHaptics.current
    val scope = rememberCoroutineScope()
    val geometry = remember { EditorGeometry() }
    val host = remember { HandHost() }
    host.update(
        metrics = geometry.card?.let { density.editorMetrics(it.size) },
        placed = uiState.placed,
        haptics = haptics,
        outlineOf = { id -> paperOf(id)?.outline ?: CardStickerOutline.Square },
        isPrintable = { id -> available.firstOrNull { it.id == id }?.award?.sticker?.id?.let(cardPapers::containsKey) == true },
        onLift = onLift,
        onDrop = onDrop,
        onRemove = onRemove,
        onPull = onPull,
    )
    val hand = remember { StickerHand(scope, host) }
    LaunchedEffect(uiState.placed) { hand.reconcile(uiState.placed) }

    val offCardId = hand.offCardId
    val cardStickers = remember(uiState.placed, available, cardPapers, offCardId, uiState.settlingId) {
        uiState.placed.mapNotNull { sticker ->
            if (sticker.userAwardId == offCardId) return@mapNotNull null
            val award = available.firstOrNull { it.id == sticker.userAwardId } ?: return@mapNotNull null
            cardPapers[award.award.sticker.id]?.let {
                award.toCardSticker(sticker.placement, it, settling = award.id == uiState.settlingId)
            }
        }
    }

    val selectionMargin = with(density) { SelectionMargin.toPx() }
    val selection = selectionOf(uiState, hand, host.metrics, selectionMargin)
    val gestures = rememberUpdatedState(
        EditorGestures(uiState, selection, haptics, onSelect, enabled = !uiState.isSaving),
    )

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.card_stickers_title)) },
                navigationIcon = {
                    IconButton(onClick = close) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.card_stickers_close))
                    }
                },
                actions = {
                    if (uiState.isSaving) {
                        CircularProgressIndicator(modifier = Modifier.padding(end = 20.dp).size(24.dp), strokeWidth = 2.5.dp)
                    } else {
                        TextButton(onClick = onSave, modifier = Modifier.padding(end = 4.dp)) {
                            Text(stringResource(R.string.card_stickers_done))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Box(
            Modifier
                .padding(top = padding.calculateTopPadding())
                .fillMaxSize()
                .onGloballyPositioned(geometry::placeRoot),
        ) {
            Column(Modifier.fillMaxSize()) {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .onGloballyPositioned(geometry::placeCanvas)
                        .pointerInput(hand) { arrangeStickers(hand, geometry, gestures::value) },
                    contentAlignment = Alignment.Center,
                ) {
                    val hintFits = maxHeight >= HintMinHeight
                    val reserved = if (hintFits) HintReserve else CanvasMargin * 2
                    val cardWidth = minOf(
                        maxWidth - CanvasMargin * 2,
                        UniversityCardMaxWidth,
                        (maxHeight - reserved) * UniversityCardAspectRatio,
                    ).coerceAtLeast(0.dp)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        uiState.card?.let { card ->
                            EditorCardView(
                                card = card,
                                stickers = cardStickers,
                                onStickersShown = hand::onShown,
                                modifier = Modifier
                                    .width(cardWidth)
                                    .onGloballyPositioned(geometry::placeCard),
                            )
                        }
                        if (hintFits) {
                            Spacer(Modifier.height(20.dp))
                            Text(
                                text = stringResource(R.string.card_stickers_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(cardWidth),
                            )
                        }
                    }
                }
                AwardStrip(
                    awards = uiState.available,
                    placed = uiState.placed,
                    limit = uiState.limit,
                    papers = tilePapers,
                    releasing = hand.overStrip,
                    limitShake = limitShake,
                    enabled = !uiState.isSaving,
                    onTap = onAddOrSelect,
                    onPull = { id, node, position ->
                        val point = geometry.onCard(node, position)
                        point != null && hand.pull(id, point)
                    },
                    onFollow = { node, position ->
                        geometry.onCard(node, position)?.let(hand::follow)
                        hand.hover(geometry.isOverStrip(node, position))
                    },
                    onRelease = hand::release,
                    modifier = Modifier.onGloballyPositioned(geometry::placeStrip),
                )
            }

            val guide = MaterialTheme.colorScheme.tertiary
            Spacer(
                Modifier.fillMaxSize().drawBehind {
                    val card = geometry.card ?: return@drawBehind
                    drawGuides(card, hand.snapsX, hand.snapsY, guide)
                    hand.held?.let { held ->
                        paperOf(held.id)?.let { drawHeld(card, hand.shown(held), held, it) }
                    }
                    selectionOf(uiState, hand, host.metrics, selectionMargin)?.let { drawSelectionFrame(card, it) }
                },
            )

            val handlesShown by animateFloatAsState(if (selection != null && !uiState.isSaving) 1f else 0f, BonchMotion.Effects)
            SelectionKnob(
                icon = ImageVector.vectorResource(R.drawable.ic_open_in_full),
                at = { geometry.card?.let { card -> selectionOf(uiState, hand, host.metrics, selectionMargin)?.let { card.topLeft + it.corner(1f) } } },
                alpha = { handlesShown },
            )
            val removeLabel = stringResource(R.string.card_stickers_remove)
            SelectionKnob(
                icon = Icons.Default.Close,
                at = { geometry.card?.let { card -> selectionOf(uiState, hand, host.metrics, selectionMargin)?.let { card.topLeft + it.corner(-1f) } } },
                alpha = { handlesShown },
                modifier = Modifier
                    .semantics { contentDescription = removeLabel }
                    .clickable(
                        enabled = selection != null && !uiState.isSaving,
                        role = Role.Button,
                        interactionSource = null,
                        indication = null,
                    ) {
                        uiState.selectedId?.let { id ->
                            haptics.tick()
                            hand.forget(id)
                            onRemove(id)
                        }
                    },
            )
        }
    }

    if (confirmingDiscard) {
        BonchConfirmSheet(
            icon = Icons.Default.Close,
            title = stringResource(R.string.card_stickers_discard_title),
            confirmLabel = stringResource(R.string.card_stickers_discard),
            isDestructive = true,
            onConfirm = {
                confirmingDiscard = false
                onClose()
            },
            onDismiss = { confirmingDiscard = false },
        )
    }
}

private class EditorGestures(
    val uiState: CardStickersUiState,
    val selection: Selection?,
    val haptics: BonchHaptics,
    val onSelect: (Int?) -> Unit,
    val enabled: Boolean,
)

@Stable
private class EditorGeometry {
    private var rootNode: LayoutCoordinates? = null
    private var cardNode: LayoutCoordinates? = null
    private var stripNode: LayoutCoordinates? = null
    var canvas: LayoutCoordinates? = null
        private set

    var card: Rect? by mutableStateOf(null)
        private set
    private var strip: Rect? = null

    fun placeRoot(node: LayoutCoordinates) {
        rootNode = node
        measure()
    }

    fun placeCanvas(node: LayoutCoordinates) {
        canvas = node
        measure()
    }

    fun placeCard(node: LayoutCoordinates) {
        cardNode = node
        measure()
    }

    fun placeStrip(node: LayoutCoordinates) {
        stripNode = node
        measure()
    }

    private fun measure() {
        card = boundsOf(cardNode)
        strip = boundsOf(stripNode)
    }

    private fun boundsOf(node: LayoutCoordinates?): Rect? {
        val root = rootNode?.takeIf { it.isAttached } ?: return null
        return node?.takeIf { it.isAttached }?.let { root.localBoundingBoxOf(it, clipBounds = false) }
    }

    private fun underBar(node: LayoutCoordinates?, position: Offset): Offset? {
        val root = rootNode?.takeIf { it.isAttached } ?: return null
        return node?.takeIf { it.isAttached }?.let { root.localPositionOf(it, position) }
    }

    fun onCard(node: LayoutCoordinates?, position: Offset): Offset? {
        val card = card ?: return null
        return underBar(node, position)?.minus(card.topLeft)
    }

    fun isOverStrip(node: LayoutCoordinates?, position: Offset): Boolean =
        underBar(node, position)?.let { strip?.contains(it) } == true
}

private class HandHost : StickerHandHost {
    override var metrics: EditorMetrics? = null
        private set
    override var placed: List<PlacedSticker> = emptyList()
        private set
    override var haptics: BonchHaptics = BonchHaptics.Silent
        private set
    override val reduceMotion: Boolean get() = !ValueAnimator.areAnimatorsEnabled()

    private var outline: (Int) -> CardStickerOutline = { CardStickerOutline.Square }
    private var printable: (Int) -> Boolean = { false }
    private var lift: (Int) -> Unit = {}
    private var drop: (Int, AwardCardPlacement) -> Unit = { _, _ -> }
    private var remove: (Int) -> Unit = {}
    private var pull: (Int, AwardCardPlacement) -> Boolean = { _, _ -> false }

    fun update(
        metrics: EditorMetrics?,
        placed: List<PlacedSticker>,
        haptics: BonchHaptics,
        outlineOf: (Int) -> CardStickerOutline,
        isPrintable: (Int) -> Boolean,
        onLift: (Int) -> Unit,
        onDrop: (Int, AwardCardPlacement) -> Unit,
        onRemove: (Int) -> Unit,
        onPull: (Int, AwardCardPlacement) -> Boolean,
    ) {
        this.metrics = metrics
        this.placed = placed
        this.haptics = haptics
        outline = outlineOf
        printable = isPrintable
        lift = onLift
        drop = onDrop
        remove = onRemove
        pull = onPull
    }

    override fun outlineOf(userAwardId: Int) = outline(userAwardId)
    override fun isPrintable(userAwardId: Int) = printable(userAwardId)
    override fun onLift(userAwardId: Int) = lift(userAwardId)
    override fun onDrop(userAwardId: Int, placement: AwardCardPlacement) = drop(userAwardId, placement)
    override fun onRemove(userAwardId: Int) = remove(userAwardId)
    override fun onPull(userAwardId: Int, placement: AwardCardPlacement) = pull(userAwardId, placement)
}

private fun Density.editorMetrics(card: Size) = EditorMetrics(
    cardWidth = card.width,
    cardHeight = card.height,
    snapDistance = 6.dp.toPx(),
    edgeInset = 3.dp.toPx(),
    minimumGrip = 22.dp.toPx(),
    rubberReach = 120.dp.toPx(),
)

private class Selection(val pose: StickerPose, val scale: Float, private val margin: Float) {
    val frameSide: Float get() = pose.side * scale + margin

    fun corner(sign: Float): Offset {
        val half = frameSide / 2 * sign
        val c = cos(pose.rotation)
        val s = sin(pose.rotation)
        return Offset(pose.x + half * c - half * s, pose.y + half * s + half * c)
    }
}

private fun selectionOf(uiState: CardStickersUiState, hand: StickerHand, metrics: EditorMetrics?, margin: Float): Selection? {
    val selected = uiState.selectedId ?: return null
    metrics ?: return null
    val held = hand.held
    if (held != null && held.id == selected) {
        if (held.phase == HeldSticker.Phase.Leaving) return null
        return Selection(hand.shown(held), held.scale.value, margin)
    }
    val sticker = uiState.placed.firstOrNull { it.userAwardId == selected } ?: return null
    return Selection(CardStickerEditing.poseOf(sticker.placement, metrics), 1f, margin)
}

private suspend fun PointerInputScope.arrangeStickers(
    hand: StickerHand,
    geometry: EditorGeometry,
    gestures: () -> EditorGestures,
) {
    val knobReach = KnobGrip.toPx()
    val selectionGrip = SelectionGrip.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val now = gestures()
        val metrics = geometry.card?.let { editorMetrics(it.size) }
        val start = geometry.onCard(geometry.canvas, down.position)
        if (!now.enabled || metrics == null || start == null) return@awaitEachGesture

        val selection = now.selection
        val knob = selection?.corner(1f)?.takeIf { (it - start).getDistance() <= knobReach }
        var gripFrom: Triple<Offset, Float, Float>? = null
        var holding = false
        if (knob != null && now.uiState.selectedId?.let(hand::take) == true) {
            holding = true
            val pose = hand.held?.pose ?: selection.pose
            gripFrom = Triple(start - Offset(pose.x, pose.y), pose.side, pose.rotation)
        }

        fun stickerAt(point: Offset): Int? = CardStickerEditing.stickerAt(
            px = point.x,
            py = point.y,
            placed = gestures().uiState.placed,
            selectedId = gestures().uiState.selectedId,
            lifted = hand.held?.takeIf { it.phase != HeldSticker.Phase.Leaving }?.let { it.id to hand.shown(it) },
            metrics = metrics,
            selectionMargin = selectionGrip,
        )

        val target = if (holding) null else stickerAt(start)
        var travelled = Offset.Zero
        while (true) {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            if (pressed.isEmpty()) break
            if (!holding) {
                if (pressed.size >= 2) {
                    val centroid = geometry.onCard(geometry.canvas, event.calculateCentroid(useCurrent = true))
                    val id = gestures().uiState.selectedId ?: centroid?.let(::stickerAt)
                    holding = id != null && hand.take(id)
                } else {
                    travelled += event.calculatePan()
                    if (target != null && travelled.getDistance() > viewConfiguration.touchSlop) holding = hand.take(target)
                }
                if (!holding) continue
            }
            val from = gripFrom
            val finger = geometry.onCard(geometry.canvas, pressed.first().position)
            val pose = hand.held?.pose
            if (from != null && pressed.size == 1 && finger != null && pose != null) {
                val vector = finger - Offset(pose.x, pose.y)
                val length = hypot(from.first.x, from.first.y).coerceAtLeast(1f)
                hand.grip(
                    side = from.second * vector.getDistance() / length,
                    rotation = from.third + atan2(vector.y, vector.x) - atan2(from.first.y, from.first.x),
                )
            } else {
                gripFrom = null
                hand.transform(
                    pan = event.calculatePan(),
                    zoom = event.calculateZoom(),
                    rotation = (event.calculateRotation() * PI / 180).toFloat(),
                )
            }
            hand.hover(geometry.isOverStrip(geometry.canvas, pressed.first().position))
            event.changes.forEach { it.consume() }
        }
        if (holding) {
            hand.release()
        } else if (travelled.getDistance() <= viewConfiguration.touchSlop) {
            val tapped = stickerAt(start)
            if (tapped != gestures().uiState.selectedId) {
                if (tapped != null) gestures().haptics.tick()
                gestures().onSelect(tapped)
            }
        }
    }
}

@Composable
private fun EditorCardView(
    card: EditorCard,
    stickers: List<CardSticker>,
    onStickersShown: (List<CardSticker>) -> Unit,
    modifier: Modifier = Modifier,
) {
    UniversityCard(
        name = card.name.ifBlank { stringResource(R.string.profile_no_name) },
        role = card.role ?: stringResource(R.string.card_role_student),
        group = card.group,
        cardNumber = card.cardNumber,
        avatarUrl = card.avatarUrl,
        emoji = card.emoji,
        badges = card.badges,
        onEmojiClick = {},
        onBadgeClick = {},
        onPhotoClick = null,
        photoClickLabel = "",
        friendsBand = card.friends?.let { CardFriendsBand(friends = it, followers = card.followers, isOwn = true, onClick = {}) },
        metal = true,
        stickers = stickers,
        metalMode = MetalCardMode.Editor,
        onStickersShown = onStickersShown,
        modifier = modifier
            .shadow(12.dp, RoundedCornerShape(UniversityCardCorner), clip = false)
            .clearAndSetSemantics { },
    )
}

private fun DrawScope.drawGuides(card: Rect, vertical: Boolean, horizontal: Boolean, color: Color) {
    val overhang = 8.dp.toPx()
    val width = 1.dp.toPx()
    if (vertical) {
        drawLine(color, Offset(card.center.x, card.top - overhang), Offset(card.center.x, card.bottom + overhang), width)
    }
    if (horizontal) {
        drawLine(color, Offset(card.left - overhang, card.center.y), Offset(card.right + overhang, card.center.y), width)
    }
}

private fun DrawScope.drawHeld(card: Rect, pose: StickerPose, held: HeldSticker, paper: CardStickerPaper) {
    val image = paper.image
    val centre = card.topLeft + Offset(pose.x, pose.y)
    val degrees = (pose.rotation * 180 / PI).toFloat()
    val factor = pose.side * held.scale.value / image.width
    val lifted = held.shadow.value
    val alpha = held.alpha.value
    if (lifted > 0.01f) {
        val shadow = StickerShadows.of(paper)
        val drop = SHADOW_DROP_DP.dp.toPx() * lifted
        val shadowFactor = pose.side * held.scale.value / shadow.paperSide
        withTransform({
            translate(centre.x, centre.y + drop)
            rotate(degrees, Offset.Zero)
            scale(shadowFactor, shadowFactor, Offset.Zero)
            translate(-shadow.image.width / 2f, -shadow.image.height / 2f)
        }) {
            drawImage(shadow.image, alpha = SHADOW_OPACITY * lifted * alpha, colorFilter = ColorFilter.tint(Color.Black))
        }
    }
    withTransform({
        translate(centre.x, centre.y)
        rotate(degrees, Offset.Zero)
        scale(factor, factor, Offset.Zero)
        translate(-image.width / 2f, -image.height / 2f)
    }) {
        drawImage(image, alpha = alpha, filterQuality = FilterQuality.Medium)
    }
}

private fun DrawScope.drawSelectionFrame(card: Rect, selection: Selection) {
    val side = selection.frameSide
    val centre = card.topLeft + Offset(selection.pose.x, selection.pose.y)
    val corner = CornerRadius(8.dp.toPx())
    val topLeft = Offset(-side / 2, -side / 2)
    withTransform({
        translate(centre.x, centre.y)
        rotate((selection.pose.rotation * 180 / PI).toFloat(), Offset.Zero)
    }) {
        drawRoundRect(Color.Black.copy(alpha = 0.3f), topLeft, Size(side, side), corner, Stroke(3.dp.toPx()))
        drawRoundRect(
            Color.White,
            topLeft,
            Size(side, side),
            corner,
            Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
        )
    }
}

@Composable
private fun SelectionKnob(icon: ImageVector, at: () -> Offset?, alpha: () -> Float, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .offset {
                val centre = at() ?: return@offset IntOffset(-10_000, -10_000)
                val half = KnobSize.toPx() / 2
                IntOffset((centre.x - half).roundToInt(), (centre.y - half).roundToInt())
            }
            .graphicsLayer { this.alpha = alpha() }
            .size(KnobSize)
            .shadow(3.dp, CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)
            .then(modifier),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(15.dp))
    }
}

@Composable
private fun AwardStrip(
    awards: List<UserAward>?,
    placed: List<PlacedSticker>,
    limit: Int,
    papers: Map<String, CardStickerPaper>,
    releasing: Boolean,
    limitShake: () -> Float,
    enabled: Boolean,
    onTap: (Int) -> Unit,
    onPull: (Int, LayoutCoordinates?, Offset) -> Boolean,
    onFollow: (LayoutCoordinates?, Offset) -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container by animateColorAsState(
        if (releasing) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainer,
        BonchMotion.EffectsColor,
    )
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(container)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Crossfade(releasing, animationSpec = BonchMotion.Effects, modifier = Modifier.weight(1f)) { release ->
                Text(
                    text = stringResource(if (release) R.string.card_stickers_tray_release else R.string.card_stickers_tray_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (release) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
            val spoken = stringResource(R.string.card_stickers_counter_spoken, placed.size, limit)
            Text(
                text = stringResource(R.string.card_stickers_counter, placed.size, limit),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .graphicsLayer { translationX = limitShake().dp.toPx() }
                    .semantics {
                        contentDescription = spoken
                        liveRegion = LiveRegionMode.Polite
                    },
            )
        }
        Box(Modifier.fillMaxWidth().height(StripRowHeight), contentAlignment = Alignment.Center) {
            when {
                awards == null -> Unit
                awards.isEmpty() -> Text(
                    text = stringResource(R.string.card_stickers_tray_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )

                else -> LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(awards, key = { it.id }) { award ->
                        AwardTile(
                            award = award,
                            paper = papers[award.award.sticker.id],
                            isPlaced = placed.any { it.userAwardId == award.id },
                            enabled = enabled,
                            onTap = { onTap(award.id) },
                            onPull = { node, position -> onPull(award.id, node, position) },
                            onFollow = onFollow,
                            onRelease = onRelease,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AwardTile(
    award: UserAward,
    paper: CardStickerPaper?,
    isPlaced: Boolean,
    enabled: Boolean,
    onTap: () -> Unit,
    onPull: (LayoutCoordinates?, Offset) -> Boolean,
    onFollow: (LayoutCoordinates?, Offset) -> Unit,
    onRelease: () -> Unit,
) {
    var node by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val pull by rememberUpdatedState(onPull)
    val follow by rememberUpdatedState(onFollow)
    val release by rememberUpdatedState(onRelease)
    val placedNow by rememberUpdatedState(isPlaced)
    val dimmed by animateFloatAsState(if (isPlaced) 0.55f else 1f, BonchMotion.Effects)
    val placedLabel = stringResource(R.string.card_stickers_tile_placed)
    Box(
        Modifier
            .size(TileSize)
            .onGloballyPositioned { node = it }
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClickLabel = stringResource(if (isPlaced) R.string.card_stickers_tile_select else R.string.card_stickers_tile_stick),
                onClick = onTap,
            )
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var travelled = Offset.Zero
                    var pulling = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (!pulling) {
                            travelled += change.positionChange()
                            if (travelled.getDistance() <= viewConfiguration.touchSlop) continue
                            val upward = travelled.y < 0 && abs(travelled.y) > abs(travelled.x) * 1.2f
                            if (!upward || placedNow || !pull(node, change.position)) break
                            pulling = true
                        }
                        follow(node, change.position)
                        change.consume()
                    }
                    if (pulling) release()
                }
            }
            .semantics(mergeDescendants = true) {
                contentDescription = award.award.title
                if (isPlaced) stateDescription = placedLabel
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().padding(8.dp).alpha(dimmed)) {
            if (paper != null) {
                PaperPicture(paper.image, Modifier.fillMaxSize())
            } else {
                AwardMedal(
                    sticker = award.award.sticker,
                    playback = AwardMedalPlayback.ONCE,
                    active = false,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (isPlaced) {
            Icon(
                imageVector = BonchIcons.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp),
            )
        }
    }
}

@Composable
private fun PaperPicture(image: ImageBitmap, modifier: Modifier = Modifier) {
    Spacer(
        modifier.drawBehind {
            val factor = size.minDimension / image.width
            withTransform({
                translate((size.width - image.width * factor) / 2, (size.height - image.height * factor) / 2)
                scale(factor, factor, Offset.Zero)
            }) {
                drawImage(image, filterQuality = FilterQuality.Medium)
            }
        },
    )
}

private class StickerShadow(val image: ImageBitmap, val paperSide: Float)

private object StickerShadows {
    private val made = java.util.WeakHashMap<CardStickerPaper, StickerShadow>()

    fun of(paper: CardStickerPaper): StickerShadow = made.getOrPut(paper) {
        val source = paper.levels.last()
        val blur = Paint().apply { maskFilter = BlurMaskFilter(source.width * SHADOW_BLUR, BlurMaskFilter.Blur.NORMAL) }
        StickerShadow(source.extractAlpha(blur, null).asImageBitmap(), source.width.toFloat())
    }
}

private val CanvasMargin = 16.dp
private val HintMinHeight = 300.dp
private val HintReserve = 104.dp
private val SelectionMargin = 10.dp
private val SelectionGrip = 16.dp
private val KnobSize = 30.dp
private val KnobGrip = 24.dp
private val TileSize = 76.dp
private val StripRowHeight = 100.dp

private const val SHADOW_OPACITY = 0.28f
private const val SHADOW_DROP_DP = 10f
private const val SHADOW_BLUR = 0.1f

private const val SHAKE_VELOCITY = -320f
