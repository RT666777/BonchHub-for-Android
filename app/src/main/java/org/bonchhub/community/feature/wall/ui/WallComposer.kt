package org.bonchhub.community.feature.wall.ui

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.wall.data.AttachmentItem
import org.bonchhub.community.feature.wall.data.PostPhotoAttachments
import org.bonchhub.community.feature.wall.data.WallRepository
import org.bonchhub.community.feature.wall.domain.WALL_POST_MAX_LENGTH
import org.bonchhub.community.feature.wall.domain.WallException
import org.bonchhub.community.feature.wall.domain.WallPost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

class WallComposer internal constructor(
    val editingPostId: Long?,
    initialText: String,
    val attachments: PostPhotoAttachments,
) {
    val text = TextFieldState(initialText)

    private val originalText: String? = if (editingPostId != null) initialText.trim() else null

    private val _isPublishing = MutableStateFlow(false)
    val isPublishing: StateFlow<Boolean> = _isPublishing.asStateFlow()

    private val _error = MutableStateFlow<Exception?>(null)

    val error: StateFlow<Exception?> = _error.asStateFlow()

    val isEditing: Boolean get() = editingPostId != null

    fun canSubmit(text: String, items: List<AttachmentItem>, isPublishing: Boolean): Boolean {
        val trimmed = text.trim()
        val hasContent = trimmed.isNotEmpty() || items.isNotEmpty()
        if (isPublishing || !hasContent || text.length > WALL_POST_MAX_LENGTH) return false
        if (!isEditing) return true
        return trimmed != originalText || attachments.hasChanges
    }

    fun clearError() {
        _error.value = null
    }

    suspend fun submit(send: suspend (body: String, photoIds: List<Long>) -> Unit): Boolean {
        val current = text.text.toString()
        if (!canSubmit(current, attachments.items.value, _isPublishing.value)) return false
        _error.value = null
        _isPublishing.value = true
        val body = current.trim()
        return try {
            try {
                send(body, attachments.uploadedPhotoIds())
            } catch (_: WallException.PhotoUnavailable) {
                attachments.invalidateUploads()
                send(body, attachments.uploadedPhotoIds())
            }
            if (!isEditing) {
                attachments.discard()
                text.clearText()
            }
            true
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            if (!error.isShownAsRateLimitAlert) _error.value = error
            false
        } finally {
            _isPublishing.value = false
        }
    }

    fun discard() = attachments.discard()
}

@Singleton
class WallComposers @Inject constructor(
    private val repository: WallRepository,
    private val clock: AppClock,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val drafts = HashMap<String, WallComposer>()

    init {
        scope.launch {
            repository.viewerId.drop(1).collect {
                val dropped = synchronized(drafts) { drafts.values.toList().also { drafts.clear() } }
                dropped.forEach(WallComposer::discard)
            }
        }
    }

    fun draft(ownerUserId: String): WallComposer = synchronized(drafts) {
        drafts.getOrPut(ownerUserId) { create(editingPostId = null, text = "", post = null) }
    }

    fun editor(post: WallPost): WallComposer = create(editingPostId = post.id, text = post.body, post = post)

    private fun create(editingPostId: Long?, text: String, post: WallPost?) = WallComposer(
        editingPostId = editingPostId,
        initialText = text,
        attachments = PostPhotoAttachments(post?.photos.orEmpty(), uploader = repository, clock = clock, scope = scope),
    )
}
