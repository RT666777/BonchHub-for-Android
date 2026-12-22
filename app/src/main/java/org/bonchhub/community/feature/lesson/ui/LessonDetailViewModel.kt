package org.bonchhub.community.feature.lesson.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.groupboard.data.GroupBoardRepository
import org.bonchhub.community.feature.tasks.data.TasksRepository
import org.bonchhub.community.feature.tasks.domain.TaskBuckets
import org.bonchhub.community.feature.tasks.domain.TaskLessonKey
import org.bonchhub.community.feature.tasks.domain.TaskReminder
import org.bonchhub.community.feature.tasks.domain.taskLessonLink
import org.bonchhub.community.feature.tasks.ui.TaskRowModel
import org.bonchhub.community.feature.lesson.data.AttendanceRepository
import org.bonchhub.community.feature.lesson.data.MarkResult
import org.bonchhub.community.feature.lesson.data.RoomPhotosRepository
import org.bonchhub.community.feature.lesson.domain.AttendanceMark
import org.bonchhub.community.feature.lesson.domain.AvailableAttendance
import org.bonchhub.community.feature.lesson.domain.LessonAttendanceState
import org.bonchhub.community.feature.lesson.domain.LessonTiming
import org.bonchhub.community.feature.lesson.domain.lessonTiming
import org.bonchhub.community.feature.lesson.domain.RoomPhoto
import org.bonchhub.community.feature.lesson.domain.lessonAttendanceState
import org.bonchhub.community.feature.lesson.ui.components.LessonCourse
import org.bonchhub.community.feature.navigator.data.RoomLocator
import org.bonchhub.community.feature.schedule.domain.ScheduleRepository
import org.bonchhub.community.feature.schedule.domain.formatRooms
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.semester.data.SemesterProgressRepository
import org.bonchhub.community.feature.semester.domain.subjectKey
import org.bonchhub.community.feature.teachers.data.TeachersRepository
import org.bonchhub.community.feature.teachers.domain.singleTeacherOrNull
import org.bonchhub.community.feature.teachertags.ui.TeacherTagsController
import org.bonchhub.community.feature.teachertags.ui.TeacherTagsControllerFactory
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

@HiltViewModel
class LessonDetailViewModel @Inject constructor(
    private val schedule: ScheduleRepository,
    private val accounts: AccountRepository,
    private val attendance: AttendanceRepository,
    private val roomPhotos: RoomPhotosRepository,
    private val teachers: TeachersRepository,
    private val roomLocator: RoomLocator,
    private val semesterProgress: SemesterProgressRepository,
    private val preferences: UserPreferencesRepository,
    private val tasksRepository: TasksRepository,
    groupBoard: GroupBoardRepository,
    private val clock: AppClock,
    @param:ApplicationScope private val appScope: CoroutineScope,
    tagsFactory: TeacherTagsControllerFactory,
) : ViewModel() {
    private val lessonId = MutableStateFlow<String?>(null)

    private var openJob: Job? = null

    private val eventChannel = Channel<LessonDetailEvent>(EVENT_BUFFER, BufferOverflow.DROP_OLDEST)
    val events: Flow<LessonDetailEvent> = eventChannel.receiveAsFlow()

    private val local = MutableStateFlow(LocalState())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val lessonSlot: StateFlow<LessonSlot> = lessonId
        .flatMapLatest { id ->
            if (id == null) {
                flowOf(LessonSlot())
            } else {
                schedule.observeLesson(id).map { LessonSlot(id, it, isLoaded = true) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LessonSlot())

    private val lesson: Lesson? get() = lessonSlot.value.lesson

    private val userId: StateFlow<String?> = accounts.account
        .map { it?.userId }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val note: Flow<NoteState> = lessonId.flatMapLatest { id ->
        if (id == null) {
            flowOf(NoteState())
        } else {
            schedule.observeNote(id).map { NoteState(id, text = it.orEmpty(), isLoaded = true) }
        }
    }

    private val lessonTeachers: StateFlow<List<LessonTeacher>> = teacherLinks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val tags: TeacherTagsController = tagsFactory.create(
        scope = viewModelScope,
        teachers = lessonTeachers.map { teachers ->
            teachers.mapNotNull { it.profile }.associate { it.id to it.fullName }
        },
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val course: StateFlow<LessonCourse?> = combine(
        lessonSlot,
        preferences.selectedGroup
            .map { it?.id }
            .distinctUntilChanged()
            .flatMapLatest { id -> if (id == null) flowOf(null) else semesterProgress.observe(id) },
    ) { slot, progress ->
        val lesson = slot.lesson ?: return@combine null
        val id = slot.id ?: return@combine null
        val standing = progress?.standing(lesson) ?: return@combine null
        val row = progress.course(lesson.subject)?.row(standing.kind) ?: return@combine null
        LessonCourse(
            lessonId = id,
            subjectKey = subjectKey(lesson.subject),
            standing = standing,
            passed = row.passedCount(clock.now()),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val uiState: StateFlow<LessonDetailUiState> = combine(
        lessonSlot,
        userId,
        combine(attendanceState(), lessonTeachers, photos(), ::RemoteState),
        note,
        local,
    ) { slot, user, remote, noteState, localState ->
        LessonDetailUiState(
            lessonId = slot.id,
            lesson = slot.lesson,
            isMissing = slot.isLoaded && slot.lesson == null,
            hasAccount = user != null,
            teachers = remote.teachers,
            attendance = remote.attendance,
            isToday = slot.lesson?.date == clock.today(),
            isMarking = localState.isMarking,
            photos = remote.photos,
            isUploadingPhoto = localState.isUploadingPhoto,
            photoSubmitted = localState.photoSubmitted,
            note = noteState.text,
            noteLoaded = noteState.isLoaded && noteState.id == slot.id,
            roomIsOnTheMap = localState.mapPlaceId != null,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        LessonDetailUiState(),
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val tasks: StateFlow<LessonTasks?> = combine(
        lessonSlot,
        preferences.selectedGroup,
        tasksRepository.observe(),
        groupBoard.observeOwnPostIds(),
    ) { slot, group, snapshot, ownPostIds ->
        val id = slot.id ?: return@combine null
        val lesson = slot.lesson ?: return@combine null
        if (snapshot == null || group == null) return@combine null
        taskLessonLink(lesson, group) ?: return@combine null
        val key = TaskLessonKey.of(lesson, group.id) ?: return@combine null
        LessonTasks(
            lessonId = id,
            rows = TaskBuckets.lessonTasks(snapshot.tasks, key).map { task ->
                TaskRowModel(
                    clientId = task.clientId,
                    title = task.title,
                    notes = task.notes?.takeIf(String::isNotBlank),
                    isCompleted = task.isCompleted,
                    due = null,
                    lesson = null,
                    lessonType = null,
                    hasReminder = task.reminder != TaskReminder.None,
                    carriesOver = task.carriesOver,
                    shared = task.shared,
                    isOwnPost = task.shared?.postId in ownPostIds,
                )
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    fun onToggleTask(clientId: String, completed: Boolean) {
        appScope.launch { tasksRepository.setCompleted(clientId, completed) }
    }

    val timing: StateFlow<LessonTiming> = combine(
        lessonSlot,
        flow {
            while (true) {
                emit(clock.now())
                delay(TICK_MILLIS)
            }
        },
    ) { slot, now ->
        slot.lesson?.let { lessonTiming(it, now) } ?: LessonTiming.Unknown
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LessonTiming.Unknown)

    fun open(id: String) {
        openJob?.cancel()
        if (lessonId.value != id) {
            lessonId.value = id
            local.value = LocalState()
        }
        openJob = viewModelScope.launch { prepare(id) }
    }

    fun onMarkAttendance() {
        val open = uiState.value.attendance as? LessonAttendanceState.Open ?: return
        val current = lesson ?: return
        if (local.value.isMarking) return

        viewModelScope.launch {
            val user = userId.value ?: return@launch
            local.update { it.copy(isMarking = true) }
            try {
                val result = attendance.mark(
                    userId = user,
                    attendance = open.attendance,
                    subject = open.attendance.subject,
                    time = open.attendance.time,
                    weekStart = current.date.mondayOfWeek(),
                )
                eventChannel.trySend(
                    when (result) {
                        MarkResult.Marked -> LessonDetailEvent.Marked
                        is MarkResult.Refused -> LessonDetailEvent.MarkRefused(result.message)
                    },
                )
            } catch (_: Exception) {
                eventChannel.trySend(LessonDetailEvent.MarkFailed)
            } finally {
                local.update { it.copy(isMarking = false) }
            }
        }
    }

    fun onPhotoPicked(uri: Uri) {
        val room = uiState.value.room
        if (room.isEmpty() || local.value.isUploadingPhoto) return

        viewModelScope.launch {
            val user = userId.value ?: return@launch
            local.update { it.copy(isUploadingPhoto = true) }
            try {
                roomPhotos.suggest(userId = user, roomName = room, image = uri)
                local.update { it.copy(photoSubmitted = true) }
                eventChannel.trySend(LessonDetailEvent.PhotoSent)
            } catch (error: Exception) {
                eventChannel.trySend(
                    if (error is ApiException && error.statusCode == FORBIDDEN) {
                        LessonDetailEvent.PhotoRejected
                    } else {
                        LessonDetailEvent.PhotoFailed
                    },
                )
            } finally {
                local.update { it.copy(isUploadingPhoto = false) }
            }
        }
    }

    fun onNoteChanged(text: String) {
        val id = lessonId.value ?: return
        appScope.launch { schedule.saveNote(id, text) }
    }

    fun mapPlaceId(): String? = local.value.mapPlaceId

    private suspend fun prepare(id: String) {
        val current = lessonSlot.first { it.isLoaded && it.id == id }.lesson ?: return
        local.update { it.copy(mapPlaceId = roomLocator.locate(current.rooms)) }
        coroutineScope {
            silently { refreshPhotos(current) }
            silently { refreshAttendance(current) }
            silently { refreshTeachers(current) }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun attendanceState(): Flow<LessonAttendanceState> = lessonSlot
        .map { it.lesson }
        .combine(userId) { lesson, user -> lesson to user }
        .distinctUntilChanged { old, new -> old.second == new.second && old.first?.date == new.first?.date }
        .flatMapLatest { (lesson, user) ->
            if (lesson == null || user == null) {
                flowOf(EMPTY_ATTENDANCE)
            } else {
                combine(
                    attendance.availableSection.observe(user),
                    attendance.marksSection(lesson.date.mondayOfWeek()).observe(user),
                    ::Pair,
                )
            }
        }
        .combine(lessonSlot) { (available, marks), slot ->
            val current = slot.lesson ?: return@combine LessonAttendanceState.Silent
            lessonAttendanceState(
                lesson = current,
                available = available,
                marks = marks,
                today = clock.today(),
            )
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun teacherLinks(): Flow<List<LessonTeacher>> = lessonSlot
        .map { it.lesson?.teachers.orEmpty() }
        .distinctUntilChanged()
        .flatMapLatest { names ->
            if (names.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(
                    names.map { name ->
                        teachers.byName(name).observe()
                            .map { found -> LessonTeacher(name, singleTeacherOrNull(found)) }
                    },
                ) { it.toList() }
            }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun photos(): Flow<List<RoomPhoto>?> = lessonSlot
        .map { slot -> slot.lesson?.let { formatRooms(it.rooms) }.orEmpty() }
        .distinctUntilChanged()
        .flatMapLatest { room ->
            if (room.isEmpty()) flowOf(null) else roomPhotos.photosSection(room).observe()
        }

    private fun CoroutineScope.silently(block: suspend () -> Unit): Job = launch {
        try {
            block()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
        }
    }

    private suspend fun refreshPhotos(current: Lesson) {
        val room = formatRooms(current.rooms)
        if (room.isEmpty()) return
        val section = roomPhotos.photosSection(room)
        if (!section.isFresh()) section.refresh()
    }

    private suspend fun refreshAttendance(current: Lesson) {
        val user = userId.value ?: return

        val marks = attendance.marksSection(current.date.mondayOfWeek())
        if (!marks.isFresh(user)) marks.refresh(user)

        if (current.date != clock.today()) return
        if (!attendance.availableSection.isFresh(user)) attendance.availableSection.refresh(user)
    }

    private suspend fun refreshTeachers(current: Lesson) {
        coroutineScope {
            current.teachers.forEach { name ->
                silently {
                    val lookup = teachers.byName(name)
                    if (!lookup.isFresh()) lookup.refresh()
                }
            }
        }
    }

    private data class LessonSlot(
        val id: String? = null,
        val lesson: Lesson? = null,
        val isLoaded: Boolean = false,
    )

    private data class NoteState(
        val id: String? = null,
        val text: String = "",
        val isLoaded: Boolean = false,
    )

    private data class RemoteState(
        val attendance: LessonAttendanceState,
        val teachers: List<LessonTeacher>,
        val photos: List<RoomPhoto>?,
    )

    private data class LocalState(
        val isMarking: Boolean = false,
        val isUploadingPhoto: Boolean = false,
        val photoSubmitted: Boolean = false,
        val mapPlaceId: String? = null,
    )

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val EVENT_BUFFER = 4
        const val TICK_MILLIS = 30_000L
        const val FORBIDDEN = 403
        val EMPTY_ATTENDANCE: Pair<List<AvailableAttendance>?, List<AttendanceMark>?> =
            emptyList<AvailableAttendance>() to emptyList()
    }
}

private fun LocalDate.mondayOfWeek(): LocalDate =
    with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
