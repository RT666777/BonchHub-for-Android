package org.bonchhub.community.feature.schedule.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.datastore.ScheduleLayout
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.MaxContentWidth
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.time.STUDY_DAYS_PER_WEEK
import org.bonchhub.community.core.time.startOfStudyWeek
import org.bonchhub.community.core.time.studyWeekDates
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.ScrollToTopTarget
import org.bonchhub.community.core.winter.LocalWinterWeather
import org.bonchhub.community.core.winter.WinterMood
import org.bonchhub.community.core.winter.WinterScaffold
import org.bonchhub.community.core.winter.WinterWeather
import org.bonchhub.community.feature.announcements.ui.AnnouncementBannerHost
import org.bonchhub.community.feature.announcements.ui.AnnouncementsUiState
import org.bonchhub.community.feature.announcements.ui.AnnouncementsViewModel
import org.bonchhub.community.feature.comparison.domain.COMPARISON_GROUP_LIMIT
import org.bonchhub.community.feature.comparison.ui.ComparisonUiState
import org.bonchhub.community.feature.comparison.ui.ScheduleComparisonViewModel
import org.bonchhub.community.feature.comparison.ui.components.ComparisonAction
import org.bonchhub.community.feature.comparison.ui.components.ComparisonSheet
import org.bonchhub.community.feature.lesson.ui.LessonDetailSheet
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.StudyGroup
import org.bonchhub.community.feature.schedule.ui.components.ComparisonGroupPickerSheet
import org.bonchhub.community.feature.schedule.ui.components.ComparisonPickerMarks
import org.bonchhub.community.feature.schedule.ui.components.GroupPickerSheet
import org.bonchhub.community.feature.schedule.ui.components.ScheduleDayPage
import org.bonchhub.community.feature.schedule.ui.components.ScheduleWeekBoard
import org.bonchhub.community.feature.schedule.ui.components.WeekPickerDialog
import org.bonchhub.community.feature.schedule.ui.components.WeekSelector
import org.bonchhub.community.navigation.AppLink
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.minutes

private val ATTENDANCE_TICK = 1.minutes

@Composable
fun ScheduleRoute(
    requestedDate: LocalDate?,
    onDateRequestHandled: () -> Unit,
    onOpenChanges: () -> Unit,
    onOpenTeacher: (Int) -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenMap: (String) -> Unit,
    onSignIn: () -> Unit,
    onOpenTask: (String) -> Unit,
    onNewTask: (String) -> Unit,
    onOpenAppLink: (AppLink) -> Unit,
    onEditGroupPost: (Long) -> Unit = {},
    viewModel: ScheduleViewModel = hiltViewModel(),
    changesViewModel: ScheduleChangesBadgeViewModel = hiltViewModel(),
    comparisonViewModel: ScheduleComparisonViewModel = hiltViewModel(),
    announcementsViewModel: AnnouncementsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val announcements by announcementsViewModel.uiState.collectAsStateWithLifecycle()
    val comparison by comparisonViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.selectedDate) { comparisonViewModel.onDateShown(uiState.selectedDate) }
    val groupPickerState by viewModel.groupPickerState.collectAsStateWithLifecycle()
    val unseenChanges by changesViewModel.unseenCount.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onScreenResumed()
        changesViewModel.onScreenResumed()
        comparisonViewModel.onScreenResumed()
        announcementsViewModel.onScreenResumed()
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                viewModel.onAttendanceTick()
                delay(ATTENDANCE_TICK)
            }
        }
    }

    ScheduleScreen(
        uiState = uiState,
        groupPickerState = groupPickerState,
        events = viewModel.events,
        requestedDate = requestedDate,
        onDateRequestHandled = onDateRequestHandled,
        unseenChanges = unseenChanges,
        onOpenChanges = onOpenChanges,
        onOpenTeacher = onOpenTeacher,
        onOpenCourse = onOpenCourse,
        onOpenMap = onOpenMap,
        onSignIn = onSignIn,
        onOpenTask = onOpenTask,
        onNewTask = onNewTask,
        onDateSelected = viewModel::onDateSelected,
        onGroupSelected = viewModel::onGroupSelected,
        onFavoriteToggled = viewModel::onFavoriteToggled,
        onLayoutSelected = viewModel::onLayoutSelected,
        onSearchQueryChanged = viewModel::onSearchQueryChanged,
        onRefresh = {
            viewModel.onRefresh()
            comparisonViewModel.onRefresh()
        },
        onRetryWeek = viewModel::onRetryWeek,
        comparison = comparison,
        comparisonActions = ComparisonActions(
            onToggleGroup = comparisonViewModel::onToggleGroup,
            onAddGroup = comparisonViewModel::onAddGroup,
            onRemoveGroup = comparisonViewModel::onRemoveGroup,
            onToggleHidden = comparisonViewModel::onToggleHidden,
            onRetry = comparisonViewModel::onRetryFailed,
            onEnd = comparisonViewModel::onEndComparison,
        ),
        announcements = announcements,
        onDismissAnnouncement = announcementsViewModel::onDismiss,
        onOpenAppLink = onOpenAppLink,
        onGroupRead = announcementsViewModel::onGroupRead,
        onEditGroupPost = onEditGroupPost,
    )
}

class ComparisonActions(
    val onToggleGroup: (StudyGroup) -> Unit = {},
    val onAddGroup: (StudyGroup) -> Unit = {},
    val onRemoveGroup: (String) -> Unit = {},
    val onToggleHidden: (String) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onEnd: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    uiState: ScheduleUiState,
    groupPickerState: GroupPickerUiState,
    events: Flow<ScheduleEvent>,
    requestedDate: LocalDate?,
    onDateRequestHandled: () -> Unit,
    unseenChanges: Int,
    onOpenChanges: () -> Unit,
    onOpenTeacher: (Int) -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenMap: (String) -> Unit,
    onSignIn: () -> Unit,
    onOpenTask: (String) -> Unit,
    onNewTask: (String) -> Unit,
    onDateSelected: (LocalDate) -> Unit,
    onGroupSelected: (StudyGroup) -> Unit,
    onFavoriteToggled: (StudyGroup) -> Unit,
    onLayoutSelected: (ScheduleLayout) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onRefresh: () -> Unit,
    onRetryWeek: (LocalDate) -> Unit,
    comparison: ComparisonUiState = ComparisonUiState(),
    comparisonActions: ComparisonActions = ComparisonActions(),
    announcements: AnnouncementsUiState = AnnouncementsUiState(),
    onDismissAnnouncement: () -> Unit = {},
    onOpenAppLink: (AppLink) -> Unit = {},
    onGroupRead: (Long) -> Unit = {},
    onEditGroupPost: (Long) -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var showGroupPicker by rememberSaveable { mutableStateOf(false) }
    var showWeekPicker by rememberSaveable { mutableStateOf(false) }
    var showComparisonSheet by rememberSaveable { mutableStateOf(false) }
    var showComparisonPicker by rememberSaveable { mutableStateOf(false) }
    var comparisonCandidate by remember { mutableStateOf<StudyGroup?>(null) }

    var openLessonId by rememberSaveable { mutableStateOf<String?>(null) }

    val dayPager = rememberScheduleDayPagerState(initialDate = uiState.selectedDate)
    val scope = rememberCoroutineScope()

    val isWeekLayout = uiState.layout == ScheduleLayout.WEEK

    val goToDate: (LocalDate) -> Unit = { date ->
        scope.launch { if (isWeekLayout) dayPager.jumpTo(date) else dayPager.goTo(date) }
    }

    val openDay: (LocalDate) -> Unit = { date ->
        scope.launch {
            dayPager.jumpTo(date)
            onLayoutSelected(ScheduleLayout.DAY)
        }
    }

    LaunchedEffect(requestedDate) {
        val date = requestedDate ?: return@LaunchedEffect
        dayPager.jumpTo(date)
        onDateRequestHandled()
    }

    LaunchedEffect(dayPager) {
        snapshotFlow { dayPager.targetDate }.collect { date -> onDateSelected(date) }
    }

    val haptics = LocalHaptics.current
    LaunchedEffect(dayPager, haptics) {
        snapshotFlow { dayPager.targetDate }.drop(1).collect { haptics.tick() }
    }

    val today by rememberUpdatedState(uiState.today)
    val weekLayout by rememberUpdatedState(isWeekLayout)
    ScrollToTopHandler(
        remember(dayPager) {
            ScrollToTopTarget {
                if (dayPager.targetDate == today) {
                    false
                } else {
                    if (weekLayout) dayPager.jumpTo(today) else dayPager.goTo(today)
                    true
                }
            }
        },
    )

    val networkMessage = stringResource(R.string.schedule_error_network)
    val unknownMessage = stringResource(R.string.schedule_error_unknown)

    LaunchedEffect(events) {
        events.collect { event ->
            when (event) {
                is ScheduleEvent.RefreshFailed -> snackbarHostState.showSnackbar(
                    when (event.error) {
                        ScheduleError.NETWORK -> networkMessage
                        ScheduleError.UNKNOWN -> unknownMessage
                    },
                )
            }
        }
    }

    LaunchedEffect(uiState.needsGroupSelection) {
        if (uiState.needsGroupSelection) showGroupPicker = true
    }

    val winter = LocalWinterWeather.current
    val density = LocalDensity.current
    val driftLine = remember { mutableFloatStateOf(Float.NaN) }
    var screen by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var stripWidth by remember { mutableIntStateOf(0) }
    val shownWeek = remember { arrayOf(uiState.weekStart) }
    LaunchedEffect(uiState.weekStart) {
        val previous = shownWeek[0]
        shownWeek[0] = uiState.weekStart
        if (uiState.weekStart != previous) winter?.gust(towardStart = uiState.weekStart > previous)
    }
    val isWinter = winter?.isWinter == true
    val headerColor = MaterialTheme.colorScheme.surfaceContainer.let { if (isWinter) it.copy(alpha = 0f) else it }

    WinterScaffold(
        mood = WinterMood.SCENE,
        groundY = { driftLine.floatValue },
        modifier = Modifier.onPlaced { screen = it },
        topBar = {
            ScheduleTopBar(
                containerColor = headerColor,
                groupName = uiState.selectedGroup?.name,
                unseenChanges = unseenChanges,
                layout = uiState.layout,
                onGroupClick = { showGroupPicker = true },
                onOpenChanges = onOpenChanges,
                onLayoutSelected = { layout ->
                    haptics.toggle(layout == ScheduleLayout.WEEK)
                    onLayoutSelected(layout)
                },
                onPickWeekClick = { showWeekPicker = true },
                comparison = comparison,
                onComparisonClick = {
                    if (comparison.isActive) showComparisonSheet = true else showComparisonPicker = true
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
        ) {
            Surface(
                color = headerColor,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { strip ->
                        stripWidth = strip.size.width
                        screen?.takeIf { it.isAttached }?.let {
                            driftLine.floatValue = it.localPositionOf(strip, Offset(0f, strip.size.height.toFloat())).y.roundToInt().toFloat()
                        }
                    },
            ) {
                val commonBreakDays = remember(uiState.weekStart, uiState.window, comparison) {
                    uiState.weekStart.studyWeekDates()
                        .filter { date ->
                            comparison.summaryFor(date, uiState.contentFor(date).lessons)?.windows?.isNotEmpty() == true
                        }
                        .toSet()
                }
                WeekSelector(
                    commonBreakDays = commonBreakDays,
                    weekStart = uiState.weekStart,
                    caption = remember(uiState.weekStart) { WeekCaption.of(uiState.weekStart) },
                    chips = uiState.weekChips,
                    selectionOffset = dayPager::selectionOffsetWithin,
                    onDaySelected = { date ->
                        winter?.puffOffDay(
                            index = ChronoUnit.DAYS.between(uiState.weekStart, date).toInt(),
                            stripWidth = with(density) { stripWidth.toDp() },
                            stripBottom = with(density) { driftLine.floatValue.toDp() },
                        )
                        if (isWeekLayout) openDay(date) else goToDate(date)
                    },
                    onPreviousWeek = { goToDate(uiState.selectedDate.minusWeeks(1)) },
                    onNextWeek = { goToDate(uiState.selectedDate.plusWeeks(1)) },
                    onWeekRangeClick = { showWeekPicker = true },
                    modifier = Modifier.wrapContentWidth().widthIn(max = MaxContentWidth),
                )
            }

            AnnouncementBannerHost(
                state = announcements,
                onDismiss = onDismissAnnouncement,
                onOpenAppLink = onOpenAppLink,
                onGroupRead = onGroupRead,
                onEditGroupPost = onEditGroupPost,
                onOpenDay = goToDate,
                onMessage = { text -> scope.launch { snackbarHostState.showSnackbar(text) } },
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .widthIn(max = MaxContentWidth),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp),
            )

            if (uiState.needsGroupSelection) {
                NoGroupState(
                    onChooseGroup = { showGroupPicker = true },
                    modifier = Modifier.weight(1f),
                )
            } else if (isWeekLayout) {
                ScheduleWeek(
                    uiState = uiState,
                    comparison = comparison,
                    onOpenDay = openDay,
                    onLessonClick = { openLessonId = it.id },
                    onPreviousWeek = { goToDate(uiState.selectedDate.minusWeeks(1)) },
                    onNextWeek = { goToDate(uiState.selectedDate.plusWeeks(1)) },
                    onRefresh = onRefresh,
                    onRetryWeek = onRetryWeek,
                    modifier = Modifier.weight(1f),
                )
            } else {
                SchedulePager(
                    uiState = uiState,
                    comparison = comparison,
                    dayPager = dayPager,
                    onLessonClick = { openLessonId = it.id },
                    onRefresh = onRefresh,
                    onRetryWeek = onRetryWeek,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    openLessonId?.let { lessonId ->
        val seed = remember(lessonId, uiState.window) { uiState.findLesson(lessonId) }
        LessonDetailSheet(
            lessonId = lessonId,
            seed = seed,
            concurrent = remember(seed, comparison) { seed?.let(comparison::concurrentFor) },
            colorIndexOf = { id -> comparison.group(id)?.colorIndex ?: 0 },
            onDismiss = { openLessonId = null },
            onOpenTeacher = onOpenTeacher,
            onOpenCourse = onOpenCourse,
            onOpenMap = onOpenMap,
            onSignIn = onSignIn,
            onOpenTask = onOpenTask,
            onNewTask = onNewTask,
        )
    }

    if (showGroupPicker) {
        GroupPickerSheet(
            state = groupPickerState,
            onQueryChange = onSearchQueryChanged,
            onFavoriteToggled = onFavoriteToggled,
            onGroupSelected = { group ->
                onGroupSelected(group)
                onSearchQueryChanged("")
                showGroupPicker = false
            },
            onDismiss = { showGroupPicker = false },
            onGroupLongPress = if (uiState.selectedGroup == null) {
                null
            } else {
                { group -> if (group.id != uiState.selectedGroup.id) comparisonCandidate = group }
            },
        )
    }

    comparisonCandidate?.let { group ->
        val isCompared = comparison.group(group.id) != null
        BonchActionSheet(
            title = group.name,
            actions = listOf(
                if (isCompared) {
                    BonchAction(
                        icon = BonchIcons.LayersOutline,
                        label = stringResource(R.string.comparison_remove),
                        onClick = {
                            comparisonActions.onRemoveGroup(group.id)
                            comparisonCandidate = null
                        },
                    )
                } else {
                    BonchAction(
                        icon = BonchIcons.Layers,
                        label = stringResource(R.string.comparison_compare_with_mine),
                        enabled = !comparison.isFull,
                        detail = if (comparison.isFull) {
                            stringResource(R.string.comparison_picker_full, comparison.groups.size, COMPARISON_GROUP_LIMIT)
                        } else {
                            null
                        },
                        onClick = {
                            comparisonActions.onAddGroup(group)
                            comparisonCandidate = null
                            onSearchQueryChanged("")
                            showGroupPicker = false
                        },
                    )
                },
            ),
            onDismiss = { comparisonCandidate = null },
        )
    }

    if (showComparisonSheet && comparison.isActive) {
        ComparisonSheet(
            state = comparison,
            onToggleHidden = comparisonActions.onToggleHidden,
            onEditGroups = {
                showComparisonSheet = false
                showComparisonPicker = true
            },
            onRetry = {
                comparisonActions.onRetry()
                showComparisonSheet = false
            },
            onEnd = {
                comparisonActions.onEnd()
                showComparisonSheet = false
            },
            onDismiss = { showComparisonSheet = false },
        )
    }

    if (showComparisonPicker) {
        ComparisonGroupPickerSheet(
            state = groupPickerState,
            marks = ComparisonPickerMarks(
                compared = comparison.groups.map { it.id },
                ownGroupId = uiState.selectedGroup?.id,
                limit = COMPARISON_GROUP_LIMIT,
            ),
            onQueryChange = onSearchQueryChanged,
            onToggleGroup = comparisonActions.onToggleGroup,
            onDismiss = {
                onSearchQueryChanged("")
                showComparisonPicker = false
            },
        )
    }

    if (showWeekPicker) {
        WeekPickerDialog(
            initialDate = uiState.selectedDate,
            onDateSelected = goToDate,
            onDismiss = { showWeekPicker = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SchedulePager(
    uiState: ScheduleUiState,
    comparison: ComparisonUiState,
    dayPager: ScheduleDayPagerState,
    onLessonClick: (Lesson) -> Unit,
    onRefresh: () -> Unit,
    onRetryWeek: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHaptics.current
    val winter = LocalWinterWeather.current

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = {
            haptics.threshold()
            winter?.shakeGround()
            onRefresh()
        },
        modifier = modifier.fillMaxSize(),
    ) {
        HorizontalPager(
            state = dayPager.pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val date = dayPager.dateAt(page)
            val content = uiState.contentFor(date)
            val slots = remember(date, content.lessons, comparison) { comparison.slotsFor(date, content.lessons) }
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                ScheduleDayPage(
                    comparisonSlots = slots,
                    comparison = comparison,
                    now = uiState.now,
                    content = content,
                    nextLessonId = uiState.nextLessonId,
                    lessonPhases = uiState.lessonPhases,
                    notedLessonIds = uiState.notedLessonIds,
                    attendanceBadges = uiState.attendanceBadges,
                    courseStandings = uiState.courseStandings,
                    taskBadges = uiState.taskBadges,
                    onLessonClick = onLessonClick,
                    onRetry = { onRetryWeek(date.startOfStudyWeek()) },
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = 12.dp,
                        bottom = 24.dp,
                    ),
                    modifier = Modifier.widthIn(max = MaxContentWidth),
                )
            }
        }
    }
}

private fun WinterWeather.puffOffDay(index: Int, stripWidth: Dp, stripBottom: Dp) {
    val width = minOf(stripWidth, MaxContentWidth)
    if (width <= 0.dp || stripBottom.value.isNaN()) return
    val cell = width / STUDY_DAYS_PER_WEEK
    puff(
        x = ((stripWidth - width) / 2 + cell * (index + 0.5f)).value,
        y = (stripBottom - DayCellFoot).value,
        spread = (cell * 0.8f).value,
    )
}

private val DayCellFoot = 12.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleWeek(
    uiState: ScheduleUiState,
    comparison: ComparisonUiState,
    onOpenDay: (LocalDate) -> Unit,
    onLessonClick: (Lesson) -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onRefresh: () -> Unit,
    onRetryWeek: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHaptics.current
    val winter = LocalWinterWeather.current

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = {
            haptics.threshold()
            winter?.shakeGround()
            onRefresh()
        },
        modifier = modifier.fillMaxSize(),
    ) {
        AnimatedContent(
            targetState = uiState.weekStart,
            transitionSpec = {
                val direction = if (targetState > initialState) SlideDirection.Left else SlideDirection.Right
                (slideIntoContainer(direction, BonchMotion.Slide) + fadeIn(BonchMotion.Effects))
                    .togetherWith(slideOutOfContainer(direction, BonchMotion.Slide) + fadeOut(BonchMotion.Effects))
            },
            contentAlignment = Alignment.TopCenter,
            label = "schedule-week",
        ) { weekStart ->
            val days = remember(weekStart, uiState.window) {
                weekStart.studyWeekDates().map(uiState::contentFor)
            }
            val compared = remember(days, comparison) {
                days.mapNotNull { day -> comparison.summaryFor(day.date, day.lessons)?.let { day.date to it } }.toMap()
            }
            ScheduleWeekBoard(
                comparison = compared,
                days = days,
                today = uiState.today,
                nextLessonId = uiState.nextLessonId,
                lessonPhases = uiState.lessonPhases,
                notedLessonIds = uiState.notedLessonIds,
                attendanceBadges = uiState.attendanceBadges,
                onOpenDay = onOpenDay,
                onLessonClick = onLessonClick,
                onPreviousWeek = onPreviousWeek,
                onNextWeek = onNextWeek,
                onRetry = { onRetryWeek(weekStart) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleTopBar(
    containerColor: Color,
    groupName: String?,
    unseenChanges: Int,
    layout: ScheduleLayout,
    onGroupClick: () -> Unit,
    onOpenChanges: () -> Unit,
    onLayoutSelected: (ScheduleLayout) -> Unit,
    onPickWeekClick: () -> Unit,
    comparison: ComparisonUiState,
    onComparisonClick: () -> Unit,
) {
    TopAppBar(
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable(onClick = onGroupClick)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
                Text(
                    text = groupName ?: stringResource(R.string.schedule_choose_group),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = stringResource(R.string.schedule_change_group),
                )
            }
        },
        actions = {
            if (groupName != null) {
                ChangesAction(unseenChanges = unseenChanges, onClick = onOpenChanges)
                ComparisonAction(state = comparison, onClick = onComparisonClick)
                LayoutAction(layout = layout, onLayoutSelected = onLayoutSelected)
            } else {
                IconButton(onClick = onPickWeekClick) {
                    Icon(
                        imageVector = Icons.Default.DateRange,
                        contentDescription = stringResource(R.string.schedule_pick_week),
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = containerColor,
        ),
    )
}

@Composable
private fun ChangesAction(unseenChanges: Int, onClick: () -> Unit) {
    val badgeDescription = scheduleChangesBadgeDescription(unseenChanges)

    IconButton(onClick = onClick) {
        BadgedBox(
            badge = {
                if (unseenChanges > 0) {
                    Badge(modifier = Modifier.semantics { contentDescription = badgeDescription }) {
                        Text(
                            text = if (unseenChanges > MaxBadgeCount) {
                                "$MaxBadgeCount+"
                            } else {
                                unseenChanges.toString()
                            },
                        )
                    }
                }
            },
        ) {
            Icon(
                imageVector = BonchIcons.History,
                contentDescription = stringResource(R.string.schedule_changes_action),
            )
        }
    }
}

@Composable
private fun LayoutAction(layout: ScheduleLayout, onLayoutSelected: (ScheduleLayout) -> Unit) {
    val isWeek = layout == ScheduleLayout.WEEK
    FilterChip(
        selected = isWeek,
        onClick = { onLayoutSelected(if (isWeek) ScheduleLayout.DAY else ScheduleLayout.WEEK) },
        label = { Text(stringResource(R.string.schedule_layout_week), maxLines = 1) },
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

private const val MaxBadgeCount = 99

@Composable
private fun NoGroupState(
    onChooseGroup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Default.DateRange,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.schedule_no_group_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.schedule_no_group_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onChooseGroup) {
            Text(stringResource(R.string.schedule_choose_group))
        }
    }
}
