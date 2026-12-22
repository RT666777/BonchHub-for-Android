package org.bonchhub.community.feature.spotlight.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.easedScrim
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.feature.spotlight.domain.Spotlight
import org.bonchhub.community.feature.spotlight.domain.SpotlightAnswer
import org.bonchhub.community.feature.spotlight.domain.SpotlightForm
import org.bonchhub.community.feature.spotlight.domain.SpotlightFormDraft
import org.bonchhub.community.feature.spotlight.domain.SpotlightOutcome
import org.bonchhub.community.feature.spotlight.domain.SpotlightPresentation
import org.bonchhub.community.feature.spotlight.domain.spotlightRefusalOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
internal fun SpotlightSheet(
    presentation: SpotlightPresentation,
    hasAction: Boolean,
    onSubmit: suspend (Map<String, SpotlightAnswer>) -> Unit,
    onFinished: (SpotlightOutcome) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spotlight = presentation.spotlight
    val form = spotlight.form
    val scope = rememberCoroutineScope()
    val currentOnFinished by rememberUpdatedState(onFinished)
    val currentOnSubmit by rememberUpdatedState(onSubmit)
    val focusManager = LocalFocusManager.current
    val darkPage = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val scrimAlpha = if (darkPage) SCRIM_ALPHA_DARK else SCRIM_ALPHA_LIGHT

    val draftState = rememberSaveable(form, saver = formDraftSaver(form)) {
        mutableStateOf(form?.let(SpotlightFormDraft::of))
    }
    var draft by draftState
    val focusRequesters = remember(form) { form?.fields?.associate { it.key to FocusRequester() }.orEmpty() }
    val guarded by rememberUpdatedState(draft?.hasUnsentChanges == true)

    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val floating = maxWidth >= FloatingMinSize && maxHeight >= FloatingMinSize
        val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

        val sheetWidth: Dp
        val sheetHeight: Dp
        val sheetTop: Dp
        if (floating) {
            sheetWidth = min(FloatingWidth, maxWidth - FloatingMargin * 2)
            sheetHeight = min(FloatingHeight, maxHeight - FloatingMargin * 2)
            sheetTop = (maxHeight - sheetHeight) / 2
        } else {
            sheetWidth = min(maxWidth, SheetMaxWidth)
            sheetTop = statusBar
            sheetHeight = maxHeight - sheetTop
        }
        val shape = if (floating) {
            RoundedCornerShape(SheetCorner)
        } else {
            RoundedCornerShape(topStart = SheetCorner, topEnd = SheetCorner)
        }

        val compactHeight = maxHeight < CompactHeight

        val travel = with(density) { (maxHeight - sheetTop).toPx() }
        val sheetHeightPx = with(density) { sheetHeight.toPx() }
        val windowHeightPx = with(density) { maxHeight.toPx() }
        val dismissVelocity = with(density) { DismissVelocity.toPx() }

        val keyboard = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
        val belowSheet = maxHeight - sheetTop - sheetHeight
        val lift = if (form != null) max(0.dp, keyboard - belowSheet) else 0.dp

        var entered by rememberSaveable { mutableStateOf(false) }
        val offset = remember { Animatable(if (entered) 0f else travel) }
        var leaving by remember { mutableStateOf(false) }
        var dragged by remember { mutableFloatStateOf(0f) }

        fun rubberBand(pull: Float): Float = (1f - 1f / (pull * RUBBER_BAND / windowHeightPx + 1f)) * windowHeightPx

        fun pullFor(stretch: Float): Float =
            if (stretch >= windowHeightPx) Float.MAX_VALUE else windowHeightPx / RUBBER_BAND * stretch / (windowHeightPx - stretch)

        fun offsetFor(raw: Float): Float = when {
            raw < 0f -> -rubberBand(-raw)
            guarded -> raw * GUARDED_RESISTANCE
            else -> raw
        }

        fun rawFor(current: Float): Float = when {
            current < 0f -> -pullFor(-current)
            guarded -> current / GUARDED_RESISTANCE
            else -> current
        }

        fun close(outcome: SpotlightOutcome, velocity: Float = 0f) {
            if (leaving) return
            leaving = true
            focusManager.clearFocus()
            scope.launch {
                if (offset.value < 0f) offset.snapTo(0f)
                var reported = false
                fun report() {
                    if (reported) return
                    reported = true
                    currentOnFinished(outcome)
                }
                offset.animateTo(travel * EXIT_OVERSHOOT, BonchMotion.Sheet, initialVelocity = velocity) {
                    if (value >= travel) report()
                }
                report()
            }
        }

        fun closeDeliberately() =
            close(if (draft?.phase == SpotlightFormDraft.Phase.SENT) SpotlightOutcome.SUBMITTED else SpotlightOutcome.DISMISSED)

        fun startDrag() {
            dragged = rawFor(offset.value)
            focusManager.clearFocus()
            scope.launch { offset.stop() }
        }

        fun dragBy(delta: Float) {
            dragged += delta
            val target = offsetFor(dragged)
            scope.launch { offset.snapTo(target) }
        }

        fun release(velocity: Float) {
            val far = offset.value > sheetHeightPx * DISMISS_FRACTION
            val shouldClose = !guarded && (velocity > dismissVelocity || (far && velocity > -dismissVelocity / 3))
            if (shouldClose) {
                close(SpotlightOutcome.DISMISSED, velocity)
            } else {
                scope.launch { offset.animateTo(0f, BonchMotion.Sheet, initialVelocity = velocity) }
            }
        }

        LaunchedEffect(Unit) {
            if (entered) return@LaunchedEffect
            entered = true
            offset.animateTo(0f, BonchMotion.Sheet)
        }

        LaunchedEffect(Unit) { focusManager.clearFocus() }

        BackHandler(enabled = !leaving) { closeDeliberately() }

        val interactive = !leaving

        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val shown = 1f - (offset.value / travel).coerceIn(0f, 1f)
                    drawRect(Color.Black, alpha = scrimAlpha * shown)
                }
                .then(
                    if (interactive) {
                        Modifier.pointerInput(Unit) {
                            detectTapGestures {
                                if (guarded) focusManager.clearFocus() else close(SpotlightOutcome.DISMISSED)
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
        )

        val dragState = rememberDraggableState { delta -> dragBy(delta) }

        val sheetScroll = remember(travel, sheetHeightPx, windowHeightPx) {
            object : NestedScrollConnection {
                var active = false

                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source != NestedScrollSource.UserInput || !active) return Offset.Zero
                    val dy = available.y
                    val back = when {
                        dragged > 0f && dy < 0f -> max(dy, -dragged)
                        dragged < 0f && dy > 0f -> kotlin.math.min(dy, -dragged)
                        else -> 0f
                    }
                    if (back == 0f) return Offset.Zero
                    dragBy(back)
                    return Offset(0f, back)
                }

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
                    if (!active) {
                        active = true
                        startDrag()
                    }
                    dragBy(available.y)
                    return Offset(0f, available.y)
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (!active) return Velocity.Zero
                    active = false
                    if (offset.value == 0f) return Velocity.Zero
                    release(available.y)
                    return available
                }
            }
        }
        val paneTitle = spotlight.title

        Box(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = sheetTop)
                .layout { measurable, _ ->
                    val width = sheetWidth.roundToPx()
                    val height = sheetHeightPx.roundToInt()
                    val stretch = (-offset.value).coerceAtLeast(0f).roundToInt()
                    val placeable = measurable.measure(Constraints.fixed(width, height + stretch))
                    layout(width, height) { placeable.place(0, -stretch) }
                }
                .graphicsLayer { translationY = offset.value.coerceAtLeast(0f) }
                .clip(shape)
                .background(Color.Black)
                .semantics { this.paneTitle = paneTitle }
                .then(
                    if (interactive) {
                        Modifier
                            .nestedScroll(sheetScroll)
                            .draggable(
                                state = dragState,
                                orientation = Orientation.Vertical,
                                onDragStarted = { startDrag() },
                                onDragStopped = { velocity -> release(velocity) },
                            )
                    } else {
                        Modifier
                    },
                ),
        ) {
            val currentDraft = draft
            SpotlightCard(
                spotlight = spotlight,
                artwork = presentation.artwork as? BitmapSpotlightArtwork,
                hasAction = hasAction && form == null,
                bottomInset = if (floating) 0.dp else navigationBar,
                compactHeight = compactHeight,
                onClose = if (interactive) ({ closeDeliberately() }) else null,
                onAction = if (interactive) ({ close(SpotlightOutcome.ACTION) }) else null,
                form = currentDraft?.let { formDraft ->
                    FormBinding(
                        draft = formDraft,
                        lift = lift,
                        focusRequesters = focusRequesters,
                        onDraft = { draft = it },
                        onSubmit = submit@{
                            val (next, problem) = (draft ?: return@submit).submitted()
                            draft = next
                            if (problem != null) {
                                focusOn(problem, next, focusRequesters, focusManager::clearFocus)
                                return@submit
                            }
                            if (next.phase != SpotlightFormDraft.Phase.SENDING) return@submit
                            scope.launch {
                                val failure = try {
                                    currentOnSubmit(next.answers())
                                    null
                                } catch (cancellation: CancellationException) {
                                    throw cancellation
                                } catch (error: Exception) {
                                    error
                                }
                                val latest = draft ?: return@launch
                                if (failure == null) {
                                    focusManager.clearFocus()
                                    draft = latest.sent()
                                } else {
                                    val rejected = latest.rejected(spotlightRefusalOf(failure))
                                    draft = rejected.draft
                                    focusOn(rejected.firstProblem, rejected.draft, focusRequesters, focusManager::clearFocus)
                                }
                            }
                        },
                        onDone = if (interactive) ({ close(SpotlightOutcome.SUBMITTED) }) else null,
                    )
                },
            )
        }
    }
}

private fun focusOn(
    key: String?,
    draft: SpotlightFormDraft,
    requesters: Map<String, FocusRequester>,
    clearFocus: () -> Unit,
) {
    val field = draft.form.fields.firstOrNull { it.key == key }
    if (field != null && field.kind.isTyped) {
        requesters[field.key]?.requestFocus()
    } else if (key != null) {
        clearFocus()
    }
}

private fun formDraftSaver(form: SpotlightForm?) = Saver<MutableState<SpotlightFormDraft?>, Any>(
    save = { state ->
        val draft = state.value ?: return@Saver null
        arrayListOf(HashMap(draft.texts), HashMap(draft.flags), draft.phase == SpotlightFormDraft.Phase.SENT)
    },
    restore = { saved ->
        @Suppress("UNCHECKED_CAST")
        val parts = saved as List<Any>
        mutableStateOf(
            form?.let(SpotlightFormDraft::of)?.restored(
                texts = parts[0] as Map<String, String>,
                flags = parts[1] as Map<String, Boolean>,
                sent = parts[2] as Boolean,
            ),
        )
    },
)

private class FormBinding(
    val draft: SpotlightFormDraft,
    val lift: Dp,
    val focusRequesters: Map<String, FocusRequester>,
    val onDraft: (SpotlightFormDraft) -> Unit,
    val onSubmit: () -> Unit,
    val onDone: (() -> Unit)?,
)

@Stable
private class FormCover {
    val content = Animatable(0f)
    var measured = false
    var below by mutableFloatStateOf(0f)
    var limit by mutableFloatStateOf(Float.MAX_VALUE)

    fun height(): Float = (content.value + below).coerceAtMost(limit)
}

@Composable
private fun SpotlightCard(
    spotlight: Spotlight,
    artwork: BitmapSpotlightArtwork?,
    hasAction: Boolean,
    bottomInset: Dp,
    compactHeight: Boolean,
    onClose: (() -> Unit)?,
    onAction: (() -> Unit)?,
    form: FormBinding?,
) {
    var textHeight by remember { mutableIntStateOf(0) }
    val formCover = remember { FormCover() }
    val covered: () -> Float = if (form != null) formCover::height else ({ textHeight.toFloat() })
    val density = LocalDensity.current
    val fade = with(density) { LegibilityFade.toPx() }

    Box(Modifier.fillMaxSize()) {
        if (artwork != null) {
            Image(
                bitmap = artwork.photo,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Image(
                bitmap = artwork.backdrop,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val height = covered()
                        val top = (size.height - height - fade).coerceAtLeast(0f)
                        val solid = (size.height - height).coerceIn(top + 1f, size.height)
                        drawRect(
                            brush = easedScrim(
                                Color.Black,
                                startFraction = top / size.height,
                                endFraction = solid / size.height,
                                endAlpha = 1f,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
            )
        } else {
            PlainBackdrop(Modifier.fillMaxSize())
        }

        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val height = covered()
                    val top = (size.height - height - fade).coerceAtLeast(0f)
                    val full = (size.height - height * SCRIM_FULL_AT).coerceIn(top + 1f, size.height)
                    drawRect(
                        easedScrim(
                            Color.Black,
                            startFraction = top / size.height,
                            endFraction = full / size.height,
                            endAlpha = TEXT_SCRIM_ALPHA,
                        ),
                    )
                },
        )

        CompositionLocalProvider(
            LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(MAX_FONT_SCALE)),
            LocalContentColor provides Color.White,
        ) {
            if (form != null) {
                FormLayer(spotlight, form, formCover, bottomInset, compactHeight)
            } else {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { textHeight = it.height }
                        .padding(horizontal = 24.dp)
                        .padding(top = 8.dp, bottom = bottomInset + if (hasAction) 16.dp else 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(Modifier.widthIn(max = ReadableWidth).fillMaxWidth()) {
                        CardHeader(spotlight, compactHeight)
                        val action = spotlight.action
                        if (hasAction && action != null) {
                            SpotlightPrimaryButton(
                                title = action.title,
                                busy = false,
                                onClick = onAction,
                                modifier = Modifier.padding(top = 24.dp),
                            )
                        }
                    }
                }
            }

            CloseButton(onClose, Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp))
        }
    }
}

@Composable
private fun CardHeader(spotlight: Spotlight, compactHeight: Boolean) {
    spotlight.eyebrow?.let { eyebrow ->
        Text(
            text = eyebrow,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(bottom = 6.dp),
        )
    }
    Text(
        text = spotlight.title,
        style = MaterialTheme.typography.headlineLarge,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        maxLines = if (compactHeight) 2 else 4,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { heading() },
    )
    if (spotlight.body.isNotEmpty()) {
        Text(
            text = spotlight.body,
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.86f),
            maxLines = if (compactHeight) 3 else 12,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun FormLayer(
    spotlight: Spotlight,
    form: FormBinding,
    cover: FormCover,
    bottomInset: Dp,
    compactHeight: Boolean,
) {
    val draft = form.draft
    val scope = rememberCoroutineScope()
    val bottomPadding = max(bottomInset + 14.dp - form.lift, 16.dp)
    val density = LocalDensity.current

    BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = form.lift)) {
        val viewport = maxHeight
        val below = with(density) { (bottomPadding + form.lift).toPx() }
        val limit = with(density) { (viewport + form.lift).toPx() }
        SideEffect {
            cover.below = below
            cover.limit = limit
        }
        Column(
            Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val fadeEnd = ((TopClearance - 6.dp).toPx() / size.height).coerceIn(0f, 1f)
                    drawRect(
                        Brush.verticalGradient(0f to Color.Transparent, fadeEnd to Color.Black),
                        blendMode = BlendMode.DstIn,
                    )
                }
                .verticalScroll(rememberScrollState(), reverseScrolling = true),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = viewport)
                    .padding(top = TopClearance, bottom = bottomPadding)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                AnimatedContent(
                    targetState = draft.phase == SpotlightFormDraft.Phase.SENT,
                    transitionSpec = {
                        (
                            fadeIn(BonchMotion.FadeThroughIn) +
                                scaleIn(BonchMotion.FadeThroughIn, initialScale = BonchMotion.FadeThroughScale)
                            ) togetherWith fadeOut(BonchMotion.FadeThroughOut) using
                            SizeTransform(clip = false) { _, _ -> BonchMotion.Expand }
                    },
                    contentAlignment = Alignment.BottomStart,
                    label = "spotlight-form",
                    modifier = Modifier
                        .widthIn(max = ReadableWidth)
                        .fillMaxWidth()
                        .onSizeChanged { size ->
                            val height = size.height.toFloat()
                            scope.launch {
                                if (cover.measured) {
                                    cover.content.animateTo(height, BonchMotion.Progress)
                                } else {
                                    cover.measured = true
                                    cover.content.snapTo(height)
                                }
                            }
                        },
                ) { sent ->
                    if (sent) {
                        SpotlightFormSuccess(
                            title = draft.form.successTitle ?: stringResource(R.string.spotlight_form_success),
                            message = draft.form.successBody,
                            onDone = form.onDone,
                        )
                    } else {
                        Column {
                            CardHeader(spotlight, compactHeight)
                            SpotlightFormFields(
                                draft = draft,
                                focusRequesters = form.focusRequesters,
                                onText = { key, value -> form.onDraft(form.draft.withText(key, value)) },
                                onSelect = { key, option -> form.onDraft(form.draft.select(key, option)) },
                                onToggle = { key -> form.onDraft(form.draft.toggle(key)) },
                                onLeave = { key -> form.onDraft(form.draft.leave(key)) },
                                onSubmit = form.onSubmit,
                                modifier = Modifier.padding(top = 24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CloseButton(onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.action_close)
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(32.dp).background(Color.Black.copy(alpha = 0.42f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun PlainBackdrop(modifier: Modifier = Modifier) {
    Box(
        modifier.drawWithCache {
            val base = Brush.verticalGradient(
                0f to lerp(BrandSeed, Color.White, 0.18f),
                0.35f to BrandSeed,
                0.75f to lerp(BrandSeed, Color.Black, 0.55f),
                1f to lerp(BrandSeed, Color.Black, 0.82f),
            )
            val glow = Brush.radialGradient(
                colors = listOf(lerp(BrandSeed, Color.White, 0.45f).copy(alpha = 0.55f), Color.Transparent),
                center = Offset(size.width * 0.85f, size.height * 0.12f),
                radius = size.width * 0.9f,
            )
            onDrawBehind {
                drawRect(base)
                drawRect(glow)
            }
        },
    )
}

private val BrandSeed = Color(0xFF0B57D0)

private val SheetCorner = 28.dp
private val SheetMaxWidth = 640.dp
private val FloatingMinSize = 600.dp
private val FloatingWidth = 560.dp
private val FloatingHeight = 820.dp
private val FloatingMargin = 40.dp
private val CompactHeight = 480.dp
private val ReadableWidth = 560.dp

private val TopClearance = 64.dp

private val LegibilityFade = 150.dp

private val DismissVelocity = 900.dp

private const val DISMISS_FRACTION = 0.3f

private const val RUBBER_BAND = 0.55f

private const val GUARDED_RESISTANCE = 0.25f
private const val EXIT_OVERSHOOT = 1.05f
private const val SCRIM_ALPHA_LIGHT = 0.32f
private const val SCRIM_ALPHA_DARK = 0.5f
private const val TEXT_SCRIM_ALPHA = 0.56f

private const val SCRIM_FULL_AT = 0.5f
private const val MAX_FONT_SCALE = 1.3f
