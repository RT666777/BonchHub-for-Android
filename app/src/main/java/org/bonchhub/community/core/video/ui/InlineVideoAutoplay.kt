package org.bonchhub.community.core.video.ui

import android.animation.ValueAnimator
import android.content.Context
import android.os.PowerManager
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.video.data.VideoPlayback
import org.bonchhub.community.core.video.data.videoPlayback
import org.bonchhub.community.core.video.domain.VideoStream
import org.bonchhub.community.core.video.domain.knownUri
import org.bonchhub.community.core.video.domain.resolveUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val START_FRACTION = 0.6f

private const val KEEP_FRACTION = 0.33f

private const val TAKEOVER_SHARE = 0.15f

private const val EVALUATE_MS = 300L

private const val GRACE_MS = 5_000L

private const val POSITION_TICK_MS = 250L

private const val RESOLVE_BACKOFF_MS = 30_000L

@OptIn(UnstableApi::class)
@Stable
class InlineVideoAutoplay internal constructor(private val context: Context, private val playback: VideoPlayback) {
    private class Tile(var stream: VideoStream, var fraction: Float = 0f, var distance: Float = Float.MAX_VALUE, var windowHeight: Float = 1f) {
        var uri: String? = stream.knownUri
        var resolving: Job? = null
        var refusedAt: Long? = null
    }

    private val tiles = HashMap<Any, Tile>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var player: ExoPlayer? = null
    private var playerKey: Any? = null
    private var evaluation: Job? = null
    private var release: Job? = null
    private var ticker: Job? = null
    private var appStarted = true
    private var windowFocused = true

    var activeKey by mutableStateOf<Any?>(null)
        private set

    var hasFirstFrame by mutableStateOf(false)
        private set

    var positionMs by mutableLongStateOf(0L)
        private set

    private var viewers by mutableIntStateOf(0)

    init {
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                appStarted = true
                schedule()
            }

            override fun onStop(owner: LifecycleOwner) {
                appStarted = false
                player?.pause()
            }
        })
    }

    internal fun register(key: Any, stream: VideoStream) {
        val tile = tiles.getOrPut(key) { Tile(stream) }
        if (tile.stream != stream) {
            tile.resolving?.cancel()
            tile.stream = stream
            tile.uri = stream.knownUri
            tile.resolving = null
            tile.refusedAt = null
            if (key == playerKey) playerKey = null
        }
        schedule()
    }

    internal fun unregister(key: Any) {
        tiles.remove(key)?.resolving?.cancel()
        schedule()
    }

    internal fun report(key: Any, fraction: Float, distance: Float, windowHeight: Float) {
        val tile = tiles[key] ?: return
        tile.fraction = fraction
        tile.distance = distance
        tile.windowHeight = windowHeight
        schedule()
    }

    internal fun windowFocusChanged(focused: Boolean) {
        if (windowFocused == focused) return
        windowFocused = focused
        if (focused) schedule() else player?.pause()
    }

    fun viewerOpened() {
        viewers++
        player?.pause()
    }

    fun viewerClosed() {
        viewers = (viewers - 1).coerceAtLeast(0)
        schedule()
    }

    internal fun attach(key: Any, view: TextureView) {
        if (key == activeKey) player?.setVideoTextureView(view)
    }

    internal fun detach(key: Any, view: TextureView) {
        if (key == playerKey) player?.clearVideoTextureView(view)
    }

    private fun schedule() {
        if (evaluation?.isActive == true) return
        evaluation = scope.launch {
            delay(EVALUATE_MS)
            evaluate()
        }
    }

    private fun allowed(): Boolean {
        val power = context.getSystemService(PowerManager::class.java)
        return viewers == 0 && appStarted && windowFocused &&
            ValueAnimator.areAnimatorsEnabled() && power?.isPowerSaveMode != true
    }

    private fun evaluate() {
        val current = activeKey?.let(tiles::get)
        val winner = if (!allowed()) {
            null
        } else {
            val keep = current?.takeIf { it.fraction >= KEEP_FRACTION }
            val challenger = tiles.entries
                .filter { it.value.fraction >= START_FRACTION }
                .minByOrNull { it.value.distance }
            when {
                keep == null -> challenger?.key
                challenger == null || challenger.key == activeKey -> activeKey
                keep.distance - challenger.value.distance > TAKEOVER_SHARE * keep.windowHeight -> challenger.key
                else -> activeKey
            }
        }
        play(winner)
    }

    private fun play(key: Any?) {
        if (key == null) {
            player?.pause()
            activeKey = null
            ticker?.cancel()
            scheduleRelease()
            return
        }
        release?.cancel()
        val tile = tiles[key] ?: return
        val uri = tile.uri
        if (uri == null) {
            if (activeKey != key) {
                player?.pause()
                activeKey = null
                ticker?.cancel()
            }
            resolve(key, tile)
            return
        }
        val player = player ?: playback.tilePlayer().also { created ->
            created.addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() {
                    hasFirstFrame = true
                }
            })
            player = created
        }
        if (key != activeKey) hasFirstFrame = false
        if (key != playerKey) {
            positionMs = 0
            player.clearVideoSurface()
            player.setMediaItem(MediaItem.fromUri(uri))
            player.prepare()
            playerKey = key
        }
        activeKey = key
        player.play()
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                positionMs = player.currentPosition
                delay(POSITION_TICK_MS)
            }
        }
    }

    private fun resolve(key: Any, tile: Tile) {
        if (tile.resolving?.isActive == true) return
        val refused = tile.refusedAt
        if (refused != null && System.currentTimeMillis() - refused < RESOLVE_BACKOFF_MS) return
        tile.resolving = scope.launch {
            val uri = runCatching { tile.stream.resolveUri() }.getOrNull()
            if (tiles[key] !== tile) return@launch
            if (uri == null) tile.refusedAt = System.currentTimeMillis() else tile.uri = uri
            schedule()
        }
    }

    private fun scheduleRelease() {
        release?.cancel()
        release = scope.launch {
            delay(GRACE_MS)
            player?.release()
            player = null
            playerKey = null
            hasFirstFrame = false
        }
    }

    companion object {
        @Volatile
        private var instance: InlineVideoAutoplay? = null

        fun get(context: Context): InlineVideoAutoplay = instance ?: synchronized(this) {
            instance ?: InlineVideoAutoplay(context.applicationContext, context.videoPlayback()).also { instance = it }
        }
    }
}

@Composable
fun rememberInlineVideoAutoplay(): InlineVideoAutoplay {
    val context = LocalContext.current
    return remember { InlineVideoAutoplay.get(context) }
}

@Composable
fun InlineVideoSurface(key: Any, uri: String, modifier: Modifier = Modifier) =
    InlineVideoSurface(key = key, stream = remember(uri) { VideoStream.Direct(uri) }, modifier = modifier)

@Composable
fun InlineVideoSurface(key: Any, stream: VideoStream, modifier: Modifier = Modifier) {
    val autoplay = rememberInlineVideoAutoplay()
    val focused = LocalWindowInfo.current.isWindowFocused

    DisposableEffect(key) {
        onDispose { autoplay.unregister(key) }
    }
    LaunchedEffect(key, stream) { autoplay.register(key, stream) }
    LaunchedEffect(focused) { autoplay.windowFocusChanged(focused) }

    val active = autoplay.activeKey == key
    val alpha by animateFloatAsState(
        targetValue = if (active && autoplay.hasFirstFrame) 1f else 0f,
        animationSpec = BonchMotion.Effects,
        label = "inline-video",
    )
    val window = LocalWindowInfo.current.containerSize

    androidx.compose.foundation.layout.Box(
        modifier = modifier.onGloballyPositioned { coordinates ->
            val bounds = coordinates.boundsInWindow()
            val area = coordinates.size.width.toFloat() * coordinates.size.height
            val visible = bounds.width * bounds.height
            val windowHeight = window.height.toFloat().coerceAtLeast(1f)
            autoplay.report(
                key = key,
                fraction = if (area > 0f) (visible / area).coerceIn(0f, 1f) else 0f,
                distance = abs(bounds.center.y - windowHeight / 2f),
                windowHeight = windowHeight,
            )
        },
    ) {
        if (active) {
            AndroidView(
                factory = { TextureView(it).also { view -> autoplay.attach(key, view) } },
                onRelease = { view -> autoplay.detach(key, view) },
                modifier = Modifier.fillMaxSize().alpha(alpha),
            )
        }
    }
}
