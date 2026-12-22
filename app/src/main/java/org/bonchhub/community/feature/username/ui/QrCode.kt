package org.bonchhub.community.feature.username.ui

import androidx.compose.runtime.Immutable
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder

@Immutable
class QrMatrix(val size: Int, private val modules: BooleanArray) {
    operator fun get(x: Int, y: Int): Boolean = modules[y * size + x]

    val cutoutFraction: Float get() = CUTOUT_FRACTION

    fun isCutout(x: Int, y: Int): Boolean {
        val side = (size * CUTOUT_FRACTION).toInt()
        val from = (size - side) / 2
        return x >= from && x < from + side && y >= from && y < from + side
    }

    private companion object {
        const val CUTOUT_FRACTION = 0.23f
    }
}

fun qrMatrixOf(content: String): QrMatrix? {
    val encoded = runCatching {
        Encoder.encode(content, ErrorCorrectionLevel.H)
    }.getOrNull() ?: return null

    val matrix = encoded.matrix ?: return null
    val size = matrix.width
    val modules = BooleanArray(size * size)
    for (y in 0 until size) {
        for (x in 0 until size) {
            modules[y * size + x] = matrix[x, y].toInt() == 1
        }
    }
    return QrMatrix(size = size, modules = modules)
}
