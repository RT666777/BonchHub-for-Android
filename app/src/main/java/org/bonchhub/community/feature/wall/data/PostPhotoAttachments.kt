package org.bonchhub.community.feature.wall.data

import android.net.Uri
import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.video.data.PreparedVideo
import org.bonchhub.community.core.video.data.VideoPreparationException
import org.bonchhub.community.core.video.data.VideoPreview
import org.bonchhub.community.core.video.data.VideoUploadState
import org.bonchhub.community.feature.wall.domain.PostMediaRef
import org.bonchhub.community.feature.wall.domain.PostPhoto
import org.bonchhub.community.feature.wall.domain.WALL_MAX_POST_PHOTOS
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.Duration
import java.time.Instant
import java.util.UUID

@Immutable
data class AttachmentItem(
    val id: String,
    val state: State,
    val displayModel: String?,
    val width: Int,
    val height: Int,
    val video: Video? = null,
    val progress: Float? = null,
) {
    sealed interface State {
        data object Preparing : State
        data object Uploading : State
        data class Failed(val error: Exception) : State
        data class Ready(val photo: PostPhoto) : State
    }

    @Immutable
    data class Video(val durationMs: Long, val hasAudio: Boolean, val playableUri: String?)

    val photoId: Long? get() = (state as? State.Ready)?.photo?.id

    val mediaRef: PostMediaRef? get() = (state as? State.Ready)?.photo?.mediaRef
}

class AttachmentsUploadException(val reason: Exception? = null) : Exception(reason)

interface PostPhotoUploader {
    suspend fun preparePhoto(uri: Uri): PreparedPhoto
    suspend fun uploadPostPhoto(photo: PreparedPhoto): PostPhoto
}

interface PostVideoUploader {
    fun isVideo(uri: Uri): Boolean
    suspend fun previewVideo(uri: Uri): VideoPreview?
    suspend fun prepareVideo(uri: Uri, onProgress: (Float) -> Unit): PreparedVideo
    suspend fun uploadPostVideo(
        video: PreparedVideo,
        resuming: VideoUploadState?,
        onStarted: (VideoUploadState) -> Unit,
        onProgress: (Float) -> Unit,
    ): PostPhoto
    suspend fun cancelVideoUpload(state: VideoUploadState)
    fun discardVideo(file: File)
}

class PostPhotoAttachments(
    initial: List<PostPhoto>,
    private val uploader: PostPhotoUploader,
    private val clock: AppClock,
    private val scope: CoroutineScope,
    private val videoUploader: PostVideoUploader? = null,
) {
    private val initialRefs = initial.map { it.mediaRef }

    private val _items = MutableStateFlow(
        initial.take(WALL_MAX_POST_PHOTOS).map { photo ->
            AttachmentItem(
                id = UUID.randomUUID().toString(),
                state = AttachmentItem.State.Ready(photo),
                displayModel = photo.previewUrl,
                width = photo.width,
                height = photo.height,
                video = photo.video?.let { AttachmentItem.Video(it.durationMs, it.hasAudio, it.playableUri) },
            )
        },
    )
    val items: StateFlow<List<AttachmentItem>> = _items.asStateFlow()

    private class Upload(
        val photo: PreparedPhoto? = null,
        val videoSource: Uri? = null,
        val poster: File? = null,
        var job: Deferred<PostPhoto>? = null,
        var uploadedAt: Instant? = null,
        var preparedVideo: PreparedVideo? = null,
        var videoState: VideoUploadState? = null,
    )

    private val uploads = HashMap<String, Upload>()
    private val lock = Any()

    val acceptsVideos: Boolean get() = videoUploader != null

    val remainingSlots: Int get() = (WALL_MAX_POST_PHOTOS - _items.value.size).coerceAtLeast(0)

    val isEmpty: Boolean get() = _items.value.isEmpty()

    val hasChanges: Boolean
        get() {
            val refs = _items.value.map { it.mediaRef }
            return refs.any { it == null } || refs.filterNotNull() != initialRefs
        }

    fun add(uris: List<Uri>) {
        val accepted = uris.take(remainingSlots)
        accepted.forEach { uri ->
            val id = UUID.randomUUID().toString()
            _items.update {
                it + AttachmentItem(id, AttachmentItem.State.Preparing, displayModel = null, width = 1, height = 1)
            }
            scope.launch {
                val videos = videoUploader
                if (videos != null && videos.isVideo(uri)) prepareVideo(id, uri, videos) else prepare(id, uri)
            }
        }
    }

    private suspend fun prepare(id: String, uri: Uri) {
        val prepared = try {
            uploader.preparePhoto(uri)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            update(id) { it.copy(state = AttachmentItem.State.Failed(error)) }
            return
        }
        synchronized(lock) {
            if (_items.value.none { it.id == id }) return
            uploads[id] = Upload(photo = prepared)
        }
        update(id) {
            it.copy(displayModel = uri.toString(), width = prepared.width, height = prepared.height)
        }
        startUpload(id)
    }

    private suspend fun prepareVideo(id: String, uri: Uri, videos: PostVideoUploader) {
        val preview = videos.previewVideo(uri)
        if (preview == null) {
            update(id) { it.copy(state = AttachmentItem.State.Failed(VideoPreparationException(VideoPreparationException.Reason.UNREADABLE))) }
            return
        }
        synchronized(lock) {
            if (_items.value.none { it.id == id }) {
                preview.poster.delete()
                return
            }
            uploads[id] = Upload(videoSource = uri, poster = preview.poster)
        }
        update(id) {
            it.copy(
                displayModel = Uri.fromFile(preview.poster).toString(),
                width = preview.width,
                height = preview.height,
                video = AttachmentItem.Video(preview.durationMs, preview.hasAudio, playableUri = uri.toString()),
            )
        }
        startUpload(id)
    }

    fun remove(id: String) {
        _items.update { items -> items.filterNot { it.id == id } }
        val upload = synchronized(lock) { uploads.remove(id) } ?: return
        release(upload, returnQuota = true)
    }

    fun move(from: Int, to: Int) {
        _items.update { items ->
            if (from !in items.indices || to !in items.indices || from == to) return@update items
            items.toMutableList().apply { add(to, removeAt(from)) }
        }
    }

    fun retry(id: String) {
        val item = _items.value.firstOrNull { it.id == id } ?: return
        if (item.state is AttachmentItem.State.Failed && synchronized(lock) { id in uploads }) startUpload(id)
    }

    fun discard(sent: Boolean = false) {
        val pending = synchronized(lock) { uploads.values.toList().also { uploads.clear() } }
        pending.forEach { release(it, returnQuota = !sent) }
        _items.value = emptyList()
    }

    fun invalidateUploads() {
        val ids = synchronized(lock) {
            uploads.forEach { (_, upload) ->
                upload.job?.cancel()
                upload.job = null
                upload.uploadedAt = null
                upload.videoState = null
            }
            uploads.keys.toList()
        }
        ids.forEach { id -> update(id) { it.copy(state = AttachmentItem.State.Uploading, progress = null) } }
    }

    suspend fun uploadedMedia(): List<PostMediaRef> {
        _items.first { items -> items.none { it.state == AttachmentItem.State.Preparing } }

        val now = clock.instant()
        _items.value.forEach { item ->
            val upload = synchronized(lock) { uploads[item.id] } ?: return@forEach
            val isStale = upload.uploadedAt?.let { Duration.between(it, now) > UPLOAD_FRESHNESS } ?: false
            if (item.state is AttachmentItem.State.Failed || isStale || upload.job == null) startUpload(item.id)
        }

        val snapshot = _items.value
        val refs = snapshot.map { item ->
            val job = synchronized(lock) { uploads[item.id]?.job }
            when {
                job != null -> try {
                    job.await().mediaRef
                } catch (cancellation: CancellationException) {
                    currentCoroutineContext().ensureActive()
                    return uploadedMedia()
                } catch (error: Exception) {
                    throw AttachmentsUploadException(error)
                }
                else -> item.mediaRef
                    ?: throw AttachmentsUploadException((item.state as? AttachmentItem.State.Failed)?.error)
            }
        }
        return if (_items.value.map { it.id } == snapshot.map { it.id }) refs else uploadedMedia()
    }

    suspend fun uploadedPhotoIds(): List<Long> = uploadedMedia().map { it.id }

    private fun startUpload(id: String) {
        val upload = synchronized(lock) { uploads[id] } ?: return
        upload.job?.cancel()
        upload.uploadedAt = null
        val video = upload.videoSource
        update(id) { it.copy(state = AttachmentItem.State.Uploading, progress = if (video != null) 0f else null) }

        val report: (Float) -> Unit = { fraction ->
            val shown = fraction.coerceIn(0f, 0.95f)
            update(id) { item ->
                val current = item.progress
                if (item.state != AttachmentItem.State.Uploading || current == null || shown - current < 0.01f) item
                else item.copy(progress = shown)
            }
        }
        val job = if (video != null) {
            val videos = videoUploader ?: return
            scope.async {
                val prepared = upload.preparedVideo?.takeIf { it.file.exists() }
                    ?: videos.prepareVideo(video) { report(it * PREPARE_SHARE) }.also { upload.preparedVideo = it }
                val photo = videos.uploadPostVideo(
                    prepared,
                    resuming = upload.videoState,
                    onStarted = { upload.videoState = it },
                    onProgress = { report(PREPARE_SHARE + it * (1f - PREPARE_SHARE)) },
                )
                photo.copy(video = photo.video?.copy(localUri = video.toString()))
            }
        } else {
            val photo = upload.photo ?: return
            scope.async { uploader.uploadPostPhoto(photo) }
        }
        synchronized(lock) { upload.job = job }
        scope.launch {
            val result = runCatching { job.await() }
            if (synchronized(lock) { uploads[id]?.job } !== job) return@launch
            result.fold(
                onSuccess = { photo ->
                    upload.uploadedAt = clock.instant()
                    update(id) { it.copy(state = AttachmentItem.State.Ready(photo), progress = null) }
                },
                onFailure = { error ->
                    if (error is CancellationException) return@fold
                    synchronized(lock) { upload.job = null }
                    update(id) {
                        it.copy(state = AttachmentItem.State.Failed(error as? Exception ?: Exception(error)), progress = null)
                    }
                },
            )
        }
    }

    private fun release(upload: Upload, returnQuota: Boolean) {
        upload.job?.cancel()
        upload.poster?.delete()
        val videos = videoUploader ?: return
        upload.preparedVideo?.file?.let(videos::discardVideo)
        val state = upload.videoState
        if (returnQuota && state != null) scope.launch { videos.cancelVideoUpload(state) }
    }

    private fun update(id: String, change: (AttachmentItem) -> AttachmentItem) {
        _items.update { items -> items.map { if (it.id == id) change(it) else it } }
    }

    private companion object {
        val UPLOAD_FRESHNESS: Duration = Duration.ofHours(23)

        const val PREPARE_SHARE = 0.3f
    }
}
