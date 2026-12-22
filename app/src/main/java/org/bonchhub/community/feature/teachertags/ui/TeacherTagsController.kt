package org.bonchhub.community.feature.teachertags.ui

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.feature.teachertags.data.TeacherTagsRepository
import org.bonchhub.community.feature.teachertags.domain.TeacherTag
import org.bonchhub.community.feature.teachertags.domain.TeacherTagLimitReached
import org.bonchhub.community.feature.teachertags.domain.TeacherTagRefusal
import org.bonchhub.community.feature.teachertags.domain.TeacherTagRefusedException
import org.bonchhub.community.feature.teachertags.domain.TeacherTagReportReason
import org.bonchhub.community.feature.teachertags.domain.TeacherTagSelection
import org.bonchhub.community.feature.teachertags.domain.TeacherTagTitle
import org.bonchhub.community.feature.teachertags.domain.TeacherTagVote
import org.bonchhub.community.feature.teachertags.domain.TeacherTagsBoard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class TeacherTagsViewer(val userId: String?)

@Immutable
data class TeacherTagsTarget(val teacherId: Int, val teacherName: String)

@Immutable
data class TeacherTagPickerState(
    val target: TeacherTagsTarget,
    val selection: TeacherTagSelection,
    val isCommitting: Boolean = false,
    val failure: TeacherTagRefusal? = null,
    val isConfirmingDiscard: Boolean = false,
)

sealed interface TeacherTagsOverlay {
    data class Actions(val teacherId: Int, val tagId: String) : TeacherTagsOverlay

    data class Report(val teacherId: Int, val tagId: String, val title: String) : TeacherTagsOverlay

    data class Limit(val target: TeacherTagsTarget, val limit: TeacherTagLimitReached) : TeacherTagsOverlay

    data object SignIn : TeacherTagsOverlay
}

@Immutable
data class TeacherTagsState(
    val boards: Map<Int, TeacherTagsBoard> = emptyMap(),
    val unavailable: Set<Int> = emptySet(),
    val list: TeacherTagsTarget? = null,
    val picker: TeacherTagPickerState? = null,
    val overlay: TeacherTagsOverlay? = null,
)

sealed interface TeacherTagsEvent {
    data object Reported : TeacherTagsEvent
    data object Committed : TeacherTagsEvent
    data class Failed(val refusal: TeacherTagRefusal) : TeacherTagsEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class TeacherTagsController internal constructor(
    private val scope: CoroutineScope,
    private val writeScope: CoroutineScope,
    private val repository: TeacherTagsRepository,
    viewer: Flow<TeacherTagsViewer>,
    teachers: Flow<Map<Int, String>>,
) {
    private val viewer: StateFlow<TeacherTagsViewer?> = viewer.distinctUntilChanged()
        .stateIn(scope, WhileOnScreen, null)

    private val teachers: StateFlow<Map<Int, String>> = teachers.distinctUntilChanged()
        .stateIn(scope, WhileOnScreen, emptyMap())

    private val teacherIds: StateFlow<Set<Int>> = this.teachers.map { it.keys }.distinctUntilChanged()
        .stateIn(scope, WhileOnScreen, emptySet())

    private val checks = mutableMapOf<Int, Job>()

    private val frozen = MutableStateFlow<Set<Int>>(emptySet())
    private val unavailable = MutableStateFlow<Set<Int>>(emptySet())
    private val list = MutableStateFlow<TeacherTagsTarget?>(null)
    private val picker = MutableStateFlow<TeacherTagPickerState?>(null)
    private val overlay = MutableStateFlow<TeacherTagsOverlay?>(null)

    private var builtFor: TeacherTagsViewer? = null

    private val eventChannel = Channel<TeacherTagsEvent>(EVENT_BUFFER, BufferOverflow.DROP_OLDEST)
    val events: Flow<TeacherTagsEvent> = eventChannel.receiveAsFlow()

    private val boards: StateFlow<Map<Int, TeacherTagsBoard>> =
        combine(this.viewer, this.teacherIds, ::Pair)
            .flatMapLatest { (viewer, ids) ->
                if (viewer == null || ids.isEmpty()) return@flatMapLatest flowOf(emptyMap())

                val snapshots = combine(ids.map { id -> repository.observe(id, viewer.userId).map { id to it } }) {
                    it.toMap()
                }
                combine(snapshots, frozen, ::Pair)
                    .scan(emptyMap<Int, TeacherTagsBoard>()) { previous, (snapshots, frozen) ->
                        snapshots.mapNotNull { (id, snapshot) ->
                            snapshot ?: return@mapNotNull null
                            val kept = previous[id]?.takeIf { id in frozen }
                            id to (kept?.withSnapshot(snapshot) ?: TeacherTagsBoard.arrange(snapshot))
                        }.toMap()
                    }
                    .onStart {
                        if (builtFor != null && builtFor != viewer) forgetViewer()
                        builtFor = viewer
                        ids.forEach { id -> launchCheck(id, viewer, force = false) }
                    }
            }
            .stateIn(scope, WhileOnScreen, emptyMap())

    val state: StateFlow<TeacherTagsState> = combine(boards, unavailable, list, picker, overlay) {
            boards, unavailable, list, picker, overlay ->
        TeacherTagsState(boards, unavailable, list, picker, overlay)
    }.stateIn(scope, WhileOnScreen, TeacherTagsState())

    private fun forgetViewer() {
        frozen.value = emptySet()
        unavailable.value = emptySet()
        list.value = null
        picker.value = null
        overlay.value = null
    }

    fun refresh() {
        val viewer = viewer.value ?: return
        frozen.value = emptySet()
        teacherIds.value.forEach { id -> launchCheck(id, viewer, force = true) }
    }

    private fun launchCheck(teacherId: Int, viewer: TeacherTagsViewer, force: Boolean) {
        if (!force && checks[teacherId]?.isActive == true) return
        checks[teacherId]?.cancel()
        checks[teacherId] = scope.launch { check(teacherId, viewer, force) }
    }

    fun onTagTapped(teacherId: Int, tagId: String): Boolean {
        val entry = boards.value[teacherId]?.snapshot?.entry(tagId) ?: return false
        if (entry.tag.isPendingReview) {
            overlay.value = TeacherTagsOverlay.Actions(teacherId, tagId)
            return false
        }
        return setVote(teacherId, tagId, if (entry.isVotedByMe) null else TeacherTagVote.AGREE)
    }

    fun onTagLongPressed(teacherId: Int, tagId: String) {
        overlay.value = TeacherTagsOverlay.Actions(teacherId, tagId)
    }

    fun setVote(teacherId: Int, tagId: String, vote: TeacherTagVote?): Boolean {
        overlay.value = null
        val user = signedInUser() ?: return false
        val snapshot = boards.value[teacherId]?.snapshot ?: return false
        val entry = snapshot.entry(tagId) ?: return false
        if (entry.tag.isPendingReview || entry.myVote == vote) return false

        snapshot.limitReached(vote, tagId)?.let { limit ->
            overlay.value = TeacherTagsOverlay.Limit(target(teacherId), limit)
            return false
        }

        frozen.update { it + teacherId }
        write { repository.setVote(user, teacherId, tagId, vote) }
        return true
    }

    fun deleteCustomTag(teacherId: Int, tagId: String) {
        overlay.value = null
        val user = signedInUser() ?: return
        frozen.update { it + teacherId }
        write { repository.deleteCustomTag(user, teacherId, tagId) }
    }

    fun requestReport(teacherId: Int, tagId: String) {
        val entry = boards.value[teacherId]?.snapshot?.entry(tagId)
        if (signedInUser() == null || entry == null || !entry.isReportable) return
        overlay.value = TeacherTagsOverlay.Report(teacherId, tagId, entry.tag.title)
    }

    fun report(teacherId: Int, tagId: String, reason: TeacherTagReportReason) {
        overlay.value = null
        val user = signedInUser() ?: return
        frozen.update { it + teacherId }
        eventChannel.trySend(TeacherTagsEvent.Reported)
        write { repository.report(user, teacherId, tagId, reason) }
    }

    fun dismissOverlay() {
        overlay.value = null
    }

    fun openList(teacherId: Int) {
        list.value = target(teacherId)
    }

    fun closeList() {
        list.value = null
    }

    fun openPicker(teacherId: Int) {
        overlay.value = null
        signedInUser() ?: return
        val board = boards.value[teacherId] ?: return
        picker.value = TeacherTagPickerState(target(teacherId), TeacherTagSelection.from(board))
    }

    fun onPickerToggled(tag: TeacherTag) {
        val state = picker.value?.takeUnless { it.isCommitting } ?: return
        picker.value = state.copy(selection = state.selection.toggled(tag), failure = null)
    }

    fun onPickerCreated(raw: String): Boolean {
        val state = picker.value?.takeUnless { it.isCommitting } ?: return false
        val title = (TeacherTagTitle.validate(raw) as? TeacherTagTitle.Check.Valid)?.title ?: return false
        val next = state.selection.creating(title)
        if (next == state.selection) return false
        picker.value = state.copy(selection = next, failure = null)
        return true
    }

    fun onPickerCommitted() {
        val state = picker.value ?: return
        if (state.isCommitting) return
        if (!state.selection.hasChanges) {
            picker.value = null
            return
        }
        val user = signedInUser() ?: return
        val teacherId = state.target.teacherId
        picker.value = state.copy(isCommitting = true, failure = null)

        writeScope.launch {
            try {
                repository.commitSelection(user, teacherId, state.selection)
                picker.update { current -> current?.takeUnless { it.target == state.target } }
                frozen.update { it - teacherId }
                eventChannel.trySend(TeacherTagsEvent.Committed)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                val refusal = if (error.isShownAsRateLimitAlert) null else error.asRefusal()
                picker.update { current ->
                    current?.takeIf { it.target == state.target }?.copy(isCommitting = false, failure = refusal)
                }
            }
        }
    }

    fun onPickerCancelled() {
        val state = picker.value ?: return
        if (state.isCommitting) return
        picker.value = if (state.selection.hasChanges) state.copy(isConfirmingDiscard = true) else null
    }

    fun onPickerDiscardConfirmed() {
        picker.value = null
    }

    fun onPickerDiscardDismissed() {
        picker.update { it?.copy(isConfirmingDiscard = false) }
    }

    private fun target(teacherId: Int) = TeacherTagsTarget(teacherId, teachers.value[teacherId].orEmpty())

    private fun signedInUser(): String? {
        val user = viewer.value?.userId
        if (user == null) overlay.value = TeacherTagsOverlay.SignIn
        return user
    }

    private fun write(block: suspend () -> Unit) {
        writeScope.launch {
            try {
                block()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                if (!error.isShownAsRateLimitAlert) eventChannel.trySend(TeacherTagsEvent.Failed(error.asRefusal()))
            }
        }
    }

    private suspend fun check(teacherId: Int, viewer: TeacherTagsViewer, force: Boolean) {
        try {
            if (force || !repository.isFresh(teacherId, viewer.userId)) {
                repository.refresh(teacherId, viewer.userId)
            }
            unavailable.update { it - teacherId }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            if (repository.peek(teacherId, viewer.userId) == null) unavailable.update { it + teacherId }
        }
    }

    private fun Exception.asRefusal(): TeacherTagRefusal = when {
        this is TeacherTagRefusedException -> refusal
        this is ApiException && isUnauthorized -> TeacherTagRefusal.SignInRequired
        else -> TeacherTagRefusal.Unavailable
    }

    private companion object {
        const val EVENT_BUFFER = 4

        val WhileOnScreen = SharingStarted.WhileSubscribed(5_000)
    }
}

class TeacherTagsControllerFactory @Inject constructor(
    private val repository: TeacherTagsRepository,
    private val accounts: AccountRepository,
    @param:ApplicationScope private val appScope: CoroutineScope,
) {
    fun create(scope: CoroutineScope, teachers: Flow<Map<Int, String>>): TeacherTagsController =
        TeacherTagsController(
            scope = scope,
            writeScope = appScope,
            repository = repository,
            viewer = accounts.account.map { TeacherTagsViewer(it?.userId) },
            teachers = teachers,
        )
}
