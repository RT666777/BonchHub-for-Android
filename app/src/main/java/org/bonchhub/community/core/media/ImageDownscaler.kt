package org.bonchhub.community.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import org.bonchhub.community.core.coroutines.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ImageDownscaler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val dispatcher: CoroutineDispatcher,
) {
    suspend fun jpegBytes(uri: Uri, maxDimension: Int, maxBytes: Int): ByteArray =
        withContext(dispatcher) {
            val bitmap = decodeBounded(uri, maxDimension)
            try {
                bitmap.compressedUnder(maxBytes)
            } finally {
                bitmap.recycle()
            }
        }

    suspend fun fittedJpeg(uri: Uri, maxDimension: Int, quality: Int, maxBytes: Int): FittedJpeg =
        withContext(dispatcher) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            val bitmap = try {
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                    val width = info.size.width
                    val height = info.size.height
                    val longest = maxOf(width, height)
                    if (longest > maxDimension) {
                        val scale = maxDimension.toDouble() / longest
                        decoder.setTargetSize(
                            (width * scale).toInt().coerceAtLeast(1),
                            (height * scale).toInt().coerceAtLeast(1),
                        )
                    }
                }
            } catch (error: Exception) {
                throw IOException("cannot read image $uri", error)
            }
            try {
                var level = quality
                var bytes = bitmap.compressToJpeg(level)
                while (bytes.size > maxBytes && level > MINIMUM_QUALITY) {
                    level -= QUALITY_STEP
                    bytes = bitmap.compressToJpeg(level)
                }
                FittedJpeg(bytes, bitmap.width, bitmap.height)
            } finally {
                bitmap.recycle()
            }
        }

    suspend fun squareJpeg(uri: Uri, side: Int, maxBytes: Int): ByteArray =
        withContext(dispatcher) {
            val decoded = decodeBounded(uri, side * 2)
            val square = minOf(decoded.width, decoded.height)
            val cropped = Bitmap.createBitmap(
                decoded,
                (decoded.width - square) / 2,
                (decoded.height - square) / 2,
                square,
                square,
            )
            val target = minOf(square, side)
            val scaled = if (target == square) cropped else Bitmap.createScaledBitmap(cropped, target, target, true)
            try {
                scaled.compressedUnder(maxBytes)
            } finally {
                listOf(decoded, cropped, scaled).distinct().forEach(Bitmap::recycle)
            }
        }

    suspend fun croppedJpeg(uri: Uri, aspect: Float, verticalBias: Float, maxDimension: Int, maxBytes: Int): ByteArray =
        withContext(dispatcher) {
            val decoded = decodeBounded(uri, maxDimension * 2)
            var width = decoded.width
            var height = decoded.height
            var x = 0
            var y = 0
            if (width.toFloat() / height > aspect) {
                width = (height * aspect).toInt().coerceAtLeast(1)
                x = (decoded.width - width) / 2
            } else {
                height = (width / aspect).toInt().coerceAtLeast(1)
                y = ((decoded.height - height) * verticalBias).toInt()
            }
            val cropped = Bitmap.createBitmap(decoded, x, y, width, height)
            val scale = minOf(1f, maxDimension.toFloat() / maxOf(width, height))
            val scaled = if (scale >= 1f) {
                cropped
            } else {
                Bitmap.createScaledBitmap(cropped, (width * scale).toInt(), (height * scale).toInt(), true)
            }
            try {
                scaled.compressedUnder(maxBytes)
            } finally {
                listOf(decoded, cropped, scaled).distinct().forEach(Bitmap::recycle)
            }
        }

    private fun decodeBounded(uri: Uri, maxDimension: Int): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return try {
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                val longestSide = maxOf(info.size.width, info.size.height)
                decoder.setTargetSampleSize(sampleSizeFor(longestSide, maxDimension))
            }
        } catch (error: Exception) {
            throw IOException("cannot read image $uri", error)
        }
    }

    private fun Bitmap.compressedUnder(limitBytes: Int): ByteArray {
        var quality = INITIAL_QUALITY
        while (true) {
            val bytes = compressToJpeg(quality)
            if (bytes.size <= limitBytes || quality <= MINIMUM_QUALITY) return bytes
            quality -= QUALITY_STEP
        }
    }

    private fun Bitmap.compressToJpeg(quality: Int): ByteArray =
        ByteArrayOutputStream().use { stream ->
            compress(Bitmap.CompressFormat.JPEG, quality, stream)
            stream.toByteArray()
        }

    companion object {
        const val MIME_TYPE = "image/jpeg"

        private const val INITIAL_QUALITY = 85
        private const val QUALITY_STEP = 15

        private const val MINIMUM_QUALITY = 40

        private fun sampleSizeFor(longestSide: Int, maxDimension: Int): Int {
            var sample = 1
            while (longestSide / sample > maxDimension) sample *= 2
            return sample
        }
    }
}

class FittedJpeg(val bytes: ByteArray, val width: Int, val height: Int)
