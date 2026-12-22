package org.bonchhub.community.feature.groupboard.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.media.ImageDownscaler
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.feature.groupboard.domain.GroupAttachment
import org.bonchhub.community.feature.groupboard.domain.GroupBoardLimits
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GroupAttachmentFiles @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:SessionClient private val client: OkHttpClient,
    private val downscaler: ImageDownscaler,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) {
    sealed interface Prepared {
        data class Ready(val bytes: ByteArray, val fileName: String, val mimeType: String) : Prepared
        data object TooBig : Prepared
        data object Unreadable : Prepared
    }

    suspend fun preparePhoto(uri: Uri): Prepared = try {
        Prepared.Ready(
            bytes = downscaler.jpegBytes(uri, maxDimension = PHOTO_MAX_DIMENSION, maxBytes = PHOTO_MAX_BYTES),
            fileName = PHOTO_FILE_NAME,
            mimeType = JPEG,
        )
    } catch (_: Exception) {
        Prepared.Unreadable
    }

    suspend fun prepareFile(uri: Uri): Prepared = withContext(io) {
        val resolver = context.contentResolver
        var name: String? = null
        var declared: Long? = null
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    name = cursor.getString(0)
                    declared = if (cursor.isNull(1)) null else cursor.getLong(1)
                }
            }
        }
        if ((declared ?: 0L) > GroupBoardLimits.MAX_FILE_BYTES) return@withContext Prepared.TooBig
        val bytes = try {
            resolver.openInputStream(uri)?.use { input ->
                val buffer = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(CHUNK)
                var total = 0L
                while (true) {
                    val read = input.read(chunk)
                    if (read < 0) break
                    total += read
                    if (total > GroupBoardLimits.MAX_FILE_BYTES) return@withContext Prepared.TooBig
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } ?: return@withContext Prepared.Unreadable
        val fileName = name?.takeIf(String::isNotBlank) ?: DEFAULT_FILE_NAME
        val mimeType = resolver.getType(uri)
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(fileName.substringAfterLast('.', "").lowercase())
            ?: GENERIC
        Prepared.Ready(bytes, fileName, mimeType)
    }

    suspend fun fetch(attachment: GroupAttachment): Pair<Uri, String> = withContext(io) {
        if (BuildConfig.USE_MOCK_DATA || attachment.url.isBlank()) throw DemoFileException()
        val folder = File(File(context.cacheDir, CACHE_FOLDER), attachment.id.toString())
        val target = File(folder, safeName(attachment.fileName))
        if (!target.isFile || target.length() == 0L) {
            if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Cannot create $folder")
            val partial = File(folder, "${target.name}.part")
            try {
                client.newCall(Request.Builder().url(attachment.url).get().build()).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                    val body = response.body
                    partial.outputStream().use { output -> body.byteStream().use { it.copyTo(output) } }
                }
                if (!partial.renameTo(target)) throw IOException("Cannot move ${partial.name} into place")
            } finally {
                partial.delete()
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", target)
        val mime = attachment.mimeType
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(target.extension.lowercase())
            ?: GENERIC
        uri to mime
    }

    private fun safeName(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), "_").trim().trimStart('.').ifEmpty { DEFAULT_FILE_NAME }

    class DemoFileException : IOException("Demo attachments have no file")

    private companion object {
        const val CACHE_FOLDER = "group_board_files"
        const val PHOTO_MAX_DIMENSION = 2048
        const val PHOTO_MAX_BYTES = 6 * 1024 * 1024
        const val PHOTO_FILE_NAME = "Фото.jpg"
        const val JPEG = "image/jpeg"
        const val GENERIC = "application/octet-stream"
        const val DEFAULT_FILE_NAME = "Файл"
        const val CHUNK = 64 * 1024
    }
}
