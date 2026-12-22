package org.bonchhub.community.feature.lesson.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.BonchSheetHandle
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.rememberBonchSheetHandle
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.feature.lesson.domain.LessonTiming
import org.bonchhub.community.feature.comparison.domain.ConcurrentGroup
import org.bonchhub.community.feature.lesson.ui.components.AttendanceSection
import org.bonchhub.community.feature.lesson.ui.components.ConcurrentSection
import org.bonchhub.community.feature.lesson.ui.components.CourseSection
import org.bonchhub.community.feature.lesson.ui.components.LessonCourse
import org.bonchhub.community.feature.lesson.ui.components.LessonHeroCard
import org.bonchhub.community.feature.lesson.ui.components.NoteSection
import org.bonchhub.community.feature.lesson.ui.components.RoomSection
import org.bonchhub.community.feature.lesson.ui.components.TeachersSection
import org.bonchhub.community.feature.tasks.ui.TaskRowModel
import org.bonchhub.community.feature.tasks.ui.components.LessonTasksSection
import org.bonchhub.community.feature.teachertags.ui.TeacherTagsController
import org.bonchhub.community.feature.teachertags.ui.TeacherTagsEvents
import org.bonchhub.community.feature.teachertags.ui.TeacherTagsOverlays
import org.bonchhub.community.feature.teachertags.ui.TeacherTagsState
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

@Composable
fun LessonDetailSheet(
    lessonId: String,
    seed: Lesson?,
    onDismiss: () -> Unit,
    onOpenTeacher: (Int) -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenMap: (String) -> Unit,
    onSignIn: () -> Unit,
    onOpenTask: (String) -> Unit,
    onNewTask: (String) -> Unit,
    concurrent: List<ConcurrentGroup>? = null,
    colorIndexOf: (String) -> Int = { 0 },
    viewModel: LessonDetailViewModel = hiltViewModel(),
) {
    val observed by viewModel.uiState.collectAsStateWithLifecycle()
    val observedCourse by viewModel.course.collectAsStateWithLifecycle()
    val course = observedCourse?.takeIf { it.lessonId == lessonId }
    val tags by viewModel.tags.state.collectAsStateWithLifecycle()
    val timing by viewModel.timing.collectAsStateWithLifecycle()
    val observedTasks by viewModel.tasks.collectAsStateWithLifecycle()
    val tasks = observedTasks?.takeIf { it.lessonId == lessonId }

    LaunchedEffect(lessonId) { viewModel.open(lessonId) }

    val uiState = observed.takeIf { it.lessonId == lessonId }
        ?: seed?.let(::seedLessonState)
        ?: LessonDetailUiState(lessonId = lessonId)

    val handle = rememberBonchSheetHandle()
    val scope = rememberCoroutineScope()

    fun leaveFor(action: () -> Unit) {
        scope.launch {
            handle.close()
            action()
            onDismiss()
        }
    }

    LessonDetailSheet(
        uiState = uiState,
        course = course,
        tasks = tasks,
        concurrent = concurrent,
        colorIndexOf = colorIndexOf,
        tags = tags,
        tagsController = viewModel.tags,
        timing = timing,
        handle = handle,
        events = viewModel.events,
        onDismiss = onDismiss,
        onMarkAttendance = viewModel::onMarkAttendance,
        onPhotoPicked = viewModel::onPhotoPicked,
        onNoteChanged = viewModel::onNoteChanged,
        onOpenTeacher = { teacherId -> leaveFor { onOpenTeacher(teacherId) } },
        onOpenCourse = { key -> leaveFor { onOpenCourse(key) } },
        onToggleTask = { row -> viewModel.onToggleTask(row.clientId, !row.isCompleted) },
        onOpenTask = { clientId -> leaveFor { onOpenTask(clientId) } },
        onNewTask = { leaveFor { onNewTask(lessonId) } },
        onOpenMap = { viewModel.mapPlaceId()?.let { room -> leaveFor { onOpenMap(room) } } },
        onSignIn = { leaveFor(onSignIn) },
    )
}

@Composable
private fun LessonDetailSheet(
    uiState: LessonDetailUiState,
    course: LessonCourse?,
    tasks: LessonTasks?,
    concurrent: List<ConcurrentGroup>?,
    colorIndexOf: (String) -> Int,
    tags: TeacherTagsState,
    tagsController: TeacherTagsController,
    timing: LessonTiming,
    handle: BonchSheetHandle,
    events: Flow<LessonDetailEvent>,
    onDismiss: () -> Unit,
    onMarkAttendance: () -> Unit,
    onPhotoPicked: (Uri) -> Unit,
    onNoteChanged: (String) -> Unit,
    onOpenTeacher: (Int) -> Unit,
    onOpenCourse: (String) -> Unit,
    onToggleTask: (TaskRowModel) -> Unit,
    onOpenTask: (String) -> Unit,
    onNewTask: () -> Unit,
    onOpenMap: () -> Unit,
    onSignIn: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LessonDetailEvents(events, snackbarHostState)
    val tagsListSnackbarHostState = remember { SnackbarHostState() }
    TeacherTagsEvents(tagsController.events) {
        if (tags.list != null) tagsListSnackbarHostState else snackbarHostState
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri -> uri?.let(onPhotoPicked) }

    BonchModalSheet(onDismissRequest = onDismiss, handle = handle) {
        Box {
            BonchSheetColumn {
                when {
                    uiState.lesson != null -> LessonBody(
                        uiState = uiState,
                        course = course,
                        tasks = tasks,
                        concurrent = concurrent,
                        colorIndexOf = colorIndexOf,
                        tags = tags,
                        tagsController = tagsController,
                        timing = timing,
                        onMarkAttendance = onMarkAttendance,
                        onAddPhoto = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        onNoteChanged = onNoteChanged,
                        onOpenTeacher = onOpenTeacher,
                        onOpenCourse = onOpenCourse,
                        onToggleTask = onToggleTask,
                        onOpenTask = onOpenTask,
                        onNewTask = onNewTask,
                        onOpenMap = onOpenMap,
                    )

                    uiState.isMissing -> MessageState(
                        icon = Icons.Default.Info,
                        title = stringResource(R.string.lesson_missing_title),
                        body = stringResource(R.string.lesson_missing_body),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    )

                    else -> Spacer(Modifier.fillMaxWidth().height(UndecidedHeight))
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp),
            )
        }
    }

    TeacherTagsOverlays(
        state = tags,
        controller = tagsController,
        listSnackbarHostState = tagsListSnackbarHostState,
        onSignIn = onSignIn,
    )
}

@Composable
private fun ColumnScope.LessonBody(
    uiState: LessonDetailUiState,
    course: LessonCourse?,
    tasks: LessonTasks?,
    concurrent: List<ConcurrentGroup>?,
    colorIndexOf: (String) -> Int,
    tags: TeacherTagsState,
    tagsController: TeacherTagsController,
    timing: LessonTiming,
    onMarkAttendance: () -> Unit,
    onAddPhoto: () -> Unit,
    onNoteChanged: (String) -> Unit,
    onOpenTeacher: (Int) -> Unit,
    onOpenCourse: (String) -> Unit,
    onToggleTask: (TaskRowModel) -> Unit,
    onOpenTask: (String) -> Unit,
    onNewTask: () -> Unit,
    onOpenMap: () -> Unit,
) {
    val lesson = uiState.lesson ?: return
    val noteState = rememberNoteField(uiState, onNoteChanged)

    LessonHeroCard(lesson = lesson, timing = timing)

    AttendanceSection(
        state = uiState.attendance,
        hasAccount = uiState.hasAccount,
        isToday = uiState.isToday && timing !is LessonTiming.Ended,
        isMarking = uiState.isMarking,
        onMark = onMarkAttendance,
    )

    if (concurrent != null) {
        ConcurrentSection(groups = concurrent, colorIndexOf = colorIndexOf)
    }

    AnimatedVisibility(
        visible = course != null,
        enter = fadeIn(BonchMotion.Effects) + expandVertically(BonchMotion.Expand),
        exit = fadeOut(BonchMotion.Effects) + shrinkVertically(BonchMotion.Expand),
    ) {
        var shown by remember { mutableStateOf(course) }
        if (course != null) shown = course
        shown?.let { current ->
            CourseSection(course = current, onOpen = { onOpenCourse(current.subjectKey) })
        }
    }

    AnimatedVisibility(
        visible = tasks != null,
        enter = fadeIn(BonchMotion.Effects) + expandVertically(BonchMotion.Expand),
        exit = fadeOut(BonchMotion.Effects) + shrinkVertically(BonchMotion.Expand),
    ) {
        var shown by remember { mutableStateOf(tasks) }
        if (tasks != null) shown = tasks
        shown?.let { current ->
            LessonTasksSection(
                rows = current.rows,
                onToggle = onToggleTask,
                onOpen = onOpenTask,
                onAdd = onNewTask,
            )
        }
    }

    RoomSection(
        room = uiState.room,
        photos = uiState.photos,
        canOpenMap = uiState.roomIsOnTheMap,
        canAddPhoto = uiState.hasAccount,
        isUploading = uiState.isUploadingPhoto,
        photoSubmitted = uiState.photoSubmitted,
        onOpenMap = onOpenMap,
        onAddPhoto = onAddPhoto,
    )

    TeachersSection(
        teachers = uiState.teachers,
        tags = tags,
        tagsController = tagsController,
        onOpenTeacher = onOpenTeacher,
    )

    NoteSection(state = noteState)
}

@Composable
private fun rememberNoteField(
    uiState: LessonDetailUiState,
    onNoteChanged: (String) -> Unit,
): TextFieldState {
    val noteState = rememberTextFieldState()
    var seededFor by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.lessonId, uiState.noteLoaded) {
        if (uiState.noteLoaded && seededFor != uiState.lessonId) {
            noteState.setTextAndPlaceCursorAtEnd(uiState.note)
            seededFor = uiState.lessonId
        }
    }

    LaunchedEffect(noteState, seededFor) {
        if (seededFor == null) return@LaunchedEffect
        snapshotFlow { noteState.text.toString() }
            .drop(1)
            .debounce(NOTE_SAVE_DELAY_MILLIS)
            .collect(onNoteChanged)
    }

    return noteState
}

@Composable
private fun LessonDetailEvents(
    events: Flow<LessonDetailEvent>,
    snackbarHostState: SnackbarHostState,
) {
    val marked = stringResource(R.string.lesson_attendance_marked)
    val markFailed = stringResource(R.string.lesson_attendance_failed)
    val photoSent = stringResource(R.string.lesson_photo_sent)
    val photoRejected = stringResource(R.string.lesson_photo_rejected)
    val photoFailed = stringResource(R.string.lesson_photo_failed)

    LaunchedEffect(events) {
        events.collect { event ->
            val message = when (event) {
                LessonDetailEvent.Marked -> marked
                is LessonDetailEvent.MarkRefused -> event.message ?: markFailed
                LessonDetailEvent.MarkFailed -> markFailed
                LessonDetailEvent.PhotoSent -> photoSent
                LessonDetailEvent.PhotoRejected -> photoRejected
                LessonDetailEvent.PhotoFailed -> photoFailed
            }
            snackbarHostState.showSnackbar(message)
        }
    }
}

private val UndecidedHeight = 320.dp

private const val NOTE_SAVE_DELAY_MILLIS = 400L
