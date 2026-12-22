package org.bonchhub.community.feature.teacherchats.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.net.toUri
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.teacherchats.data.local.GroupFileSaveDao
import org.bonchhub.community.feature.teacherchats.data.local.GroupFileSaveEntity
import org.bonchhub.community.feature.teacherchats.domain.GroupFileFolder
import org.bonchhub.community.feature.teacherchats.domain.GroupFileItem
import org.bonchhub.community.feature.teacherchats.domain.GroupFileSaveProgress
import org.bonchhub.community.feature.teacherchats.domain.GroupFileSaveReport
import org.bonchhub.community.feature.teacherchats.domain.groupFileFolderLabel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

@Singleton
class GroupFileSaver @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val downloader: GroupFileDownloader,
    private val dao: GroupFileSaveDao,
    private val preferences: GroupFilesPreferences,
    private val clock: AppClock,
    @param:ApplicationScope private val scope: CoroutineScope,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val resolver: ContentResolver get() = context.contentResolver

    val saved: Flow<Map<String, String>> = dao.observeAll()
        .map { saves -> saves.associate { it.url to it.documentUri } }
        .distinctUntilChanged()

    private val _progress = MutableStateFlow<GroupFileSaveProgress?>(null)
    val progress: StateFlow<GroupFileSaveProgress?> = _progress.asStateFlow()

    private val _reports = MutableSharedFlow<GroupFileSaveReport>(extraBufferCapacity = 4)
    val reports: SharedFlow<GroupFileSaveReport> = _reports.asSharedFlow()

    private val lock = Any()
    private val queue = ArrayDeque<GroupFileItem>()
    private var worker: Job? = null

    fun save(files: List<GroupFileItem>) {
        if (files.isEmpty()) return
        synchronized(lock) {
            val current = _progress.value
            val known = current?.queuedUrls.orEmpty() + listOfNotNull(current?.currentUrl)
            val added = files.distinctBy { it.url }.filter { it.url !in known }
            if (added.isEmpty()) return
            queue.addAll(added)
            _progress.value = GroupFileSaveProgress(
                total = (current?.total ?: 0) + added.size,
                done = current?.done ?: 0,
                currentUrl = current?.currentUrl,
                queuedUrls = queue.mapTo(LinkedHashSet()) { it.url },
            )
            if (worker == null) worker = scope.launch { drain() }
        }
    }

    fun cancel() {
        val running = synchronized(lock) {
            queue.clear()
            _progress.value = null
            worker.also { worker = null }
        }
        running?.cancel()
    }

    private suspend fun drain() {
        var saved = 0
        var needsBrowser = 0
        var failed = 0
        var folderUnavailable = false
        var folder: GroupFileFolder = GroupFileFolder.Downloads
        val self = currentCoroutineContext()[Job]
        while (true) {
            val next = synchronized(lock) {
                if (worker !== self) return
                val file = queue.removeFirstOrNull()
                if (file == null) {
                    _progress.value = null
                    worker = null
                } else {
                    _progress.value = _progress.value?.copy(
                        currentUrl = file.url,
                        queuedUrls = queue.mapTo(LinkedHashSet()) { it.url },
                    )
                }
                file
            } ?: break

            folder = preferences.folder.first()
            try {
                when (saveOne(next, folder)) {
                    Outcome.SAVED -> saved++
                    Outcome.NEEDS_BROWSER -> needsBrowser++
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: FolderUnavailableException) {
                folderUnavailable = true
                synchronized(lock) {
                    failed += 1 + queue.size
                    queue.clear()
                }
            } catch (_: Exception) {
                failed++
            }
            synchronized(lock) {
                if (worker !== self) return
                _progress.value = _progress.value?.let { it.copy(done = it.done + 1, currentUrl = null) }
            }
        }
        _reports.tryEmit(
            GroupFileSaveReport(
                saved = saved,
                needsBrowser = needsBrowser,
                failed = failed,
                folderUnavailable = folderUnavailable,
                folder = folder,
            ),
        )
    }

    private suspend fun saveOne(file: GroupFileItem, folder: GroupFileFolder): Outcome {
        if (savedCopy(file) != null) return Outcome.SAVED

        val cached = when (val download = downloader.fetch(file)) {
            is GroupFileDownload.NeedsBrowser -> return Outcome.NEEDS_BROWSER
            is GroupFileDownload.Saved -> download
        }
        val target = withContext(ioDispatcher) {
            val source = resolver.openInputStream(cached.uri) ?: throw IOException("Cache lost ${cached.fileName}")
            source.use { input ->
                when (folder) {
                    GroupFileFolder.Downloads -> writeToDownloads(cached.fileName, cached.mimeType) { copyCancellable(input, it) }
                    is GroupFileFolder.Picked -> writeToTree(folder, cached.fileName, cached.mimeType) { copyCancellable(input, it) }
                }
            }
        }
        dao.upsert(
            GroupFileSaveEntity(
                url = file.url,
                documentUri = target.toString(),
                fileName = cached.fileName,
                savedAt = clock.instant(),
            ),
        )
        return Outcome.SAVED
    }

    private suspend fun writeToDownloads(
        fileName: String,
        mimeType: String,
        copy: suspend (java.io.OutputStream) -> Unit,
    ): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOADS_SUBFOLDER")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("MediaStore refused $fileName")
        try {
            val sink = resolver.openOutputStream(uri) ?: throw IOException("No stream for $fileName")
            sink.use { copy(it) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (failure: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw failure
        }
        return uri
    }

    private suspend fun writeToTree(
        folder: GroupFileFolder.Picked,
        fileName: String,
        mimeType: String,
        copy: suspend (java.io.OutputStream) -> Unit,
    ): Uri {
        val tree = folder.treeUri.toUri()
        val granted = resolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission }
        if (!granted) throw FolderUnavailableException()

        val document = try {
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            DocumentsContract.createDocument(resolver, parent, mimeType, fileName)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            null
        } ?: throw FolderUnavailableException()

        try {
            val sink = resolver.openOutputStream(document) ?: throw IOException("No stream for $fileName")
            sink.use { copy(it) }
        } catch (failure: Throwable) {
            runCatching { DocumentsContract.deleteDocument(resolver, document) }
            throw failure
        }
        return document
    }

    suspend fun savedCopy(file: GroupFileItem): GroupFileDownload.Saved? = withContext(ioDispatcher) {
        val save = dao.find(file.url) ?: return@withContext null
        val uri = save.documentUri.toUri()
        if (!exists(uri)) {
            dao.delete(listOf(save.url))
            return@withContext null
        }
        GroupFileDownload.Saved(
            uri = uri,
            mimeType = runCatching { resolver.getType(uri) }.getOrNull() ?: GENERIC_MIME_TYPE,
            fileName = save.fileName,
        )
    }

    suspend fun reconcile() = withContext(ioDispatcher) {
        val missing = dao.all().filterNot { exists(it.documentUri.toUri()) }.map { it.url }
        if (missing.isNotEmpty()) dao.delete(missing)
    }

    suspend fun setFolder(tree: Uri?) = withContext(ioDispatcher) {
        val previous = preferences.folder.first()
        val next = if (tree == null) {
            GroupFileFolder.Downloads
        } else {
            resolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            GroupFileFolder.Picked(treeUri = tree.toString(), label = labelOf(tree).orEmpty())
        }
        preferences.setFolder(next)
        if (previous is GroupFileFolder.Picked && previous.treeUri != tree?.toString()) {
            runCatching {
                resolver.releasePersistableUriPermission(
                    previous.treeUri.toUri(),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
        }
    }

    private fun labelOf(tree: Uri): String? {
        val documentId = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: return null
        val displayName = runCatching {
            resolver.query(
                DocumentsContract.buildDocumentUriUsingTree(tree, documentId),
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull()
        return groupFileFolderLabel(tree.authority.orEmpty(), documentId, displayName)
    }

    private fun exists(uri: Uri): Boolean = try {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { it.moveToFirst() } ?: false
    } catch (_: Exception) {
        false
    }

    private enum class Outcome { SAVED, NEEDS_BROWSER }

    private class FolderUnavailableException : IOException("The chosen folder no longer accepts files")
}

fun groupFilePickerStart(folder: GroupFileFolder): Uri = when (folder) {
    is GroupFileFolder.Picked -> folder.treeUri.toUri()
    GroupFileFolder.Downloads -> DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, "primary:${Environment.DIRECTORY_DOWNLOADS}")
}

const val DOWNLOADS_SUBFOLDER = "Bonch Hub"

private const val GENERIC_MIME_TYPE = "application/octet-stream"
private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
