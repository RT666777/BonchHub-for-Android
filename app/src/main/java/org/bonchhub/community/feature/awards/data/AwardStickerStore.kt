package org.bonchhub.community.feature.awards.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

class AwardStickerStore(private val directory: File) {
    fun read(id: String): ByteArray? {
        val file = fileFor(id) ?: return null
        return runCatching { file.readBytes() }.getOrNull()
    }

    fun save(id: String, bytes: ByteArray): Boolean {
        val file = fileFor(id) ?: return false
        if (bytes.size > MAX_BYTES || !matches(bytes, id)) return false
        return try {
            directory.mkdirs()
            val partial = File(directory, ".${file.name}.${System.nanoTime()}.part")
            partial.writeBytes(bytes)
            if (!partial.renameTo(file)) {
                partial.delete()
                return file.isFile
            }
            true
        } catch (_: IOException) {
            false
        }
    }

    fun remove(id: String) {
        fileFor(id)?.delete()
    }

    fun markUsed(id: String, nowMillis: Long = System.currentTimeMillis()) {
        fileFor(id)?.takeIf { it.isFile }?.setLastModified(nowMillis)
    }

    fun evict(nowMillis: Long = System.currentTimeMillis(), maxAge: Duration = MAX_AGE): Int {
        val files = directory.listFiles() ?: return 0
        return files.count { file ->
            if (!file.isFile) return@count false
            val age = nowMillis - file.lastModified()
            val isSticker = file.extension == EXTENSION && isValidId(file.nameWithoutExtension)
            val expired = if (isSticker) age > maxAge.inWholeMilliseconds else age > ABANDONED_AFTER.inWholeMilliseconds
            expired && file.delete()
        }
    }

    private fun fileFor(id: String): File? = if (isValidId(id)) File(directory, "$id.$EXTENSION") else null

    companion object {
        const val EXTENSION = "tgs"

        const val MAX_BYTES = 512 * 1024

        val MAX_AGE: Duration = 14.days
        private val ABANDONED_AFTER: Duration = 1.hours

        fun isValidId(id: String): Boolean =
            id.length == 64 && id.all { it in '0'..'9' || it in 'a'..'f' }

        fun matches(bytes: ByteArray, id: String): Boolean =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) } == id
    }
}

object TgsDecoder {
    const val MAX_JSON_BYTES = 4 * 1024 * 1024

    fun jsonBytes(tgs: ByteArray, maxBytes: Int = MAX_JSON_BYTES): ByteArray {
        val isGzip = tgs.size >= 2 && tgs[0] == 0x1f.toByte() && tgs[1] == 0x8b.toByte()
        if (!isGzip) {
            if (tgs.size > maxBytes) throw IOException("sticker JSON is larger than $maxBytes bytes")
            return tgs
        }
        return GZIPInputStream(ByteArrayInputStream(tgs)).use { it.readBounded(maxBytes) }
    }

    private fun InputStream.readBounded(maxBytes: Int): ByteArray {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        while (true) {
            val read = read(chunk)
            if (read < 0) break
            if (buffer.size() + read > maxBytes) throw IOException("sticker JSON is larger than $maxBytes bytes")
            buffer.write(chunk, 0, read)
        }
        return buffer.toByteArray()
    }
}
