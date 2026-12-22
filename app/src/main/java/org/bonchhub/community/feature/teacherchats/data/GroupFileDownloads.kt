package org.bonchhub.community.feature.teacherchats.data

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.feature.teacherchats.domain.GroupFileItem
import org.bonchhub.community.feature.teacherchats.domain.extensionOf
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class GroupFileClient

sealed interface GroupFileDownload {
    data class Saved(val uri: Uri, val mimeType: String, val fileName: String) : GroupFileDownload

    data class NeedsBrowser(val url: String) : GroupFileDownload
}

fun interface GroupFileDownloader {
    suspend fun fetch(file: GroupFileItem): GroupFileDownload
}

@Singleton
class GroupFileCache @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val root: File get() = File(context.cacheDir, CACHE_FOLDER)

    fun cached(file: GroupFileItem): GroupFileDownload.Saved? =
        target(file).takeIf { it.isFile && it.length() > 0 }?.let(::saved)

    suspend fun write(file: GroupFileItem, copy: suspend (OutputStream) -> Unit): GroupFileDownload.Saved {
        val target = target(file)
        val folder = target.parentFile ?: throw IOException("No folder for ${target.name}")
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Cannot create $folder")

        val partial = File(folder, "${target.name}$PARTIAL_SUFFIX")
        try {
            partial.outputStream().use { copy(it) }
            if (!partial.renameTo(target)) throw IOException("Cannot move ${partial.name} into place")
        } finally {
            partial.delete()
        }
        prune(keep = folder)
        return saved(target)
    }

    private fun target(file: GroupFileItem): File =
        File(File(root, folderOf(file.url)), safeFileName(file.fileName))

    private fun saved(file: File): GroupFileDownload.Saved = GroupFileDownload.Saved(
        uri = FileProvider.getUriForFile(context, "${context.packageName}$FILE_PROVIDER_SUFFIX", file),
        mimeType = mimeTypeOf(file.name),
        fileName = file.name,
    )

    private fun prune(keep: File) {
        val folders = root.listFiles { entry: File -> entry.isDirectory }.orEmpty()
        var total = folders.sumOf { folder -> folder.walkBottomUp().filter { it.isFile }.sumOf { it.length() } }
        if (total <= CACHE_LIMIT_BYTES) return

        folders.filter { it != keep }.sortedBy { it.lastModified() }.forEach { folder ->
            if (total <= CACHE_LIMIT_BYTES) return
            val size = folder.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
            if (folder.deleteRecursively()) total -= size
        }
    }

    private fun folderOf(url: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(url.toByteArray())
            .take(FOLDER_HASH_BYTES)
            .joinToString("") { "%02x".format(it) }

    private fun mimeTypeOf(fileName: String): String =
        extensionOf(fileName)?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
            ?: GENERIC_MIME_TYPE
}

@Singleton
class HttpGroupFileDownloader @Inject constructor(
    @param:GroupFileClient private val client: OkHttpClient,
    private val cache: GroupFileCache,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : GroupFileDownloader {
    override suspend fun fetch(file: GroupFileItem): GroupFileDownload = withContext(ioDispatcher) {
        cache.cached(file)?.let { return@withContext it }

        val call = client.newCall(Request.Builder().url(file.url).build())
        val cancellation = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause is CancellationException) call.cancel()
        }
        try {
            call.execute().use { response ->
                val contentType = response.header("Content-Type").orEmpty()
                if (response.code in BROWSER_STATUSES || isPageInsteadOfFile(contentType, file.fileName)) {
                    return@withContext GroupFileDownload.NeedsBrowser(file.url)
                }
                if (!response.isSuccessful) throw IOException("HTTP ${response.code} for a group file")

                response.body.byteStream().use { source ->
                    cache.write(file) { sink -> copyCancellable(source, sink) }
                }
            }
        } finally {
            cancellation?.dispose()
        }
    }
}

internal suspend fun copyCancellable(source: InputStream, sink: OutputStream) {
    val buffer = ByteArray(COPY_BUFFER_BYTES)
    while (true) {
        currentCoroutineContext().ensureActive()
        val read = source.read(buffer)
        if (read < 0) break
        sink.write(buffer, 0, read)
    }
}

@Singleton
class MockGroupFileDownloader @Inject constructor(
    private val university: MockUniversitySource,
    private val cache: GroupFileCache,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : GroupFileDownloader {
    override suspend fun fetch(file: GroupFileItem): GroupFileDownload {
        val asPdf = if (extensionOf(file.fileName) == "pdf") file else file.copy(fileName = "${file.fileName}.pdf")
        cache.cached(asPdf)?.let { return it }
        university.simulateNetworkLatency()
        return withContext(ioDispatcher) {
            cache.write(asPdf) { sink -> drawPlaceholder(file, sink) }
        }
    }

    private fun drawPlaceholder(file: GroupFileItem, sink: OutputStream) {
        val document = PdfDocument()
        try {
            val page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
            val title = Paint().apply { textSize = 20f; isFakeBoldText = true; isAntiAlias = true }
            val body = Paint().apply { textSize = 13f; isAntiAlias = true }
            var y = 72f
            page.canvas.drawText(file.fileName, 56f, y, title)
            listOf(file.subject, file.sender, file.note).filter { it.isNotEmpty() }.forEach { line ->
                y += 28f
                page.canvas.drawText(line.take(PLACEHOLDER_LINE_CHARACTERS), 56f, y, body)
            }
            document.finishPage(page)
            document.writeTo(sink)
        } finally {
            document.close()
        }
    }
}

fun safeFileName(raw: String): String {
    val cleaned = raw
        .replace(UnsafeFileNameCharacters, "_")
        .trim()
        .trimStart('.', ' ')
        .trimEnd('.', ' ')
    if (cleaned.isEmpty()) return FALLBACK_FILE_NAME
    if (cleaned.length <= MAX_FILE_NAME_CHARACTERS) return cleaned

    val extension = extensionOf(cleaned)?.takeIf { it.length <= MAX_EXTENSION_CHARACTERS }
    val suffix = extension?.let { ".$it" }.orEmpty()
    return cleaned.dropLast(suffix.length).take(MAX_FILE_NAME_CHARACTERS - suffix.length).trimEnd('.', ' ') + suffix
}

fun isPageInsteadOfFile(contentType: String, fileName: String): Boolean {
    if (!contentType.contains("html", ignoreCase = true)) return false
    return extensionOf(fileName) !in setOf("html", "htm")
}

private val BROWSER_STATUSES = setOf(401, 403)

private val UnsafeFileNameCharacters = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]")

private const val CACHE_FOLDER = "group_files"
private const val PARTIAL_SUFFIX = ".part"
private const val FILE_PROVIDER_SUFFIX = ".files"
private const val GENERIC_MIME_TYPE = "application/octet-stream"
private const val FALLBACK_FILE_NAME = "Файл"
private const val MAX_FILE_NAME_CHARACTERS = 120
private const val MAX_EXTENSION_CHARACTERS = 10
private const val FOLDER_HASH_BYTES = 12
private const val CACHE_LIMIT_BYTES = 128L * 1024 * 1024
private const val COPY_BUFFER_BYTES = 64 * 1024

private const val PAGE_WIDTH = 595
private const val PAGE_HEIGHT = 842
private const val PLACEHOLDER_LINE_CHARACTERS = 70
