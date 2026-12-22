package org.bonchhub.community.feature.cardmetal.ui

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.graphics.createBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import org.bonchhub.community.feature.cardmetal.domain.CardFinishSeed
import org.bonchhub.community.feature.cardmetal.domain.CardProjection
import org.bonchhub.community.feature.cardmetal.domain.CardTilt
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

internal class MetalPaints {
    val matrix = Matrix()
    val finish = Paint()
    val previousFinish = Paint()
    val edge = Paint()
    val shadow = Paint(Paint.FILTER_BITMAP_FLAG)
    var shadowBitmap: Bitmap? = null
    var shadowKey = 0L
    val ring = Path().apply { fillType = Path.FillType.EVEN_ODD }
    val points = FloatArray(RING_POINTS * 2)
    val lamps = FloatArray(CardTilt.LAMP_COUNT * 3)
    val gratings = FloatArray(6)
    val holoGratings = FloatArray(6)
    var boundCurrent: Any? = null
    var boundPrevious: Any? = null
    val lampShape = FloatArray(CardTilt.LAMP_COUNT * 2).also { shape ->
        CardTilt.Room.forEachIndexed { i, lamp ->
            shape[i * 2] = (lamp.size * PI / 180).toFloat()
            shape[i * 2 + 1] = lamp.power.toFloat()
        }
    }
}

private const val ARC_STEPS = 8
private const val RING_POINTS = 4 * (ARC_STEPS + 1)

private const val CARD_CORNER_DP = 18f

private const val RING_INSIDE_DP = 1f
private const val RING_OUTSIDE_DP = 4.5f

internal fun DrawScope.drawLiftShadow(pose: CardTilt.Pose, paints: MetalPaints) {
    val radius = CardTilt.PRESS_SHADOW_RADIUS.dp.toPx()
    val pad = radius * 2
    val width = size.width.roundToInt()
    val height = size.height.roundToInt()
    val key = (width.toLong() shl 32) or height.toLong()
    val bitmap = paints.shadowBitmap?.takeIf { paints.shadowKey == key } ?: run {
        val soft = createBitmap(width + (pad * 2).roundToInt(), height + (pad * 2).roundToInt(), Bitmap.Config.ALPHA_8)
        val corner = CARD_CORNER_DP.dp.toPx()
        val blur = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
            color = android.graphics.Color.BLACK
        }
        Canvas(soft).drawRoundRect(pad, pad, pad + width, pad + height, corner, corner, blur)
        val hard = soft.copy(Bitmap.Config.HARDWARE, false) ?: soft
        if (hard !== soft) soft.recycle()
        paints.shadowBitmap = hard
        paints.shadowKey = key
        hard
    }
    paints.shadow.color = android.graphics.Color.BLACK
    paints.shadow.alpha = (pose.shadowOpacity * 255).roundToInt()
    val dx = pose.shadowOffsetX.dp.toPx()
    val dy = pose.shadowOffsetY.dp.toPx()
    drawIntoCanvas { it.nativeCanvas.drawBitmap(bitmap, dx - pad, dy - pad, paints.shadow) }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun DrawScope.drawPlateEdge(
    shader: RuntimeShader,
    paints: MetalPaints,
    pose: CardTilt.Pose,
    homography: FloatArray,
    light: CardTilt.Light,
    dark: Boolean,
    zones: CardFinishZones,
) {
    val scale = density
    shader.setFloatUniform("uScale", scale)
    shader.setFloatUniform("uAnchor", size.width / 2 / scale, size.height / 2 / scale)
    shader.setFloatUniform("uCard", size.width / scale, size.height / scale)
    shader.setFloatUniform("uCorner", zones.corner)
    shader.setFloatUniform("uThickness", CardTilt.THICKNESS.toFloat())
    shader.setFloatUniform("uPerspective", CardTilt.PERSPECTIVE_DISTANCE.toFloat())
    shader.setFloatUniform("uDark", if (dark) 1f else 0f)
    shader.setFloatUniform("uHeaderBottom", zones.headerBottom)
    shader.setFloatUniform("uFooterTop", zones.footerTop)
    val frame = CardProjection.edgeFrame(pose, light.directionX * 0.55, light.directionY * 0.55, 0.75)
    val r = frame.rows
    shader.setFloatUniform("uRowX", r[0].toFloat(), r[1].toFloat(), r[2].toFloat())
    shader.setFloatUniform("uRowY", r[3].toFloat(), r[4].toFloat(), r[5].toFloat())
    shader.setFloatUniform("uRowZ", r[6].toFloat(), r[7].toFloat(), r[8].toFloat())
    shader.setFloatUniform("uOrigin", frame.origin.x.toFloat(), frame.origin.y.toFloat(), frame.origin.z.toFloat())
    shader.setFloatUniform("uLight", frame.light.x.toFloat(), frame.light.y.toFloat(), frame.light.z.toFloat())
    shader.setFloatUniform("uAlpha", 1f)
    paints.edge.shader = shader

    val ring = paints.ring
    ring.rewind()
    addProjectedOutline(ring, paints.points, homography, RING_OUTSIDE_DP.dp.toPx(), zones.corner.dp.toPx())
    addProjectedOutline(ring, paints.points, homography, -RING_INSIDE_DP.dp.toPx(), zones.corner.dp.toPx())
    drawIntoCanvas { it.nativeCanvas.drawPath(ring, paints.edge) }
}

private fun DrawScope.addProjectedOutline(path: Path, points: FloatArray, m: FloatArray, outset: Float, corner: Float) {
    val radius = (corner + outset).coerceAtLeast(0f)
    val left = -outset + radius
    val top = -outset + radius
    val right = size.width + outset - radius
    val bottom = size.height + outset - radius
    val centres = arrayOf(floatArrayOf(right, bottom), floatArrayOf(left, bottom), floatArrayOf(left, top), floatArrayOf(right, top))
    var n = 0
    for (c in 0 until 4) {
        for (s in 0..ARC_STEPS) {
            val a = (c * 90.0 + s * 90.0 / ARC_STEPS) * PI / 180
            val x = centres[c][0] + radius * cos(a).toFloat()
            val y = centres[c][1] + radius * sin(a).toFloat()
            val w = m[6] * x + m[7] * y + m[8]
            points[n++] = (m[0] * x + m[1] * y + m[2]) / w
            points[n++] = (m[3] * x + m[4] * y + m[5]) / w
        }
    }
    path.moveTo(points[0], points[1])
    for (i in 1 until RING_POINTS) path.lineTo(points[i * 2], points[i * 2 + 1])
    path.close()
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun DrawScope.drawFinish(
    shader: RuntimeShader,
    previousShader: RuntimeShader,
    paints: MetalPaints,
    state: CardFinishState,
    light: CardTilt.Light,
    seed: CardFinishSeed,
    dark: Boolean,
    zones: CardFinishZones,
    resolution: Float,
) {
    val current = state.current ?: return
    val previous = state.previous
    val mix = state.mix.value
    shader.setFinishUniforms(this, paints, light, seed, dark, zones, current, state, resolution)
    if (paints.boundCurrent !== current) {
        current.bind(shader)
        paints.boundCurrent = current
    }
    paints.finish.shader = shader
    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        if (previous != null && mix < 1f) {
            previousShader.setFinishUniforms(this, paints, light, seed, dark, zones, previous, state, resolution)
            if (paints.boundPrevious !== previous) {
                previous.bind(previousShader)
                paints.boundPrevious = previous
            }
            paints.previousFinish.shader = previousShader
            paints.previousFinish.alpha = ((1f - mix) * 255).roundToInt()
            native.drawRect(0f, 0f, size.width, size.height, paints.previousFinish)
        }
        paints.finish.alpha = (mix * 255).roundToInt().coerceIn(0, 255)
        native.drawRect(0f, 0f, size.width, size.height, paints.finish)
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun RuntimeShader.setFinishUniforms(
    scope: DrawScope,
    paints: MetalPaints,
    light: CardTilt.Light,
    seed: CardFinishSeed,
    dark: Boolean,
    zones: CardFinishZones,
    textures: CardFinishTextures,
    state: CardFinishState,
    resolution: Float,
) {
    val scale = scope.density * resolution
    val width = scope.size.width / scale
    val height = scope.size.height / scale
    setFloatUniform("uSize", width, height)
    setFloatUniform("uScale", scale)
    setFloatUniform("uTexScale", 1f)
    setFloatUniform("uDark", if (dark) 1f else 0f)
    setFloatUniform("uHeader", zones.headerBottom)
    setFloatUniform("uFooter", height - zones.footerTop)
    setFloatUniform("uCorner", zones.corner)
    setFloatUniform("uPhoto", zones.photoX, zones.photoY, zones.photoWidth, zones.photoHeight)
    setFloatUniform("uPhotoR", zones.photoCorner)
    setFloatUniform("uHasMask", if (textures.hasMask) 1f else 0f)
    setFloatUniform("uEye", light.eye.x.toFloat(), light.eye.y.toFloat(), light.eye.z.toFloat())
    setFloatUniform("uUp", light.up.x.toFloat(), light.up.y.toFloat(), light.up.z.toFloat())
    setFloatUniform("uDir", light.directionX.toFloat(), light.directionY.toFloat())
    setFloatUniform("uVivid", light.vivid.toFloat())
    setFloatUniform("uSeedShift", seed.shiftX, seed.shiftY)
    for (k in 0 until 3) {
        val theta = 0.35 + seed.turn + k * 1.0472
        paints.gratings[k * 2] = cos(theta).toFloat()
        paints.gratings[k * 2 + 1] = sin(theta).toFloat()
    }
    setFloatUniform("uGrating", paints.gratings)
    val stickers = textures.stickers
    if (stickers == null) {
        setFloatUniform("uStickerBox", 0f, 0f, 0f, 0f)
        setFloatUniform("uStickerFlags", 0f, 0f)
    } else {
        setFloatUniform(
            "uStickerBox",
            stickers.left.toFloat(), stickers.top.toFloat(), stickers.right.toFloat(), stickers.bottom.toFloat(),
        )
        setFloatUniform("uStickerFlags", if (stickers.material != null) 1f else 0f, if (stickers.holo != null) 1f else 0f)
        for (k in 0 until 3) {
            val theta = 0.35 + seed.turn + 0.52 + k * 1.0472
            paints.holoGratings[k * 2] = cos(theta).toFloat()
            paints.holoGratings[k * 2 + 1] = sin(theta).toFloat()
        }
    }
    setFloatUniform("uHoloGrating", paints.holoGratings)
    val t = if (state.awaitingRoll) 0f else state.settle.value
    if (t >= 1f) {
        setFloatUniform("uSettle", 0f, 0f, 1e6f, 1f)
    } else {
        setFloatUniform(
            "uSettle",
            state.settleOrigin.x, state.settleOrigin.y,
            state.settleReach * (1f - (1f - t).pow(2.2f)),
            t * t * (3f - 2f * t),
        )
    }
    setFloatUniform("uSeedHue", seed.hue)
    light.lamps.forEachIndexed { i, lamp ->
        paints.lamps[i * 3] = lamp.x.toFloat()
        paints.lamps[i * 3 + 1] = lamp.y.toFloat()
        paints.lamps[i * 3 + 2] = lamp.z.toFloat()
    }
    setFloatUniform("uLampDir", paints.lamps)
    setFloatUniform("uLamp", paints.lampShape)
}

internal fun DrawScope.projection(pose: CardTilt.Pose, paints: MetalPaints): FloatArray {
    val values = CardProjection.homography(pose, size.width.toDouble(), size.height.toDouble(), density.toDouble())
    paints.matrix.setValues(values)
    return values
}
