package org.bonchhub.community.feature.onboarding.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size as ImageSize
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.BonchHubTheme
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.onboarding.domain.OnboardingSlide
import org.bonchhub.community.feature.onboarding.domain.fadesTop
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun OnboardingHost(tabs: List<OnboardingTab>, viewModel: OnboardingViewModel = hiltViewModel()) {
    val gate by viewModel.gate.collectAsStateWithLifecycle()
    val presentation = (gate as? OnboardingGate.Shown)?.presentation ?: return
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val leaving = remember { Animatable(0f) }
    LaunchedEffect(presentation.isLeaving) {
        if (!presentation.isLeaving) return@LaunchedEffect
        leaving.animateTo(1f, BonchMotion.OnboardingLeave)
        viewModel.onDismissed()
    }

    BonchHubTheme(darkTheme = true) {
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(MaxFontScale)),
        ) {
            OnboardingScreen(
                presentation = presentation,
                settings = settings,
                tabs = tabs,
                events = viewModel.events,
                onApproachingSettings = viewModel::onApproachingSettings,
                onOpensProfileChanged = viewModel::onOpensProfileChanged,
                onAddsFeedTabChanged = viewModel::onAddsFeedTabChanged,
                onSave = viewModel::onSave,
                onFinish = viewModel::onFinish,
                modifier = Modifier.graphicsLayer {
                    val progress = leaving.value
                    alpha = 1f - progress
                    val scale = 1f + LeaveApproach * progress
                    scaleX = scale
                    scaleY = scale
                },
            )
        }
    }
}

@Composable
private fun OnboardingScreen(
    presentation: OnboardingPresentation,
    settings: OnboardingSettingsState,
    tabs: List<OnboardingTab>,
    events: Flow<OnboardingEvent>,
    onApproachingSettings: () -> Unit,
    onOpensProfileChanged: (Boolean) -> Unit,
    onAddsFeedTabChanged: (Boolean) -> Unit,
    onSave: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val slides = presentation.slides
    val lastIndex = slides.lastIndex
    var page by rememberSaveable(slides.size) { mutableIntStateOf(0) }
    val position = remember { mutableFloatStateOf(page.toFloat()) }
    var settling by remember { mutableStateOf<Job?>(null) }
    var widthPx by remember { mutableIntStateOf(1) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHaptics.current
    val saving = settings.phase == OnboardingSavePhase.SAVING
    val busy = presentation.isLeaving || saving
    val settingsIndex = slides.indexOfFirst { it is OnboardingSlide.Settings }

    LaunchedEffect(page) {
        if (settingsIndex < 0 || page < settingsIndex - 1) return@LaunchedEffect
        snapshotFlow { position.floatValue }.first { abs(it - page) < SETTLED }
        onApproachingSettings()
    }

    LaunchedEffect(events) {
        events.collect { event ->
            when (event) {
                is OnboardingEvent.Saved -> {
                    if (event.changed) haptics.confirm()
                    onFinish()
                }
                OnboardingEvent.SaveRefused -> haptics.reject()
            }
        }
    }

    fun goTo(target: Int, velocity: Float = 0f) {
        page = target
        settling?.cancel()
        settling = scope.launch {
            animate(position.floatValue, target.toFloat(), velocity, BonchMotion.Onboarding) { value, _ ->
                position.floatValue = value
            }
        }
    }

    fun forward() {
        if (busy) return
        when {
            slides[page] is OnboardingSlide.Settings -> onSave()
            page == lastIndex -> onFinish()
            else -> goTo(page + 1)
        }
    }

    fun back() {
        if (busy || page == 0) return
        goTo(page - 1)
    }

    val activity = LocalActivity.current
    BackHandler {
        when {
            busy -> Unit
            page > 0 -> back()
            else -> activity?.moveTaskToBack(true)
        }
    }

    var dragStartPage by remember { mutableIntStateOf(0) }
    val dragState = rememberDraggableState { delta ->
        position.floatValue = draggedPosition(position.floatValue, -delta / widthPx, lastIndex)
    }

    val currentSlide = slides[page]
    val positionOf = { position.floatValue }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .pointerInput(Unit) {}
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                enabled = !busy,
                onDragStarted = {
                    settling?.cancel()
                    dragStartPage = page
                },
                onDragStopped = { velocity ->
                    val pagesPerSecond = -velocity / widthPx
                    goTo(settledPage(position.floatValue, dragStartPage, pagesPerSecond, lastIndex), pagesPerSecond)
                },
            ),
    ) {
        val wide = maxWidth > maxHeight
        val insets = WindowInsets.safeDrawing.asPaddingValues()

        OnboardingLayout(
            wide = wide,
            position = positionOf,
            settingsIndex = settingsIndex,
            top = insets.calculateTopPadding() + 20.dp,
            bottom = insets.calculateBottomPadding() + 16.dp,
            scene = {
                OnboardingScene(
                    slides = slides,
                    position = positionOf,
                    zooms = !wide,
                    frameSidePadding = SceneSidePadding,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (wide) Modifier else Modifier.clippedAtPanel())
                        .then(if (currentSlide is OnboardingSlide.Intro) Modifier else Modifier.clearAndSetSemantics {}),
                    intro = {
                        val intro = slides.first() as OnboardingSlide.Intro
                        OnboardingIntroPage(
                            intro = intro.page,
                            version = presentation.version,
                            appIcon = presentation.appIcon,
                            features = presentation.release.pages,
                        )
                    },
                ) { _, slide ->
                    when (slide) {
                        is OnboardingSlide.Feature -> FeatureScreenshot(slide)
                        is OnboardingSlide.Settings -> OnboardingSettingsPreview(state = settings, tabs = tabs)
                        is OnboardingSlide.Intro -> Unit
                    }
                }
            },
            panel = {
                Panel(
                    slides = slides,
                    page = page,
                    position = positionOf,
                    wide = wide,
                    settings = settings,
                    saving = saving,
                    enabled = !presentation.isLeaving,
                    onOpensProfileChanged = onOpensProfileChanged,
                    onAddsFeedTabChanged = onAddsFeedTabChanged,
                    onForward = ::forward,
                )
            },
        )

        if (!wide) TopFade(slides = slides, position = positionOf, height = insets.calculateTopPadding() + 120.dp)

        FilledTonalIconButton(
            onClick = ::back,
            enabled = page > 0 && !busy,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                disabledContentColor = MaterialTheme.colorScheme.onSurface,
            ),
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 12.dp, top = 8.dp)
                .graphicsLayer { alpha = position.floatValue.coerceIn(0f, 1f) }
                .then(if (page == 0) Modifier.clearAndSetSemantics {} else Modifier),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.onboarding_back))
        }
    }
}

@Composable
private fun OnboardingLayout(
    wide: Boolean,
    position: () -> Float,
    settingsIndex: Int,
    top: Dp,
    bottom: Dp,
    scene: @Composable () -> Unit,
    panel: @Composable () -> Unit,
) {
    val basePanel = remember { IntArray(2) { -1 } }
    Layout(content = { Box { scene() }; Box { panel() } }) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val topPx = top.roundToPx()
        val bottomPx = bottom.roundToPx()
        if (!wide) {
            val panelPlaceable = measurables[1].measure(Constraints(minWidth = width, maxWidth = width, maxHeight = height))
            val settingsAway = settingsIndex < 0 || position() <= settingsIndex - 1 + SETTLED
            if (settingsAway || basePanel[0] != width) {
                basePanel[0] = width
                basePanel[1] = panelPlaceable.height
            }
            val lift = (panelPlaceable.height - basePanel[1]).coerceAtLeast(0)
            val sceneHeight = (height - basePanel[1] - topPx - SceneGap.roundToPx()).coerceAtLeast(0)
            val scenePlaceable = measurables[0].measure(Constraints.fixed(width, sceneHeight))
            layout(width, height) {
                scenePlaceable.placeWithLayer(0, topPx) { translationY = -lift.toFloat() }
                panelPlaceable.place(0, height - panelPlaceable.height)
            }
        } else {
            val panelWidth = (width * 0.46f).roundToInt().coerceAtMost(WidePanelWidth.roundToPx())
            val panelPlaceable = measurables[1].measure(Constraints(minWidth = panelWidth, maxWidth = panelWidth, maxHeight = height))
            val sceneWidth = (width - panelWidth).coerceAtLeast(0)
            val scenePlaceable = measurables[0].measure(Constraints.fixed(sceneWidth, (height - topPx - bottomPx).coerceAtLeast(0)))
            layout(width, height) {
                scenePlaceable.place(0, topPx)
                panelPlaceable.place(width - panelWidth, ((height - panelPlaceable.height) / 2).coerceAtLeast(0))
            }
        }
    }
}

private fun Modifier.clippedAtPanel(): Modifier = drawWithContent {
    clipRect(
        left = -size.width,
        top = -size.height * 2,
        right = size.width * 2,
        bottom = size.height + SceneGap.toPx(),
    ) { this@drawWithContent.drawContent() }
}

private fun easedBand(color: Color, startY: Float, endY: Float): Brush {
    val steps = 12
    val stops = Array(steps + 1) { index ->
        val t = index / steps.toFloat()
        t to color.copy(alpha = t * t * (3f - 2f * t))
    }
    return Brush.verticalGradient(*stops, startY = startY, endY = endY)
}

@Composable
private fun Panel(
    slides: List<OnboardingSlide>,
    page: Int,
    position: () -> Float,
    wide: Boolean,
    settings: OnboardingSettingsState,
    saving: Boolean,
    enabled: Boolean,
    onOpensProfileChanged: (Boolean) -> Unit,
    onAddsFeedTabChanged: (Boolean) -> Unit,
    onForward: () -> Unit,
) {
    val stage = MaterialTheme.colorScheme.surfaceContainerLowest
    val formShares = remember(slides) { slides.map { if (it is OnboardingSlide.Settings) 1f else 0f } }
    val density = LocalDensity.current
    val backdropReach = with(density) { BackdropReach.toPx() }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (wide) {
                    Modifier
                } else {
                    Modifier.drawWithCache {
                        val brush = easedBand(stage, startY = -backdropReach, endY = 0f)
                        onDrawBehind {
                            drawRect(
                                brush = brush,
                                topLeft = Offset(0f, -backdropReach),
                                size = Size(size.width, backdropReach),
                            )
                        }
                    }
                },
            )
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(horizontal = PanelSidePadding)
            .padding(bottom = 16.dp),
    ) {
        Captions(slides = slides, page = page, position = position)

        if (settings.rows != null) {
            Box(
                Modifier
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints.copy(minHeight = 0))
                        val share = valueAt(position(), formShares).coerceIn(0f, 1f)
                        val height = (placeable.height * share).roundToInt()
                        layout(placeable.width, height) {
                            placeable.placeWithLayer(0, height - placeable.height) { alpha = share }
                        }
                    },
            ) {
                OnboardingSettingsForm(
                    state = settings,
                    onOpensProfileChanged = onOpensProfileChanged,
                    onAddsFeedTabChanged = onAddsFeedTabChanged,
                    modifier = Modifier
                        .padding(top = 16.dp)
                        .fillMaxWidth(),
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        PageDots(count = slides.size, page = page, position = position)
        Spacer(Modifier.height(20.dp))

        val label = when (val slide = slides[page]) {
            is OnboardingSlide.Intro -> slide.page.continueRes
            is OnboardingSlide.Settings -> slide.page.saveRes
            is OnboardingSlide.Feature ->
                if (page == slides.lastIndex) R.string.onboarding_finish else R.string.onboarding_continue
        }
        Button(
            onClick = onForward,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = PanelContentWidth)
                .height(56.dp),
        ) {
            AnimatedContent(
                targetState = if (saving) null else label,
                transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
                contentAlignment = Alignment.Center,
                label = "onboarding-button",
            ) { text ->
                if (text == null) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    Text(text = stringResource(text), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun Captions(slides: List<OnboardingSlide>, page: Int, position: () -> Float) {
    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = {
            slides.forEachIndexed { index, slide ->
                Caption(
                    slide = slide,
                    modifier = Modifier
                        .graphicsLayer {
                            val distance = index - position()
                            translationX = distance * size.width
                            alpha = captionVisibility(index, position())
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }
                        .then(if (index == page) Modifier else Modifier.clearAndSetSemantics {}),
                )
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minHeight = 0)
        val placeables = measurables.map { it.measure(loose) }
        val tallest = placeables.filterIndexed { index, _ -> slides[index] !is OnboardingSlide.Settings }
            .maxOfOrNull { it.height } ?: 0
        val heights = placeables.mapIndexed { index, placeable ->
            if (slides[index] is OnboardingSlide.Settings) placeable.height.toFloat() else tallest.toFloat()
        }
        val height = valueAt(position(), heights).roundToInt()
        layout(constraints.maxWidth, height) {
            placeables.forEachIndexed { index, placeable ->
                val y = if (slides[index] is OnboardingSlide.Settings) height - placeable.height else 0
                placeable.place(0, y)
            }
        }
    }
}

@Composable
private fun Caption(slide: OnboardingSlide, modifier: Modifier = Modifier) {
    val (title, subtitle) = when (slide) {
        is OnboardingSlide.Intro -> slide.page.titleRes to slide.page.subtitleRes
        is OnboardingSlide.Feature -> slide.page.titleRes to slide.page.subtitleRes
        is OnboardingSlide.Settings -> slide.page.titleRes to null
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
    ) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        if (subtitle != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 3,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = PanelContentWidth),
            )
        }
    }
}

@Composable
private fun PageDots(count: Int, page: Int, position: () -> Float) {
    val color = MaterialTheme.colorScheme.onSurface
    val description = stringResource(R.string.onboarding_page_of, page + 1, count)
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clearAndSetSemantics { contentDescription = description },
    ) {
        repeat(count) { index ->
            Box(
                Modifier
                    .layout { measurable, _ ->
                        val nearness = (1f - abs(index - position())).coerceIn(0f, 1f)
                        val width = (DotSize + (ActiveDotWidth - DotSize) * nearness).roundToPx()
                        val height = DotSize.roundToPx()
                        val placeable = measurable.measure(Constraints.fixed(width, height))
                        layout(width, height) { placeable.place(0, 0) }
                    }
                    .drawBehind {
                        val nearness = (1f - abs(index - position())).coerceIn(0f, 1f)
                        drawRoundRect(
                            color = color.copy(alpha = InactiveDotAlpha + (1f - InactiveDotAlpha) * nearness),
                            cornerRadius = CornerRadius(size.height / 2),
                        )
                    },
            )
        }
    }
}

@Composable
private fun FeatureScreenshot(slide: OnboardingSlide.Feature) {
    val context = LocalContext.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxZoom = slide.zoom.coerceAtLeast(1f)
        val request = remember(slide, constraints.maxWidth) {
            ImageRequest.Builder(context)
                .data(slide.page.screenshotRes)
                .size(
                    ImageSize(
                        (constraints.maxWidth * maxZoom).roundToInt().coerceAtLeast(1),
                        (constraints.maxHeight * maxZoom).roundToInt().coerceAtLeast(1),
                    ),
                )
                .build()
        }
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun TopFade(slides: List<OnboardingSlide>, position: () -> Float, height: Dp) {
    val stage = MaterialTheme.colorScheme.surfaceContainerLowest
    val fades = remember(slides) { slides.map { if (it.fadesTop) 1f else 0f } }
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer { alpha = valueAt(position(), fades) }
            .background(
                Brush.verticalGradient(
                    0f to stage,
                    0.45f to stage,
                    1f to Color.Transparent,
                ),
            ),
    )
}

private val SceneSidePadding = 32.dp

internal val PanelSidePadding = 24.dp

private const val SETTLED = 0.001f
private val WidePanelWidth = 440.dp

private val BackdropReach = 36.dp

private val SceneGap = BackdropReach
private val DotSize = 8.dp
private val ActiveDotWidth = 24.dp
private const val InactiveDotAlpha = 0.38f

private const val LeaveApproach = 0.06f
private const val MaxFontScale = 1.3f
