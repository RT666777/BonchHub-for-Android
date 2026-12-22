package org.bonchhub.community.feature.spotlight.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.scale
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import org.bonchhub.community.core.coroutines.DefaultDispatcher
import org.bonchhub.community.feature.spotlight.domain.SpotlightArtwork
import org.bonchhub.community.feature.spotlight.domain.SpotlightArtworkLoader
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class BitmapSpotlightArtwork(
    val photo: ImageBitmap,
    val backdrop: ImageBitmap,
) : SpotlightArtwork

@Singleton
class CoilSpotlightArtworkLoader @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val imageLoader: ImageLoader,
    @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
) : SpotlightArtworkLoader {
    override suspend fun load(url: String): SpotlightArtwork? = loadFrom(url)

    suspend fun loadFrom(data: Any): BitmapSpotlightArtwork? {
        val metrics = context.resources.displayMetrics
        val request = ImageRequest.Builder(context)
            .data(data)
            .size(min(metrics.widthPixels, metrics.heightPixels), max(metrics.widthPixels, metrics.heightPixels))
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .allowHardware(false)
            .build()
        val result = imageLoader.execute(request) as? SuccessResult ?: return null
        return withContext(dispatcher) {
            runCatching { artworkOf(result.image.toBitmap()) }.getOrNull()
        }
    }

    private fun artworkOf(photo: Bitmap): BitmapSpotlightArtwork {
        val backdrop = blurredBackdrop(photo)
        val drawn = photo.copy(Bitmap.Config.HARDWARE, false) ?: photo
        return BitmapSpotlightArtwork(photo = drawn.asImageBitmap(), backdrop = backdrop.asImageBitmap())
    }

    private fun blurredBackdrop(photo: Bitmap): Bitmap {
        var small = photo
        while (max(small.width, small.height) > BACKDROP_SIDE * 2) {
            small = small.scale(max(1, small.width / 2), max(1, small.height / 2))
        }
        val ratio = BACKDROP_SIDE.toFloat() / max(small.width, small.height)
        if (ratio < 1f) {
            small = small.scale(
                max(1, (small.width * ratio).roundToInt()),
                max(1, (small.height * ratio).roundToInt()),
            )
        }
        val width = small.width
        val height = small.height
        val pixels = IntArray(width * height)
        small.getPixels(pixels, 0, width, 0, 0, width, height)
        val blurred = blurBackdropPixels(pixels, width, height)
        return Bitmap.createBitmap(blurred, width, height, Bitmap.Config.ARGB_8888)
    }
}

private const val BACKDROP_SIDE = 96

private const val BLUR_RADIUS = 9
private const val BLUR_PASSES = 3

private const val SATURATION = 1.25f

internal fun blurBackdropPixels(pixels: IntArray, width: Int, height: Int): IntArray {
    require(pixels.size == width * height) { "pixels do not match $width×$height" }
    val channels = Array(3) { channel ->
        val shift = 16 - channel * 8
        FloatArray(pixels.size) { ((pixels[it] shr shift) and 0xFF).toFloat() }
    }
    val scratch = FloatArray(pixels.size)
    for (values in channels) {
        repeat(BLUR_PASSES) {
            boxBlur(values, scratch, count = height, length = width, stride = 1, lineStride = width)
            boxBlur(scratch, values, count = width, length = height, stride = width, lineStride = 1)
        }
    }
    val (red, green, blue) = channels
    return IntArray(pixels.size) { index ->
        val r = red[index]
        val g = green[index]
        val b = blue[index]
        val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
        (0xFF shl 24) or
            (saturated(r, luma) shl 16) or
            (saturated(g, luma) shl 8) or
            saturated(b, luma)
    }
}

private fun saturated(value: Float, luma: Float): Int =
    (luma + (value - luma) * SATURATION).roundToInt().coerceIn(0, 255)

private fun boxBlur(source: FloatArray, target: FloatArray, count: Int, length: Int, stride: Int, lineStride: Int) {
    val window = BLUR_RADIUS * 2 + 1
    for (line in 0 until count) {
        val start = line * lineStride
        fun sample(position: Int) = source[start + position.coerceIn(0, length - 1) * stride]
        var sum = 0f
        for (position in -BLUR_RADIUS..BLUR_RADIUS) sum += sample(position)
        for (position in 0 until length) {
            target[start + position * stride] = sum / window
            sum += sample(position + BLUR_RADIUS + 1) - sample(position - BLUR_RADIUS)
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class SpotlightArtworkModule {
    @Binds
    abstract fun bindSpotlightArtworkLoader(impl: CoilSpotlightArtworkLoader): SpotlightArtworkLoader
}
