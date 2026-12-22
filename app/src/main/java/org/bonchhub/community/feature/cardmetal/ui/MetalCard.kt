package org.bonchhub.community.feature.cardmetal.ui

import android.animation.ValueAnimator
import android.graphics.RuntimeShader
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import org.bonchhub.community.feature.cardmetal.data.CardLightSource
import org.bonchhub.community.feature.cardmetal.domain.CardFinishLayout
import org.bonchhub.community.feature.cardmetal.domain.CardFinishSeed
import org.bonchhub.community.feature.cardmetal.domain.CardTilt
import org.bonchhub.community.feature.cardmetal.domain.Vec3
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class CardFinishPass { Face, Color, Classes }

enum class CardFinishClass(val red: Float, val green: Float, val blue: Float) {
    Text(0.3f, 0.4f, 1f),
    Emblem(1f, 1f, 0f),
    Barcode(0.8f, 1f, 0f),
    Divider(0.6f, 0.5f, 0f),
}

@Immutable
data class CardFinishZones(
    val headerBottom: Float,
    val footerTop: Float,
    val photoX: Float,
    val photoY: Float,
    val photoWidth: Float,
    val photoHeight: Float,
    val photoCorner: Float,
    val corner: Float,
)

@EntryPoint
@InstallIn(SingletonComponent::class)
interface CardMetalEntryPoint {
    fun cardLightSource(): CardLightSource
}

@Composable
fun MetalCard(
    seed: Float,
    dark: Boolean,
    zones: (width: Dp, height: Dp) -> CardFinishZones,
    modifier: Modifier = Modifier,
    stickers: List<CardSticker> = emptyList(),
    mode: MetalCardMode = MetalCardMode.Profile,
    onStickersShown: ((List<CardSticker>) -> Unit)? = null,
    face: @Composable (CardFinishPass) -> Unit,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || LocalInspectionMode.current) {
        Box(modifier) {
            face(CardFinishPass.Face)
            CardStickersLayer(stickers, zones, Modifier.matchParentSize())
        }
        if (onStickersShown != null) LaunchedEffect(stickers) { onStickersShown(stickers) }
        return
    }
    MetalCardSurface(seed, dark, zones, modifier, stickers, mode, onStickersShown, face)
}

enum class MetalCardMode { Profile, Editor }

private const val MASK_DELAY_MILLIS = 250L

private const val OVERLAY_RESOLUTION = 0.5f

private const val MASK_SEEN_MILLIS = 100L

private data class Calm(val reduceMotion: Boolean, val lightStatic: Boolean)

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun MetalCardSurface(
    seed: Float,
    dark: Boolean,
    zones: (width: Dp, height: Dp) -> CardFinishZones,
    modifier: Modifier,
    stickers: List<CardSticker>,
    mode: MetalCardMode,
    onStickersShown: ((List<CardSticker>) -> Unit)?,
    face: @Composable (CardFinishPass) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lightSource = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, CardMetalEntryPoint::class.java)
            .cardLightSource()
    }
    val tilt = remember { CardTiltController() }
    val finish = remember { CardFinishState() }
    val mark = remember(seed) { CardFinishSeed.of(seed) }
    val colorLayer = rememberGraphicsLayer()
    val classesLayer = rememberGraphicsLayer()
    val dirty = remember { Channel<Unit>(Channel.CONFLATED) }
    val recorded = remember { MaskRecorded() }
    val wantedStickers by rememberUpdatedState(stickers)
    val stickersShown by rememberUpdatedState(onStickersShown)
    val instant = mode == MetalCardMode.Editor
    val finishShader = remember { RuntimeShader(CardFinishShader.SOURCE) }
    val previousShader = remember { RuntimeShader(CardFinishShader.SOURCE) }
    val edgeShader = remember { RuntimeShader(CardEdgeShader.SOURCE) }
    val paints = remember { MetalPaints() }

    var calm by remember { mutableStateOf(readCalm(context)) }
    LifecycleResumeEffect(lightSource) {
        val now = readCalm(context)
        calm = now
        val listens = !now.lightStatic
        if (listens) lightSource.addListener()
        onPauseOrDispose { if (listens) lightSource.removeListener() }
    }

    LaunchedEffect(tilt) { tilt.run { calm.reduceMotion } }

    LaunchedEffect(stickers) { dirty.trySend(Unit) }

    LaunchedEffect(finish, seed) {
        var first = true
        for (signal in dirty) {
            var metalChanged = false
            if (recorded.pending || !finish.hasMetal) {
                if (!first && recorded.pending) delay(MASK_DELAY_MILLIS)
                while (dirty.tryReceive().isSuccess) Unit
                first = false
                recorded.pending = false
                val colorImage = runCatching { colorLayer.toImageBitmap() }.getOrNull() ?: continue
                val classesImage = runCatching { classesLayer.toImageBitmap() }.getOrNull() ?: continue
                val pixelsPerDp = view.resources.displayMetrics.density
                val layout = finishLayout(
                    widthPx = (colorImage.width + 1) / 2,
                    heightPx = (colorImage.height + 1) / 2,
                    pixelsPerDp = pixelsPerDp * OVERLAY_RESOLUTION,
                    cardWidth = (colorImage.width / pixelsPerDp).dp,
                    cardHeight = (colorImage.height / pixelsPerDp).dp,
                    zones = zones,
                )
                metalChanged = withContext(Dispatchers.Default) {
                    finish.bakeMask(colorImage.asAndroidBitmap(), classesImage.asAndroidBitmap(), layout, seed)
                }
            }
            if (!finish.hasMetal) continue
            val wanted = wantedStickers
            val restick = (metalChanged && wanted.isNotEmpty()) || !finish.isBakedFor(wanted)
            if (!metalChanged && !restick) {
                stickersShown?.invoke(wanted)
                continue
            }
            val textures = withContext(Dispatchers.Default) { finish.textures(wanted, seed, restick) } ?: continue
            val seen = finish.shownAt != 0L && SystemClock.uptimeMillis() - finish.shownAt > MASK_SEEN_MILLIS
            val fade = seen && !calm.reduceMotion && !(instant && !metalChanged)
            launch(start = CoroutineStart.UNDISPATCHED) {
                finish.present(textures, wanted, fade = fade, animated = !calm.reduceMotion)
            }
            stickersShown?.invoke(wanted)
        }
    }

    val printed = if (instant && finish.current != null) {
        val shown = finish.shown
        stickers.filter { sticker -> shown.any(sticker::isSamePrint) }
    } else {
        stickers
    }

    Box(
        modifier
            .then(if (instant) Modifier else Modifier.pointerInput(tilt) { tilt.track(this) })
            .drawWithContent {
                val pose = tilt.pose
                if (pose == CardTilt.Pose.Rest) {
                    drawContent()
                    return@drawWithContent
                }
                val light = currentLight(lightSource, calm, view.display?.rotation ?: 0, pose)
                val homography = projection(pose, paints)
                if (pose.tiltAmount > 0.001) drawLiftShadow(pose, paints)
                if (pose.tiltAmount > 0.002) {
                    drawPlateEdge(edgeShader, paints, pose, homography, light, dark, zones(size.width.toDp(), size.height.toDp()))
                }
                drawIntoCanvas { canvas ->
                    canvas.save()
                    canvas.nativeCanvas.concat(paints.matrix)
                    drawContent()
                    canvas.restore()
                }
            },
    ) {
        val onRecorded = {
            recorded.pending = true
            dirty.trySend(Unit)
            Unit
        }
        MaskPass(colorLayer, onRecorded) { face(CardFinishPass.Color) }
        MaskPass(classesLayer, onRecorded) { face(CardFinishPass.Classes) }
        Box(Modifier.matchParentSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            face(CardFinishPass.Face)
            CardStickersLayer(printed, zones, Modifier.matchParentSize())
        }
        Spacer(
            Modifier
                .matchParentSize()
                .layout { measurable, constraints ->
                    val w = ((constraints.maxWidth + 1) / 2).coerceAtLeast(1)
                    val h = ((constraints.maxHeight + 1) / 2).coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(w, h))
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.placeWithLayer(0, 0) {
                            scaleX = constraints.maxWidth.toFloat() / w
                            scaleY = constraints.maxHeight.toFloat() / h
                            transformOrigin = TransformOrigin(0f, 0f)
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                    }
                }
                .drawBehind {
                    if (size.width < 1f || size.height < 1f) return@drawBehind
                    if (finish.shownAt == 0L) finish.shownAt = SystemClock.uptimeMillis()
                    val light = currentLight(lightSource, calm, view.display?.rotation ?: 0, tilt.pose)
                    val cardWidth = (size.width / OVERLAY_RESOLUTION).toDp()
                    val cardHeight = (size.height / OVERLAY_RESOLUTION).toDp()
                    drawFinish(
                        finishShader, previousShader, paints, finish, light, mark, dark,
                        zones(cardWidth, cardHeight), OVERLAY_RESOLUTION,
                    )
                },
        )
    }
}

private class MaskRecorded {
    var pending = false
}

private fun finishLayout(
    widthPx: Int,
    heightPx: Int,
    pixelsPerDp: Float,
    cardWidth: Dp,
    cardHeight: Dp,
    zones: (width: Dp, height: Dp) -> CardFinishZones,
): CardFinishLayout {
    val z = zones(cardWidth, cardHeight)
    return CardFinishLayout(
        widthPx = widthPx,
        heightPx = heightPx,
        pixelsPerDp = pixelsPerDp,
        headerBottom = z.headerBottom,
        footerTop = z.footerTop,
        photoX = z.photoX,
        photoY = z.photoY,
        photoWidth = z.photoWidth,
        photoHeight = z.photoHeight,
        photoCorner = z.photoCorner,
        corner = z.corner,
    )
}

@Composable
private fun BoxScope.MaskPass(layer: GraphicsLayer, onRecorded: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .matchParentSize()
            .clearAndSetSemantics { }
            .graphicsLayer()
            .drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                onRecorded()
            },
    ) {
        content()
    }
}

private fun readCalm(context: android.content.Context): Calm {
    val reduceMotion = !ValueAnimator.areAnimatorsEnabled()
    val powerSave = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
    return Calm(reduceMotion = reduceMotion, lightStatic = reduceMotion || powerSave)
}

private fun currentLight(source: CardLightSource, calm: Calm, displayRotation: Int, pose: CardTilt.Pose): CardTilt.Light {
    if (calm.lightStatic) return CardTilt.Light.Rest
    val device = CardTilt.toScreenAxes(source.rotation.value, displayRotation)
    if (device == Vec3.Zero && pose == CardTilt.Pose.Rest) return CardTilt.Light.Rest
    return CardTilt.light(CardTilt.combine(device, pose.tiltX, pose.tiltY))
}
