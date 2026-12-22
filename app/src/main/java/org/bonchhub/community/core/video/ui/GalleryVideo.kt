package org.bonchhub.community.core.video.ui

import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.video.data.videoPlayback
import org.bonchhub.community.core.video.domain.VideoStream
import org.bonchhub.community.core.video.domain.knownUri
import org.bonchhub.community.core.video.domain.videoElapsedText
import org.bonchhub.community.core.video.domain.videoRemainingText
import org.bonchhub.community.core.video.domain.videoTimeText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val SPINNER_DELAY_MS = 500L

private const val CONTROLS_HIDE_MS = 3_000L

private const val POSITION_TICK_MS = 33L

private const val END_SNAP_MS = 250L

private val ControlScrim = Color.Black.copy(alpha = 0.5f)

enum class GalleryVideoCentre { PLAY, PAUSE, WAITING }

@OptIn(UnstableApi::class)
@Stable
class GalleryVideoPlayback internal constructor(private val player: ExoPlayer) {
    var loadedPage by mutableIntStateOf(-1)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var isWaiting by mutableStateOf(false)
        private set
    var hasFirstFrame by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var videoAspect by mutableFloatStateOf(0f)
        private set
    var isScrubbing by mutableStateOf(false)
        private set

    private var heldForGesture = false
    private var bufferingSince: Long? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var resolving: Job? = null

    private var unresolved: VideoStream.OnDemand? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onRenderedFirstFrame() {
                hasFirstFrame = true
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoAspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val duration = player.duration
                if (duration > 0) durationMs = duration
                if (playbackState == Player.STATE_ENDED) {
                    isPlaying = false
                    positionMs = durationMs
                }
                bufferingSince = if (playbackState == Player.STATE_BUFFERING) bufferingSince ?: System.nanoTime() else null
                if (bufferingSince == null) isWaiting = false
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady && !heldForGesture && reason != Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                    isPlaying = false
                }
            }
        })
    }

    fun select(page: Int, uri: String?, durationHintMs: Long, autoplay: Boolean = true) {
        if (page == loadedPage && uri != null && player.mediaItemCount > 0) return
        empty()
        if (uri == null) {
            loadedPage = -1
            isPlaying = false
            return
        }
        loadedPage = page
        durationMs = durationHintMs
        load(uri, autoplay)
    }

    fun select(page: Int, stream: VideoStream?, durationHintMs: Long, autoplay: Boolean = true) {
        if (stream !is VideoStream.OnDemand) {
            select(page, stream?.knownUri, durationHintMs, autoplay)
            return
        }
        if (page == loadedPage && (player.mediaItemCount > 0 || resolving?.isActive == true)) return
        empty()
        loadedPage = page
        durationMs = durationHintMs
        resolveAndLoad(page, stream, autoplay)
    }

    private fun resolveAndLoad(page: Int, stream: VideoStream.OnDemand, autoplay: Boolean) {
        isPlaying = autoplay
        bufferingSince = System.nanoTime()
        unresolved = null
        resolving = scope.launch {
            val uri = runCatching { stream.resolve() }.getOrNull()
            if (loadedPage != page) return@launch
            if (uri == null) {
                unresolved = stream
                bufferingSince = null
                isWaiting = false
                isPlaying = false
                return@launch
            }
            load(uri, isPlaying)
        }
    }

    private fun empty() {
        resolving?.cancel()
        resolving = null
        unresolved = null
        player.stop()
        player.clearMediaItems()
        hasFirstFrame = false
        positionMs = 0
        videoAspect = 0f
        isWaiting = false
        bufferingSince = null
    }

    private fun load(uri: String, autoplay: Boolean) {
        isPlaying = autoplay
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        player.playWhenReady = autoplay
    }

    fun togglePlay() {
        val retry = unresolved
        if (retry != null && loadedPage >= 0) {
            resolveAndLoad(loadedPage, retry, autoplay = true)
            return
        }
        if (isPlaying) {
            isPlaying = false
            player.pause()
        } else {
            isPlaying = true
            if (player.playbackState == Player.STATE_ENDED || positionMs >= durationMs - END_SNAP_MS) player.seekTo(0)
            player.play()
        }
    }

    fun scrub(toMs: Long) {
        isScrubbing = true
        positionMs = toMs.coerceIn(0, durationMs)
        player.setSeekParameters(SeekParameters.CLOSEST_SYNC)
        player.seekTo(positionMs)
    }

    fun endScrub() {
        player.setSeekParameters(SeekParameters.EXACT)
        player.seekTo(positionMs)
        isScrubbing = false
        if (durationMs > 0 && positionMs >= durationMs - END_SNAP_MS) {
            isPlaying = false
            player.pause()
        }
    }

    fun holdForGesture() {
        if (heldForGesture) return
        heldForGesture = true
        player.pause()
    }

    fun resumeAfterGesture() {
        if (!heldForGesture) return
        heldForGesture = false
        if (isPlaying) player.play()
    }

    fun pauseForBackground() {
        isPlaying = false
        player.pause()
    }

    internal fun attach(view: TextureView) = player.setVideoTextureView(view)

    internal fun detach(view: TextureView) = player.clearVideoTextureView(view)

    internal fun tick() {
        if (!isScrubbing && loadedPage >= 0) {
            positionMs = player.currentPosition.coerceAtLeast(0)
            val duration = player.duration
            if (duration > 0) durationMs = duration
        }
        val since = bufferingSince
        isWaiting = since != null && (System.nanoTime() - since) / 1_000_000 >= SPINNER_DELAY_MS
    }

    internal fun release() {
        scope.cancel()
        player.release()
    }

    val centre: GalleryVideoCentre
        get() = when {
            isWaiting && isPlaying -> GalleryVideoCentre.WAITING
            isPlaying -> GalleryVideoCentre.PAUSE
            else -> GalleryVideoCentre.PLAY
        }
}

@Composable
fun rememberGalleryVideoPlayback(): GalleryVideoPlayback {
    val context = LocalContext.current
    val autoplay = rememberInlineVideoAutoplay()
    val playback = remember { GalleryVideoPlayback(context.videoPlayback().viewerPlayer()) }
    DisposableEffect(playback) {
        autoplay.viewerOpened()
        onDispose {
            playback.release()
            autoplay.viewerClosed()
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, playback) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) playback.pauseForBackground()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(playback) {
        while (isActive) {
            playback.tick()
            delay(POSITION_TICK_MS)
        }
    }
    return playback
}

@Composable
fun GalleryVideoLayer(playback: GalleryVideoPlayback, fallbackAspect: Float, modifier: Modifier = Modifier) {
    val aspect = playback.videoAspect.takeIf { it > 0f } ?: fallbackAspect.takeIf { it > 0f } ?: (16f / 9f)
    val alpha by animateFloatAsState(
        targetValue = if (playback.hasFirstFrame) 1f else 0f,
        animationSpec = BonchMotion.Effects,
        label = "gallery-video",
    )
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { TextureView(it).also(playback::attach) },
            onRelease = playback::detach,
            modifier = Modifier.fillMaxWidth().aspectRatio(aspect, matchHeightConstraintsFirst = aspect < 1f).alpha(alpha),
        )
    }
}

@Composable
fun GalleryVideoCentreButton(playback: GalleryVideoPlayback, modifier: Modifier = Modifier) {
    val centre = playback.centre
    val label = stringResource(if (centre == GalleryVideoCentre.PLAY) R.string.video_play else R.string.video_pause)
    Box(
        modifier = modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(ControlScrim)
            .clickable(onClickLabel = label) { playback.togglePlay() }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = centre,
            transitionSpec = {
                (fadeIn(BonchMotion.Effects) + scaleIn(BonchMotion.Effects, initialScale = 0.7f)) togetherWith
                    (fadeOut(BonchMotion.Effects) + scaleOut(BonchMotion.Effects, targetScale = 0.7f))
            },
            label = "gallery-video-centre",
        ) { state ->
            when (state) {
                GalleryVideoCentre.PLAY -> Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(40.dp))
                GalleryVideoCentre.PAUSE -> Icon(BonchIcons.Pause, null, tint = Color.White, modifier = Modifier.size(36.dp))
                GalleryVideoCentre.WAITING -> CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
            }
        }
    }
}

@Composable
fun GalleryVideoScrubber(playback: GalleryVideoPlayback, modifier: Modifier = Modifier) {
    val duration = playback.durationMs.coerceAtLeast(1)
    val position = playback.positionMs.coerceIn(0, duration)
    val elapsed = videoElapsedText(position, duration)
    val positionLabel = stringResource(R.string.video_position)
    val positionValue = stringResource(R.string.video_position_value, elapsed, videoTimeText(duration / 1000))
    val timeStyle = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium)

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(ControlScrim)
            .padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(onClick = playback::togglePlay) {
            Icon(
                imageVector = if (playback.isPlaying) BonchIcons.Pause else Icons.Default.PlayArrow,
                contentDescription = stringResource(if (playback.isPlaying) R.string.video_pause else R.string.video_play),
                tint = Color.White,
            )
        }
        Text(elapsed, style = timeStyle, color = Color.White)
        Slider(
            value = position.toFloat(),
            onValueChange = { playback.scrub(it.toLong()) },
            onValueChangeFinished = playback::endScrub,
            valueRange = 0f..duration.toFloat(),
            enabled = true,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.3f),
            ),
            modifier = Modifier
                .weight(1f)
                .semantics {
                    contentDescription = positionLabel
                    stateDescription = positionValue
                },
        )
        Text(videoRemainingText(position, duration), style = timeStyle, color = Color.White)
    }
}
