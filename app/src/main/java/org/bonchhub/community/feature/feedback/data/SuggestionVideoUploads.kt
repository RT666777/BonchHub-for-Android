package org.bonchhub.community.feature.feedback.data

import android.net.Uri
import androidx.compose.runtime.Immutable
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.video.data.PreparedVideo
import org.bonchhub.community.core.video.data.VideoPreparation
import org.bonchhub.community.core.video.data.VideoPreparationException
import org.bonchhub.community.core.video.data.VideoUploadClient
import org.bonchhub.community.core.video.data.VideoUploadException
import org.bonchhub.community.core.video.data.VideoUploadScope
import org.bonchhub.community.core.video.data.VideoUploadState
import org.bonchhub.community.feature.feedback.domain.SuggestionLimits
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
import java.util.UUID
import javax.inject.Inject

@Immutable
data class SuggestionVideoItem(
    val id: String,
    val state: State,
    val poster: File? = null,
    val durationMs: Long = 0,
    val sourceUri: String,
    val progress: Float = 0f,
) {
    sealed interface State {
        data object Reading : State
        data object Uploading : State
        data class Failed(val error: Exception) : State
        data class Ready(val videoId: Long) : State
    }
}

class SuggestionVideoException(val reason: Exception?) : Exception(reason)

class SuggestionVideoUploads @Inject constructor(
    private val preparation: VideoPreparation,
    private val uploads: VideoUploadClient,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    val isAvailable: Boolean get() = !BuildConfig.USE_MOCK_DATA

    private val _items = MutableStateFlow(emptyList<SuggestionVideoItem>())
    val items: StateFlow<List<SuggestionVideoItem>> = _items.asStateFlow()

    private class Upload(
        val source: Uri,
        var poster: File? = null,
        var job: Deferred<Long>? = null,
        var prepared: PreparedVideo? = null,
        var serverState: VideoUploadState? = null,
    )

    private val pending = HashMap<String, Upload>()
    private val lock = Any()

    val remainingSlots: Int get() = (SuggestionLimits.MAX_VIDEOS - _items.value.size).coerceAtLeast(0)

    fun isVideo(uri: Uri): Boolean = preparation.isVideo(uri)

    fun add(uris: List<Uri>) {
        uris.take(remainingSlots).forEach { uri ->
            val id = UUID.randomUUID().toString()
            synchronized(lock) { pending[id] = Upload(source = uri) }
            _items.update { it + SuggestionVideoItem(id, SuggestionVideoItem.State.Reading, sourceUri = uri.toString()) }
            scope.launch { read(id, uri) }
        }
    }

    private suspend fun read(id: String, uri: Uri) {
        val preview = preparation.preview(uri)
        if (preview == null) {
            update(id) {
                it.copy(state = SuggestionVideoItem.State.Failed(VideoPreparationException(VideoPreparationException.Reason.UNREADABLE)))
            }
            return
        }
        val upload = synchronized(lock) { pending[id] }
        if (upload == null) {
            preview.poster.delete()
            return
        }
        upload.poster = preview.poster
        update(id) { it.copy(poster = preview.poster, durationMs = preview.durationMs) }
        startUpload(id)
    }

    fun retry(id: String) {
        val item = _items.value.firstOrNull { it.id == id } ?: return
        if (item.state is SuggestionVideoItem.State.Failed && item.poster != null) startUpload(id)
    }

    fun remove(id: String) {
        _items.update { items -> items.filterNot { it.id == id } }
        val upload = synchronized(lock) { pending.remove(id) } ?: return
        release(upload, returnQuota = true)
    }

    fun discard(sent: Boolean) {
        val all = synchronized(lock) { pending.values.toList().also { pending.clear() } }
        all.forEach { release(it, returnQuota = !sent) }
        _items.value = emptyList()
    }

    suspend fun uploadedVideoIds(): List<Long> {
        _items.first { items -> items.none { it.state == SuggestionVideoItem.State.Reading } }
        _items.value.forEach { item ->
            val upload = synchronized(lock) { pending[item.id] } ?: return@forEach
            if (item.state is SuggestionVideoItem.State.Failed && item.poster != null || upload.job == null && item.state !is SuggestionVideoItem.State.Ready) {
                startUpload(item.id)
            }
        }
        val snapshot = _items.value
        val ids = snapshot.map { item ->
            val job = synchronized(lock) { pending[item.id]?.job }
            when {
                item.state is SuggestionVideoItem.State.Ready && job == null -> item.state.videoId
                job != null -> try {
                    job.await()
                } catch (cancellation: CancellationException) {
                    currentCoroutineContext().ensureActive()
                    return uploadedVideoIds()
                } catch (error: Exception) {
                    throw SuggestionVideoException(error)
                }
                else -> throw SuggestionVideoException((item.state as? SuggestionVideoItem.State.Failed)?.error)
            }
        }
        return if (_items.value.map { it.id } == snapshot.map { it.id }) ids else uploadedVideoIds()
    }

    private fun startUpload(id: String) {
        val upload = synchronized(lock) { pending[id] } ?: return
        upload.job?.cancel()
        update(id) { it.copy(state = SuggestionVideoItem.State.Uploading, progress = 0f) }

        val report: (Float) -> Unit = { fraction ->
            val shown = fraction.coerceIn(0f, 0.95f)
            update(id) { item ->
                if (item.state != SuggestionVideoItem.State.Uploading || shown - item.progress < 0.01f) item
                else item.copy(progress = shown)
            }
        }
        val job = scope.async {
            val prepared = upload.prepared?.takeIf { it.file.exists() }
                ?: preparation.prepare(upload.source) { report(it * PREPARE_SHARE) }.also { upload.prepared = it }
            uploads.upload(
                prepared.file,
                VideoUploadScope.SUGGESTION,
                resuming = upload.serverState,
                onStarted = { upload.serverState = it },
                onProgress = { report(PREPARE_SHARE + it * (1f - PREPARE_SHARE)) },
            ).id
        }
        synchronized(lock) { upload.job = job }
        scope.launch {
            val result = runCatching { job.await() }
            if (synchronized(lock) { pending[id]?.job } !== job) return@launch
            result.fold(
                onSuccess = { videoId ->
                    synchronized(lock) { upload.job = null }
                    update(id) { it.copy(state = SuggestionVideoItem.State.Ready(videoId), progress = 1f) }
                },
                onFailure = { error ->
                    if (error is CancellationException) return@fold
                    synchronized(lock) { upload.job = null }
                    val failure = error as? Exception ?: VideoUploadException.Unavailable(error)
                    update(id) { it.copy(state = SuggestionVideoItem.State.Failed(failure)) }
                },
            )
        }
    }

    private fun release(upload: Upload, returnQuota: Boolean) {
        upload.job?.cancel()
        upload.poster?.delete()
        upload.prepared?.file?.let(preparation::discard)
        val state = upload.serverState
        if (returnQuota && state != null) scope.launch { uploads.cancel(state) }
    }

    private fun update(id: String, change: (SuggestionVideoItem) -> SuggestionVideoItem) {
        _items.update { items -> items.map { if (it.id == id) change(it) else it } }
    }

    private companion object {
        const val PREPARE_SHARE = 0.3f
    }
}
