package org.bonchhub.community.feature.groupboard.ui

import android.net.Uri
import androidx.compose.runtime.Immutable
import org.bonchhub.community.feature.groupboard.data.GroupAttachmentFiles
import org.bonchhub.community.feature.groupboard.data.GroupBoardRepository
import org.bonchhub.community.feature.groupboard.domain.GroupAttachment
import org.bonchhub.community.feature.groupboard.domain.GroupBoardLimits
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class UploadFailure { TOO_BIG, UNREADABLE, UPLOAD }

@Immutable
data class UploadItem(
    val localId: String,
    val fileName: String,
    val isPhoto: Boolean,
    val preview: Uri?,
    val attachment: GroupAttachment? = null,
    val failure: UploadFailure? = null,
) {
    val isUploading: Boolean get() = attachment == null && failure == null
}

class GroupAttachmentUploads(
    private val repository: GroupBoardRepository,
    private val files: GroupAttachmentFiles,
    private val scope: CoroutineScope,
) {
    private val _items = MutableStateFlow<List<UploadItem>>(emptyList())
    val items: StateFlow<List<UploadItem>> = _items.asStateFlow()

    val remaining: Int get() = (GroupBoardLimits.MAX_ATTACHMENTS - _items.value.size).coerceAtLeast(0)
    val attachmentIds: List<Long> get() = _items.value.mapNotNull { it.attachment?.id }

    fun seed(existing: List<GroupAttachment>) {
        _items.value = existing.map { attachment ->
            UploadItem(UUID.randomUUID().toString(), attachment.fileName, attachment.isPhoto, preview = null, attachment = attachment)
        }
    }

    fun addPhotos(uris: List<Uri>) = uris.take(remaining).forEach { uri ->
        add(isPhoto = true, name = PHOTO_NAME, preview = uri) { files.preparePhoto(uri) }
    }

    fun addFiles(uris: List<Uri>) = uris.take(remaining).forEach { uri ->
        add(isPhoto = false, name = uri.lastPathSegment?.substringAfterLast('/') ?: FILE_NAME, preview = null) {
            files.prepareFile(uri)
        }
    }

    fun remove(localId: String) = _items.update { list -> list.filterNot { it.localId == localId } }

    private fun add(isPhoto: Boolean, name: String, preview: Uri?, prepare: suspend () -> GroupAttachmentFiles.Prepared) {
        val id = UUID.randomUUID().toString()
        _items.update { it + UploadItem(id, name, isPhoto, preview) }
        scope.launch {
            val prepared = prepare()
            when (prepared) {
                GroupAttachmentFiles.Prepared.TooBig -> fail(id, UploadFailure.TOO_BIG)
                GroupAttachmentFiles.Prepared.Unreadable -> fail(id, UploadFailure.UNREADABLE)
                is GroupAttachmentFiles.Prepared.Ready -> {
                    rename(id, prepared.fileName)
                    try {
                        val attachment = repository.upload(prepared.bytes, prepared.fileName, prepared.mimeType)
                        _items.update { list -> list.map { if (it.localId == id) it.copy(attachment = attachment, fileName = attachment.fileName) else it } }
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (_: Exception) {
                        fail(id, UploadFailure.UPLOAD)
                    }
                }
            }
        }
    }

    private fun rename(id: String, name: String) =
        _items.update { list -> list.map { if (it.localId == id && !it.isPhoto) it.copy(fileName = name) else it } }

    private fun fail(id: String, failure: UploadFailure) =
        _items.update { list -> list.map { if (it.localId == id) it.copy(failure = failure) else it } }

    private companion object {
        const val PHOTO_NAME = "Фото"
        const val FILE_NAME = "Файл"
    }
}
