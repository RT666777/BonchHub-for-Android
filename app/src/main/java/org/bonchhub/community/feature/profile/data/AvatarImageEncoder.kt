package org.bonchhub.community.feature.profile.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.feature.profile.domain.ProfileLimits
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

class EncodedAvatar(
    val bytes: ByteArray,
    val fileName: String,
    val mimeType: String,
)

@Singleton
class AvatarImageEncoder @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val dispatcher: CoroutineDispatcher,
) {
    suspend fun encode(uri: Uri): EncodedAvatar = withContext(dispatcher) {
        val decoded = decodeBounded(uri)
        val square = decoded.centreSquare()
        try {
            EncodedAvatar(
                bytes = square.compressedUnder(ProfileLimits.MAX_AVATAR_BYTES),
                fileName = FILE_NAME,
                mimeType = MIME_TYPE,
            )
        } finally {
            square.recycle()
            if (square !== decoded) decoded.recycle()
        }
    }

    private fun decodeBounded(uri: Uri): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return try {
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                decoder.setTargetSampleSize(sampleSizeFor(minOf(info.size.width, info.size.height)))
            }
        } catch (error: Exception) {
            throw IOException("cannot read image $uri", error)
        }
    }

    private fun Bitmap.centreSquare(): Bitmap {
        if (width == height) return this
        val side = minOf(width, height)
        return Bitmap.createBitmap(this, (width - side) / 2, (height - side) / 2, side, side)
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

    private companion object {
        const val MIME_TYPE = "image/jpeg"

        const val FILE_NAME = "avatar.jpg"

        const val MAX_DIMENSION = 1_024

        const val INITIAL_QUALITY = 90
        const val QUALITY_STEP = 15
        const val MINIMUM_QUALITY = 40

        fun sampleSizeFor(shortestSide: Int): Int {
            var sample = 1
            while (shortestSide / sample > MAX_DIMENSION) sample *= 2
            return sample
        }
    }
}
