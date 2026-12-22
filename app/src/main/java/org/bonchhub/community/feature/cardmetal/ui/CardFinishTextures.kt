package org.bonchhub.community.feature.cardmetal.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.graphics.createBitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.feature.cardmetal.domain.CardFinishMaskBaking
import org.bonchhub.community.feature.cardmetal.domain.CardFinishLayout
import org.bonchhub.community.feature.cardmetal.domain.CardStickerBaking
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.ceil

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class CardFinishTextures(
    val ink: Shader,
    val relief: Shader,
    val detail: Shader,
    val detail2: Shader,
    val field: Shader,
    val weights: Shader,
    val hasMask: Boolean,
    val stickers: CardStickerTextures? = null,
) {
    fun withStickers(stickers: CardStickerTextures?) =
        CardFinishTextures(ink, relief, detail, detail2, field, weights, hasMask, stickers)

    fun bind(shader: RuntimeShader) {
        shader.setInputShader("uInk", ink)
        shader.setInputShader("uRelief", relief)
        shader.setInputShader("uDetail", detail)
        shader.setInputShader("uDetail2", detail2)
        shader.setInputShader("uField", field)
        shader.setInputShader("uWeights", weights)
        shader.setInputShader("uSpectrum", Spectrum)
        shader.setInputShader("uStickerInk", stickers?.print ?: Empty)
        shader.setInputShader("uStickerRelief", stickers?.relief ?: Empty)
        shader.setInputShader("uStickerEdge", stickers?.edge ?: Empty)
        shader.setInputShader("uStickerMaterial", stickers?.material ?: Empty)
        shader.setInputShader("uStickerHolo", stickers?.holo ?: Empty)
    }

    companion object {
        private val Spectrum: Shader by lazy {
            val stops = intArrayOf(
                rgb(0.62, 0.42, 1.00),
                rgb(0.30, 0.58, 1.00),
                rgb(0.25, 0.92, 0.92),
                rgb(0.50, 0.96, 0.45),
                rgb(1.00, 0.84, 0.36),
                rgb(1.00, 0.50, 0.68),
            )
            val bitmap = Bitmap.createBitmap(stops, 6, 1, Bitmap.Config.ARGB_8888)
            BitmapShader(bitmap, Shader.TileMode.REPEAT, Shader.TileMode.CLAMP).apply {
                filterMode = BitmapShader.FILTER_MODE_LINEAR
                setLocalMatrix(Matrix().apply { setTranslate(-0.5f, 0f) })
            }
        }

        private val Empty: Shader by lazy {
            BitmapShader(createBitmap(1, 1), Shader.TileMode.DECAL, Shader.TileMode.DECAL)
        }

        private fun rgb(r: Double, g: Double, b: Double): Int =
            (0xFF shl 24) or ((r * 255).toInt() shl 16) or ((g * 255).toInt() shl 8) or (b * 255).toInt()

        fun of(baked: CardFinishMaskBaking.Baked, hasMask: Boolean): CardFinishTextures {
            val w = baked.width
            val h = baked.height
            val fw = baked.fieldWidth
            val fh = baked.fieldHeight
            return CardFinishTextures(
                ink = bitmap(baked.ink, w, h).shader(),
                relief = bitmap(baked.relief, w, h).shader(),
                detail = bitmap(baked.detail, w, h).shader(),
                detail2 = bitmap(baked.detail2, w, h).shader(),
                field = bitmap(baked.field, fw, fh).shader(CardFinishMaskBaking.FIELD_STEP.toFloat()),
                weights = bitmap(baked.weights, fw, fh).shader(CardFinishMaskBaking.FIELD_STEP.toFloat()),
                hasMask = hasMask,
            )
        }

        internal fun bitmap(pixels: IntArray, width: Int, height: Int): Bitmap {
            val soft = createBitmap(width, height)
            soft.setPixels(pixels, 0, width, 0, 0, width, height)
            return soft.hardware()
        }

        internal fun Bitmap.hardware(): Bitmap {
            val hard = copy(Bitmap.Config.HARDWARE, false) ?: return this
            recycle()
            return hard
        }

        internal fun Bitmap.shader(step: Float = 1f, left: Int = 0, top: Int = 0): Shader =
            BitmapShader(this, Shader.TileMode.DECAL, Shader.TileMode.DECAL).apply {
                filterMode = BitmapShader.FILTER_MODE_LINEAR
                if (step != 1f || left != 0 || top != 0) {
                    setLocalMatrix(
                        Matrix().apply {
                            setScale(step, step)
                            postTranslate(left.toFloat(), top.toFloat())
                        },
                    )
                }
            }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class CardStickerTextures(
    val print: Shader,
    val relief: Shader,
    val edge: Shader,
    val material: Shader?,
    val holo: Shader?,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    companion object {
        fun of(raster: CardStickerRaster, elements: FloatArray?, layout: CardFinishLayout, seed: Float): CardStickerTextures {
            val w = raster.width
            val h = raster.height
            val count = w * h
            val pixels = IntArray(count)
            raster.print.getPixels(pixels, 0, w, 0, 0, w, h)
            val coverage = FloatArray(count) { (pixels[it] ushr 24) / 255f }
            val window = elements?.takeIf { it.size == layout.widthPx * layout.heightPx }?.let { all ->
                FloatArray(count).also { cut ->
                    for (y in 0 until h) {
                        System.arraycopy(all, (y + raster.top) * layout.widthPx + raster.left, cut, y * w, w)
                    }
                }
            }
            val baked = CardStickerBaking.bake(coverage, window, w, h, layout.pixelsPerDp)
            val shares = if (raster.hasHologram) {
                CardStickerBaking.holoShares(raster.left, raster.top, w, h, layout.pixelsPerDp, seed)
            } else {
                null
            }
            with(CardFinishTextures) {
                return CardStickerTextures(
                    print = raster.print.hardware().shader(left = raster.left, top = raster.top),
                    relief = bitmap(baked.relief, w, h).shader(left = raster.left, top = raster.top),
                    edge = bitmap(baked.edge, w, h).shader(left = raster.left, top = raster.top),
                    material = raster.material?.hardware()?.shader(left = raster.left, top = raster.top),
                    holo = shares?.let {
                        bitmap(it.pixels, it.width, it.height)
                            .shader(CardStickerBaking.HOLO_STEP.toFloat(), raster.left, raster.top)
                    },
                    left = raster.left,
                    top = raster.top,
                    right = raster.left + w,
                    bottom = raster.top + h,
                )
            }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class CardFinishState {
    var current: CardFinishTextures? by mutableStateOf(null)
        private set
    var previous: CardFinishTextures? by mutableStateOf(null)
        private set
    val mix = Animatable(1f)

    var shown: List<CardSticker> by mutableStateOf(emptyList())
        private set

    val settle = Animatable(1f)
    var settleOrigin = Offset.Zero
        private set
    var settleReach = 0f
        private set

    var shownAt = 0L

    private var lastColor: IntArray? = null
    private var lastClasses: IntArray? = null

    private var metal: CardFinishTextures? = null
    private var elementHeight: FloatArray? = null
    private var layout: CardFinishLayout? = null
    private var cardWidth = 0f
    private var cardHeight = 0f
    private var stickerTextures: CardStickerTextures? = null
    private var bakedStickers: List<CardSticker> = emptyList()

    val hasMetal: Boolean get() = metal != null

    fun bakeMask(color: Bitmap, classes: Bitmap, layout: CardFinishLayout, seed: Float): Boolean {
        if (color.width != classes.width || color.height != classes.height) return false
        val colorPixels = color.pixels()
        val classPixels = classes.pixels()
        if (colorPixels.contentEquals(lastColor) && classPixels.contentEquals(lastClasses)) return false
        val halfColor = CardFinishMaskBaking.halve(colorPixels, color.width, color.height)
        val halfClasses = CardFinishMaskBaking.halve(classPixels, classes.width, classes.height)
        if (halfColor.size != layout.widthPx * layout.heightPx) return false
        lastColor = colorPixels
        lastClasses = classPixels
        val baked = CardFinishMaskBaking.bake(layout, seed, halfColor, halfClasses)
        metal = CardFinishTextures.of(baked, hasMask = true)
        elementHeight = baked.elementHeight
        this.layout = layout
        cardWidth = color.width / 2f
        cardHeight = color.height / 2f
        return true
    }

    fun isBakedFor(stickers: List<CardSticker>): Boolean = stickers == bakedStickers

    fun textures(stickers: List<CardSticker>, seed: Float, restick: Boolean): CardFinishTextures? {
        val metal = metal ?: return null
        val layout = layout ?: return null
        if (restick) {
            val margin = ceil(CardStickerBaking.MARGIN_DP * layout.pixelsPerDp).toInt()
            stickerTextures = rasterizeStickers(stickers, layout.widthPx, layout.heightPx, cardWidth, cardHeight, margin)
                ?.let { CardStickerTextures.of(it, elementHeight, layout, seed) }
            bakedStickers = stickers
        }
        return metal.withStickers(stickerTextures)
    }

    var awaitingRoll by mutableStateOf(false)
        private set

    suspend fun present(next: CardFinishTextures, stickers: List<CardSticker>, fade: Boolean, animated: Boolean) =
        coroutineScope {
            val settling = stickers.firstOrNull { it.settling }
            val layout = layout
            val rolls = settling != null && layout != null && shown.none { it.id == settling.id && it.settling }
            if (rolls && settling != null && layout != null) {
                val width = layout.widthPx / layout.pixelsPerDp
                val height = layout.heightPx / layout.pixelsPerDp
                settleOrigin = Offset(settling.x * width, settling.y * height)
                settleReach = settling.size * width * 0.72f + 12f
                awaitingRoll = true
            }
            shown = stickers
            if (fade) {
                if (mix.value >= 0.5f || previous == null) previous = current
            } else {
                previous = null
            }
            current = next
            launch(start = CoroutineStart.UNDISPATCHED) {
                if (fade) {
                    mix.snapTo(0f)
                    mix.animateTo(1f, BonchMotion.Effects)
                    previous = null
                } else {
                    mix.snapTo(1f)
                }
            }
            if (rolls) {
                launch(start = CoroutineStart.UNDISPATCHED) {
                    settle.snapTo(0f)
                    awaitingRoll = false
                    if (animated) settle.animateTo(1f, tween(SETTLE_MILLIS, easing = LinearEasing)) else settle.snapTo(1f)
                }
            }
        }

    private fun Bitmap.pixels(): IntArray {
        val readable = if (config == Bitmap.Config.HARDWARE) copy(Bitmap.Config.ARGB_8888, false) else this
        val out = IntArray(width * height)
        readable.getPixels(out, 0, width, 0, 0, width, height)
        if (readable !== this) readable.recycle()
        return out
    }

    private companion object {
        const val SETTLE_MILLIS = 350
    }
}
