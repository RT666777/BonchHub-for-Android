package org.bonchhub.community.feature.cardmetal.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import org.bonchhub.community.feature.cardmetal.domain.CardStickerOutline
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@Immutable
class CardStickerPaper(
    internal val levels: List<Bitmap>,
    val outline: CardStickerOutline,
) {
    val image: ImageBitmap = levels.first().asImageBitmap()

    internal fun level(side: Float): Bitmap = levels.lastOrNull { it.width >= side } ?: levels.first()

    val byteCount: Int get() = levels.sumOf { it.allocationByteCount }

    companion object {
        fun of(pixels: IntArray, side: Int, outline: CardStickerOutline, smallest: Int = 128): CardStickerPaper {
            val full = createBitmap(side, side).apply {
                setPixels(pixels, 0, side, 0, 0, side, side)
                setHasMipMap(true)
            }
            val levels = ArrayList<Bitmap>()
            levels += full
            while (levels.last().width / 2 >= smallest) {
                val half = levels.last().width / 2
                levels += levels.last().scale(half, half)
            }
            return CardStickerPaper(levels, outline)
        }
    }
}

enum class CardStickerMaterial(internal val gloss: Float, internal val hologram: Float) {
    Paper(0f, 0f),

    Vinyl(1f, 0f),

    Hologram(0.6f, 1f),
}

@Immutable
data class CardSticker(
    val id: Int,
    val x: Float,
    val y: Float,
    val size: Float,
    val rotation: Float,
    val paper: CardStickerPaper,
    val material: CardStickerMaterial = CardStickerMaterial.Paper,
    val settling: Boolean = false,
) {
    internal fun isSamePrint(other: CardSticker): Boolean =
        id == other.id && x == other.x && y == other.y && size == other.size &&
            rotation == other.rotation && paper === other.paper
}

@Composable
internal fun CardStickersLayer(
    stickers: List<CardSticker>,
    zones: (width: Dp, height: Dp) -> CardFinishZones,
    modifier: Modifier = Modifier,
) {
    if (stickers.isEmpty()) return
    val outline = remember { Path() }
    Spacer(
        modifier.drawBehind {
            val corner = zones(size.width.toDp(), size.height.toDp()).corner.dp.toPx()
            outline.rewind()
            outline.addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(corner)))
            clipPath(outline) { stickers.forEach { drawSticker(it) } }
        },
    )
}

private fun DrawScope.drawSticker(sticker: CardSticker) {
    val image = sticker.paper.image
    val factor = sticker.size * size.width / image.width
    withTransform({
        translate(sticker.x * size.width, sticker.y * size.height)
        rotate((sticker.rotation * 180 / PI).toFloat(), Offset.Zero)
        scale(factor, factor, Offset.Zero)
        translate(-image.width / 2f, -image.height / 2f)
    }) {
        drawImage(image, filterQuality = FilterQuality.Medium)
    }
}

internal class CardStickerRaster(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
    val print: Bitmap,
    val material: Bitmap?,
    val hasHologram: Boolean,
)

internal fun rasterizeStickers(
    stickers: List<CardSticker>,
    layerWidth: Int,
    layerHeight: Int,
    cardWidth: Float,
    cardHeight: Float,
    margin: Int,
): CardStickerRaster? {
    if (stickers.isEmpty()) return null
    var minX = Float.MAX_VALUE
    var minY = Float.MAX_VALUE
    var maxX = -Float.MAX_VALUE
    var maxY = -Float.MAX_VALUE
    for (sticker in stickers) {
        val half = sticker.size * cardWidth / 2
        val reach = half * (abs(cos(sticker.rotation)) + abs(sin(sticker.rotation)))
        minX = min(minX, sticker.x * cardWidth - reach)
        maxX = max(maxX, sticker.x * cardWidth + reach)
        minY = min(minY, sticker.y * cardHeight - reach)
        maxY = max(maxY, sticker.y * cardHeight + reach)
    }
    val left = (floor(minX).toInt() - margin).coerceAtLeast(0)
    val top = (floor(minY).toInt() - margin).coerceAtLeast(0)
    val right = (ceil(maxX).toInt() + margin).coerceAtMost(layerWidth)
    val bottom = (ceil(maxY).toInt() + margin).coerceAtMost(layerHeight)
    if (right <= left || bottom <= top) return null

    val needsMaterial = stickers.any { it.material != CardStickerMaterial.Paper || it.settling }
    val print = createBitmap(right - left, bottom - top)
    val material = if (needsMaterial) createBitmap(right - left, bottom - top) else null
    val printCanvas = Canvas(print)
    val materialCanvas = material?.let(::Canvas)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    val tinted = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    val matrix = Matrix()
    for (sticker in stickers) {
        val side = sticker.size * cardWidth
        val level = sticker.paper.level(side)
        matrix.reset()
        matrix.postTranslate(-level.width / 2f, -level.height / 2f)
        matrix.postScale(side / level.width, side / level.height)
        matrix.postRotate((sticker.rotation * 180 / PI).toFloat())
        matrix.postTranslate(sticker.x * cardWidth - left, sticker.y * cardHeight - top)
        printCanvas.drawBitmap(level, matrix, paint)
        if (materialCanvas != null) {
            val color = android.graphics.Color.argb(
                255,
                (sticker.material.gloss * 255).roundToInt(),
                (sticker.material.hologram * 255).roundToInt(),
                if (sticker.settling) 255 else 0,
            )
            tinted.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
            materialCanvas.drawBitmap(level, matrix, tinted)
        }
    }
    return CardStickerRaster(
        left = left,
        top = top,
        width = right - left,
        height = bottom - top,
        print = print,
        material = material,
        hasHologram = stickers.any { it.material == CardStickerMaterial.Hologram },
    )
}
