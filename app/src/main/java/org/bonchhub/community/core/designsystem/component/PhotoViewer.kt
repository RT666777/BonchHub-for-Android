package org.bonchhub.community.core.designsystem.component

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import coil3.ImageLoader
import coil3.compose.AsyncImage
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.video.domain.VideoStream
import org.bonchhub.community.core.video.ui.GalleryVideoCentreButton
import org.bonchhub.community.core.video.ui.GalleryVideoLayer
import org.bonchhub.community.core.video.ui.GalleryVideoScrubber
import org.bonchhub.community.core.video.ui.rememberGalleryVideoPlayback
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private const val MAX_ZOOM = 4f

private const val DOUBLE_TAP_ZOOM = 2.5f

private val DismissDistance = 96.dp
private val DismissVelocity = 1000.dp

private const val PULL_MIN_SLOPE = 0.58f

@Composable
fun PhotoViewer(
    photos: List<String>,
    initialIndex: Int,
    onDismiss: () -> Unit,
    contentDescription: String?,
    imageLoader: ImageLoader? = null,
    header: (@Composable (page: Int) -> Unit)? = null,
    footer: (@Composable (page: Int) -> Unit)? = null,
) = PhotoViewer(
    media = remember(photos) { photos.map(::ViewerMedia) },
    initialIndex = initialIndex,
    onDismiss = onDismiss,
    contentDescription = contentDescription,
    imageLoader = imageLoader,
    header = header,
    footer = footer,
)

@Immutable
data class ViewerMedia(val model: String, val video: ViewerVideo? = null)

@Immutable
data class ViewerVideo(val stream: VideoStream, val durationMs: Long) {
    constructor(uri: String, durationMs: Long) : this(VideoStream.Direct(uri), durationMs)
}

@Composable
@JvmName("PhotoViewerOfMedia")
fun PhotoViewer(
    media: List<ViewerMedia>,
    initialIndex: Int,
    onDismiss: () -> Unit,
    contentDescription: String?,
    imageLoader: ImageLoader? = null,
    header: (@Composable (page: Int) -> Unit)? = null,
    footer: (@Composable (page: Int) -> Unit)? = null,
) {
    val photos = media
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { dialogWindow?.setDimAmount(0f) }

        val density = LocalDensity.current
        val dismissDistance = with(density) { DismissDistance.toPx() }
        val dismissVelocity = with(density) { DismissVelocity.toPx() }
        val scope = rememberCoroutineScope()

        val pagerState = rememberPagerState(initialPage = initialIndex.coerceIn(0, (photos.size - 1).coerceAtLeast(0))) { photos.size }
        var viewport by remember { mutableStateOf(Size.Zero) }
        val imageSizes = remember { mutableStateMapOf<Int, Size>() }
        var zoom by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        var pull by remember { mutableStateOf(Offset.Zero) }
        var settling by remember { mutableStateOf<Job?>(null) }
        var leaving by remember { mutableStateOf(false) }
        val hasVideo = remember(media) { media.any { it.video != null } }
        val playback = if (hasVideo) rememberGalleryVideoPlayback() else null
        var controlsVisible by remember { mutableStateOf(true) }
        var footerHeight by remember { mutableIntStateOf(0) }
        val currentVideo = media.getOrNull(pagerState.currentPage)?.video

        fun panLimit(scale: Float): Offset {
            val fitted = fittedSize(imageSizes[pagerState.currentPage], viewport)
            return Offset(
                x = max(0f, (fitted.width * scale - viewport.width) / 2f),
                y = max(0f, (fitted.height * scale - viewport.height) / 2f),
            )
        }

        fun clamped(value: Offset, scale: Float): Offset {
            val limit = panLimit(scale)
            return Offset(value.x.coerceIn(-limit.x, limit.x), value.y.coerceIn(-limit.y, limit.y))
        }

        fun animateTo(targetZoom: Float, targetOffset: Offset) {
            settling?.cancel()
            val startZoom = zoom
            val startOffset = offset
            settling = scope.launch {
                animate(0f, 1f, animationSpec = BonchMotion.Rebound) { fraction, _ ->
                    zoom = startZoom + (targetZoom - startZoom) * fraction
                    offset = startOffset + (targetOffset - startOffset) * fraction
                }
            }
        }

        fun releasePull(velocity: Velocity) {
            settling?.cancel()
            val start = pull
            val away = abs(start.y) > dismissDistance || abs(velocity.y) > dismissVelocity
            if (!away) {
                playback?.resumeAfterGesture()
                settling = scope.launch {
                    coroutineScope {
                        launch {
                            animate(start.x, 0f, initialVelocity = velocity.x, animationSpec = BonchMotion.Rebound) { value, _ ->
                                pull = pull.copy(x = value)
                            }
                        }
                        animate(start.y, 0f, initialVelocity = velocity.y, animationSpec = BonchMotion.Rebound) { value, _ ->
                            pull = pull.copy(y = value)
                        }
                    }
                }
                return
            }
            val direction = if (abs(velocity.y) > dismissVelocity) velocity.y else start.y
            val target = if (direction < 0f) -viewport.height else viewport.height
            leaving = true
            settling = scope.launch {
                animate(start.y, target, initialVelocity = velocity.y, animationSpec = BonchMotion.Rebound) { value, _ ->
                    pull = pull.copy(y = value)
                }
                onDismiss()
            }
        }

        LaunchedEffect(pagerState.currentPage) {
            settling?.cancel()
            zoom = 1f
            offset = Offset.Zero
            val video = media.getOrNull(pagerState.currentPage)?.video
            playback?.select(pagerState.currentPage, video?.stream, video?.durationMs ?: 0)
            controlsVisible = true
        }

        val isPlaying = playback?.isPlaying == true
        LaunchedEffect(controlsVisible, isPlaying, playback?.isScrubbing, pagerState.currentPage) {
            if (controlsVisible && isPlaying && currentVideo != null && playback?.isScrubbing != true) {
                delay(VideoControlsHideMs)
                controlsVisible = false
            }
        }

        val pullFraction = if (viewport.height > 0f) (abs(pull.y) / (viewport.height / 2f)).coerceIn(0f, 1f) else 0f

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { size: IntSize -> viewport = size.toSize() }
                .background(Color.Black.copy(alpha = 1f - pullFraction)),
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = zoom <= 1f && pull == Offset.Zero,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val isCurrent = page == pagerState.currentPage
                val video = photos[page].video
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(isCurrent) {
                            if (!isCurrent) return@pointerInput
                            if (video != null) {
                                detectTapGestures(onTap = { controlsVisible = !controlsVisible })
                                return@pointerInput
                            }
                            detectTapGestures(
                                onTap = { onDismiss() },
                                onDoubleTap = { tap ->
                                    if (zoom > 1f) {
                                        animateTo(1f, Offset.Zero)
                                    } else {
                                        val fromCentre = tap - Offset(size.width / 2f, size.height / 2f)
                                        val target = fromCentre * (1f - DOUBLE_TAP_ZOOM)
                                        animateTo(DOUBLE_TAP_ZOOM, clamped(target, DOUBLE_TAP_ZOOM))
                                    }
                                },
                            )
                        }
                        .pointerInput(isCurrent) {
                            if (!isCurrent) return@pointerInput
                            detectPhotoGestures(
                                isZoomed = { zoom > 1f },
                                canPage = { dx ->
                                    if (dx < 0f) pagerState.canScrollForward else pagerState.canScrollBackward
                                },
                                onStart = { if (!leaving) settling?.cancel() },
                                onTransform = { centroid, pan, gestureZoom ->
                                    val next = (zoom * gestureZoom).coerceIn(1f, MAX_ZOOM)
                                    val fromCentre = centroid - Offset(size.width / 2f, size.height / 2f)
                                    val moved = fromCentre - (fromCentre - offset) * (next / zoom) + pan
                                    zoom = next
                                    offset = clamped(moved, next)
                                },
                                onTransformEnd = {
                                    if (zoom < 1.05f) animateTo(1f, Offset.Zero)
                                },
                                onPull = { delta ->
                                    if (!leaving) {
                                        if (video != null) playback?.holdForGesture()
                                        pull += delta
                                    }
                                },
                                onPullEnd = { velocity -> if (!leaving) releasePull(velocity) },
                            )
                        }
                        .graphicsLayer {
                            val pullScale = 1f - 0.15f * pullFraction
                            scaleX = zoom * pullScale
                            scaleY = zoom * pullScale
                            translationX = offset.x + pull.x
                            translationY = offset.y + pull.y
                        },
                ) {
                    if (imageLoader != null) {
                        AsyncImage(
                            model = photos[page].model,
                            contentDescription = contentDescription,
                            imageLoader = imageLoader,
                            contentScale = ContentScale.Fit,
                            onSuccess = { state -> imageSizes[page] = state.painter.intrinsicSize },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        AsyncImage(
                            model = photos[page].model,
                            contentDescription = contentDescription,
                            contentScale = ContentScale.Fit,
                            onSuccess = { state -> imageSizes[page] = state.painter.intrinsicSize },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (video != null && playback != null && playback.loadedPage == page) {
                        val poster = imageSizes[page]
                        GalleryVideoLayer(
                            playback = playback,
                            fallbackAspect = poster?.let { it.width / it.height } ?: 0f,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            val chromeAlpha = 1f - pullFraction
            val videoControlsAlpha by animateFloatAsState(
                targetValue = if (controlsVisible && currentVideo != null) 1f else 0f,
                animationSpec = BonchMotion.Effects,
                label = "video-controls",
            )
            if (playback != null && currentVideo != null && videoControlsAlpha > 0f) {
                GalleryVideoCentreButton(
                    playback = playback,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .graphicsLayer { alpha = chromeAlpha * videoControlsAlpha },
                )
                GalleryVideoScrubber(
                    playback = playback,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .safeDrawingPadding()
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            bottom = when {
                                footer != null -> with(density) { footerHeight.toDp() } + 8.dp
                                photos.size > 1 -> 48.dp
                                else -> 16.dp
                            },
                        )
                        .widthIn(max = 560.dp)
                        .graphicsLayer { alpha = chromeAlpha * videoControlsAlpha },
                )
            }
            if (header != null || footer != null) {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(120.dp)
                        .graphicsLayer { alpha = chromeAlpha }
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent))),
                )
            }
            if (footer != null) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(180.dp)
                        .graphicsLayer { alpha = chromeAlpha }
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))),
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .safeDrawingPadding()
                    .padding(4.dp)
                    .graphicsLayer { alpha = chromeAlpha },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = Color.White,
                    )
                }
                if (header != null) {
                    Box(Modifier.weight(1f).padding(start = 4.dp, end = 12.dp)) { header(pagerState.currentPage) }
                }
            }

            if (footer != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .safeDrawingPadding()
                        .onSizeChanged { footerHeight = it.height }
                        .graphicsLayer { alpha = chromeAlpha },
                ) { footer(pagerState.currentPage) }
            } else if (photos.size > 1) {
                Text(
                    text = stringResource(
                        R.string.photo_position,
                        pagerState.currentPage + 1,
                        photos.size,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier
                        .safeDrawingPadding()
                        .padding(16.dp)
                        .align(Alignment.BottomCenter)
                        .graphicsLayer { alpha = chromeAlpha },
                )
            }
        }
    }
}

private const val VideoControlsHideMs = 3_000L

private fun fittedSize(intrinsic: Size?, viewport: Size): Size {
    if (intrinsic == null || intrinsic.width <= 0f || intrinsic.height <= 0f ||
        !intrinsic.width.isFinite() || !intrinsic.height.isFinite()
    ) {
        return viewport
    }
    val scale = min(viewport.width / intrinsic.width, viewport.height / intrinsic.height)
    return Size(intrinsic.width * scale, intrinsic.height * scale)
}

private enum class PhotoGesture { UNDECIDED, TRANSFORM, PULL, PAGER }

private suspend fun PointerInputScope.detectPhotoGestures(
    isZoomed: () -> Boolean,
    canPage: (dx: Float) -> Boolean,
    onStart: () -> Unit,
    onTransform: (centroid: Offset, pan: Offset, zoom: Float) -> Unit,
    onTransformEnd: () -> Unit,
    onPull: (delta: Offset) -> Unit,
    onPullEnd: (velocity: Velocity) -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    onStart()
    val slop = viewConfiguration.touchSlop
    val velocity = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
    var mode = PhotoGesture.UNDECIDED
    var travel = Offset.Zero

    while (true) {
        val event = awaitPointerEvent()
        val pressed = event.changes.filter { it.pressed }
        if (pressed.isEmpty()) break
        if (mode == PhotoGesture.UNDECIDED && event.changes.any { it.isConsumed }) {
            mode = PhotoGesture.PAGER
        }
        if (mode == PhotoGesture.PAGER) continue

        if (mode == PhotoGesture.UNDECIDED) {
            if (pressed.size > 1) {
                mode = PhotoGesture.TRANSFORM
            } else {
                travel += event.calculatePan()
                if (travel.getDistance() > slop) {
                    mode = when {
                        isZoomed() -> PhotoGesture.TRANSFORM
                        abs(travel.y) > abs(travel.x) * PULL_MIN_SLOPE -> PhotoGesture.PULL
                        !canPage(travel.x) -> PhotoGesture.PULL
                        else -> PhotoGesture.PAGER
                    }
                }
            }
        }

        when (mode) {
            PhotoGesture.TRANSFORM -> {
                onTransform(event.calculateCentroid(useCurrent = true), event.calculatePan(), event.calculateZoom())
                event.changes.forEach { it.consume() }
            }
            PhotoGesture.PULL -> {
                val finger = pressed.first()
                velocity.addPosition(finger.uptimeMillis, finger.position)
                onPull(finger.positionChange())
                event.changes.forEach { it.consume() }
            }
            PhotoGesture.UNDECIDED, PhotoGesture.PAGER -> Unit
        }
    }

    when (mode) {
        PhotoGesture.TRANSFORM -> onTransformEnd()
        PhotoGesture.PULL -> onPullEnd(velocity.calculateVelocity())
        PhotoGesture.UNDECIDED, PhotoGesture.PAGER -> Unit
    }
}
