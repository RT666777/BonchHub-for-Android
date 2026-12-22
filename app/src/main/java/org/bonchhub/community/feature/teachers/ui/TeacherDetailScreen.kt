package org.bonchhub.community.feature.teachers.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchNoticeSheet
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.bonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.ErrorState
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.RatingStars
import org.bonchhub.community.core.designsystem.component.RatingValue
import org.bonchhub.community.core.designsystem.component.SectionSkeleton
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.designsystem.component.rememberSettled
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.ui.formatDayHeading
import org.bonchhub.community.core.ui.formatFullDate
import org.bonchhub.community.core.ui.waitText
import org.bonchhub.community.feature.teachers.data.TeacherDetails
import org.bonchhub.community.feature.username.ui.MentionText
import org.bonchhub.community.feature.teachers.domain.TeacherDepartment
import org.bonchhub.community.feature.teachers.domain.TeacherLesson
import org.bonchhub.community.feature.teachers.domain.TeacherProfile
import org.bonchhub.community.feature.teachers.domain.TeacherReview
import org.bonchhub.community.feature.teachers.ui.components.ReviewComposerSheet
import org.bonchhub.community.feature.teachers.ui.components.TeacherLessonRow
import org.bonchhub.community.feature.teachers.ui.components.TeacherContactActions
import org.bonchhub.community.feature.teachers.ui.components.TeacherLessonSheet
import org.bonchhub.community.feature.users.ui.components.AvatarViewer
import org.bonchhub.community.feature.teachertags.ui.TeacherTagsController
import org.bonchhub.community.feature.teachertags.ui.TeacherTagsEvents
import org.bonchhub.community.feature.teachertags.ui.TeacherTagsOverlays
import org.bonchhub.community.feature.teachertags.ui.TeacherTagsSection
import org.bonchhub.community.feature.teachertags.ui.TeacherTagsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import org.bonchhub.community.core.designsystem.component.BonchBadge
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.feature.teachers.domain.ReviewContent
import org.bonchhub.community.feature.teachers.ui.components.reviewRefusalMessage
import org.bonchhub.community.feature.teachers.domain.TeacherSummaryBlock
import org.bonchhub.community.feature.teachers.ui.components.TeacherSummarySection
import java.time.LocalDate

@Composable
fun TeacherDetailRoute(
    onBack: () -> Unit,
    onOpenMap: (String) -> Unit,
    onSignIn: () -> Unit,
    onOpenThread: (String) -> Unit,
    onComposeLetter: (String) -> Unit,
    onOpenGroupFiles: (String) -> Unit,
    viewModel: TeacherDetailViewModel = hiltViewModel(),
    contactViewModel: TeacherContactViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val contact by contactViewModel.state.collectAsStateWithLifecycle()
    var askingToSignIn by rememberSaveable { mutableStateOf(false) }
    val tags by viewModel.tags.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val tagsListSnackbarHostState = remember { SnackbarHostState() }
    TeacherTagsEvents(viewModel.tags.events) {
        if (tags.list != null) tagsListSnackbarHostState else snackbarHostState
    }

    val sheetSnackbarHostState = remember { SnackbarHostState() }

    val resources = LocalResources.current
    val submitted = stringResource(R.string.teacher_review_submitted)
    val saved = stringResource(R.string.teacher_review_saved)
    val deleted = stringResource(R.string.teacher_review_deleted)
    val photoSent = stringResource(R.string.lesson_photo_sent)
    val photoRejected = stringResource(R.string.lesson_photo_rejected)
    val photoFailed = stringResource(R.string.lesson_photo_failed)
    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            val message = when (event) {
                TeacherDetailEvent.ReviewPublished -> submitted
                TeacherDetailEvent.ReviewSaved -> saved
                TeacherDetailEvent.ReviewDeleted -> deleted
                is TeacherDetailEvent.ReviewRefused -> resources.reviewRefusalMessage(event.refusal, event.now)
                TeacherDetailEvent.PhotoSent -> photoSent
                TeacherDetailEvent.PhotoRejected -> photoRejected
                TeacherDetailEvent.PhotoFailed -> photoFailed
            }
            val host = when (event) {
                TeacherDetailEvent.PhotoSent,
                TeacherDetailEvent.PhotoRejected,
                TeacherDetailEvent.PhotoFailed,
                -> if (uiState.openLesson != null) sheetSnackbarHostState else snackbarHostState

                else -> snackbarHostState
            }
            host.showSnackbar(message)
        }
    }

    val contactUnavailable = stringResource(R.string.teacher_contact_unavailable)
    val contactCheckFailed = stringResource(R.string.teacher_contact_check_failed)
    LaunchedEffect(contactViewModel) {
        contactViewModel.events.collect { event ->
            when (event) {
                is TeacherContactEvent.OpenThread -> onOpenThread(event.threadId)
                is TeacherContactEvent.Compose -> onComposeLetter(event.recipientId)
                TeacherContactEvent.Unavailable -> snackbarHostState.showSnackbar(contactUnavailable)
                TeacherContactEvent.CheckFailed -> snackbarHostState.showSnackbar(contactCheckFailed)
            }
        }
    }

    TeacherDetailScreen(
        uiState = uiState,
        contactActions = {
            TeacherContactActions(
                state = contact,
                onWrite = {
                    when (contact.isSignedIn) {
                        true -> contactViewModel.onWrite()
                        false -> askingToSignIn = true
                        null -> Unit
                    }
                },
                onFiles = {
                    when (contact.isSignedIn) {
                        true -> onOpenGroupFiles(contact.fullName.orEmpty())
                        false -> askingToSignIn = true
                        null -> Unit
                    }
                },
            )
        },
        tags = tags,
        tagsController = viewModel.tags,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onTabSelected = viewModel::onTabSelected,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
        onWriteReview = viewModel::onWriteReview,
        onEditReview = viewModel::onEditReview,
        onDeleteReview = viewModel::onDeleteReview,
        onComposerSubmitted = viewModel::onComposerSubmitted,
        onComposerDismissed = viewModel::onComposerDismissed,
        sheetSnackbarHostState = sheetSnackbarHostState,
        onOpenLesson = viewModel::onLessonOpened,
        onCloseLesson = viewModel::onLessonClosed,
        onPhotoPicked = viewModel::onPhotoPicked,
        onOpenMap = { viewModel.mapPlaceId()?.let(onOpenMap) },
    )

    TeacherTagsOverlays(
        state = tags,
        controller = viewModel.tags,
        listSnackbarHostState = tagsListSnackbarHostState,
        onSignIn = onSignIn,
    )

    if (askingToSignIn) {
        BonchNoticeSheet(
            icon = Icons.Default.Person,
            title = stringResource(R.string.teacher_contact_sign_in_title),
            body = stringResource(R.string.teacher_contact_sign_in_body),
            primaryLabel = stringResource(R.string.teacher_contact_sign_in),
            onPrimary = {
                askingToSignIn = false
                onSignIn()
            },
            secondaryLabel = stringResource(R.string.teacher_contact_not_now),
            onDismiss = { askingToSignIn = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeacherDetailScreen(
    uiState: TeacherDetailUiState,
    contactActions: @Composable () -> Unit,
    tags: TeacherTagsState,
    tagsController: TeacherTagsController,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onTabSelected: (TeacherTab) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onWriteReview: () -> Unit,
    onEditReview: () -> Unit,
    onDeleteReview: () -> Unit,
    onComposerSubmitted: (ReviewContent) -> Unit,
    onComposerDismissed: () -> Unit,
    sheetSnackbarHostState: SnackbarHostState,
    onOpenLesson: (String) -> Unit,
    onCloseLesson: () -> Unit,
    onPhotoPicked: (Uri) -> Unit,
    onOpenMap: () -> Unit,
) {
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    val ownReview = uiState.ownReview
    var viewingPhoto by rememberSaveable { mutableStateOf(false) }
    val details = uiState.details
    val listState = rememberLazyListState()

    val settled = rememberSettled()

    DetailScaffold(
        title = stringResource(R.string.teacher_title),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        actions = {
            if (details != null && uiState.canWriteReview) {
                if (ownReview.review == null) {
                    IconButton(onClick = onWriteReview, enabled = !ownReview.isWriting) {
                        Icon(
                            imageVector = Icons.Default.Create,
                            contentDescription = stringResource(R.string.teacher_write_review),
                        )
                    }
                } else {
                    OwnReviewMenu(
                        state = ownReview,
                        onEdit = onEditReview,
                        onDelete = { confirmingDelete = true },
                    )
                }
            }
        },
    ) { padding ->
        ScrollToTopHandler(listState)

        PullToRefreshBox(
            isRefreshing = uiState.status.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            CenteredContent {
                when {
                    details == null && uiState.status.hasFailed -> LazyColumn(Modifier.fillMaxSize()) {
                        item {
                            Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                                ErrorState(error = uiState.status.error!!, onRetry = onRetry)
                            }
                        }
                    }

                    details == null && !settled -> Box(Modifier.fillMaxSize())

                    details == null -> SectionSkeleton()

                    else -> TeacherDetailContent(
                        uiState = uiState,
                        details = details,
                        tags = tags,
                        tagsController = tagsController,
                        listState = listState,
                        onTabSelected = onTabSelected,
                        onOpenLesson = onOpenLesson,
                        onOpenPhoto = { viewingPhoto = true },
                        onWriteReview = onWriteReview,
                        onEditReview = onEditReview,
                        onDeleteReview = { confirmingDelete = true },
                        contactActions = contactActions,
                    )
                }
            }
        }
    }

    uiState.openLesson?.let { lesson ->
        TeacherLessonSheet(
            lesson = lesson,
            photos = uiState.room.photos,
            canAddPhoto = uiState.canWriteReview,
            isUploadingPhoto = uiState.room.isUploading,
            photoSubmitted = uiState.room.submitted,
            canOpenMap = uiState.room.isOnTheMap,
            snackbarHostState = sheetSnackbarHostState,
            onAddPhoto = onPhotoPicked,
            onOpenMap = onOpenMap,
            onDismiss = onCloseLesson,
        )
    }

    details?.profile?.avatarUrl?.let { avatarUrl ->
        if (viewingPhoto) {
            AvatarViewer(photoUrl = avatarUrl, onDismiss = { viewingPhoto = false })
        }
    }

    val composer = uiState.composer
    if (composer != null && details != null) {
        ReviewComposerSheet(
            teacherName = details.profile.fullName,
            mode = composer.mode,
            editsLeft = ownReview.limits.editsLeft.takeIf { ownReview.limits.editsPerDay > 0 },
            refusal = composer.refusal?.let { LocalResources.current.reviewRefusalMessage(it, ownReview.now) },
            isSubmitting = ownReview.isWriting,
            onSubmit = onComposerSubmitted,
            onDismiss = onComposerDismissed,
        )
    }

    if (confirmingDelete && ownReview.review != null) {
        BonchConfirmSheet(
            icon = Icons.Default.Delete,
            title = stringResource(R.string.teacher_review_delete_title),
            body = pluralStringResource(
                R.plurals.teacher_review_delete_body,
                ownReview.limits.recreateCooldownHours,
                ownReview.limits.recreateCooldownHours,
            ),
            confirmLabel = stringResource(R.string.teacher_review_delete),
            isDestructive = true,
            onConfirm = {
                confirmingDelete = false
                onDeleteReview()
            },
            onDismiss = { confirmingDelete = false },
        )
    }
}

@Composable
private fun OwnReviewMenu(state: OwnReviewState, onEdit: () -> Unit, onDelete: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val resources = LocalResources.current

    IconButton(onClick = { expanded = true }, enabled = !state.isWriting) {
        Icon(
            imageVector = Icons.Default.Edit,
            contentDescription = stringResource(R.string.teacher_review_mine),
        )
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        val allowance = when {
            !state.canEdit -> state.limits.editAvailableAt?.let {
                stringResource(R.string.teacher_review_edit_next, resources.waitText(it, state.now))
            }
            state.limits.editsPerDay > 0 -> pluralStringResource(
                R.plurals.teacher_review_edits_left,
                state.limits.editsLeft,
                state.limits.editsLeft,
            )
            else -> null
        }
        DropdownMenuItem(
            text = {
                Column {
                    Text(stringResource(R.string.teacher_review_edit))
                    if (allowance != null) {
                        Text(
                            text = allowance,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
            onClick = {
                expanded = false
                onEdit()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.teacher_review_delete), color = MaterialTheme.colorScheme.error) },
            leadingIcon = {
                Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            },
            onClick = {
                expanded = false
                onDelete()
            },
        )
    }
}

@Composable
private fun TeacherDetailContent(
    uiState: TeacherDetailUiState,
    details: TeacherDetails,
    tags: TeacherTagsState,
    tagsController: TeacherTagsController,
    listState: LazyListState,
    onTabSelected: (TeacherTab) -> Unit,
    onOpenLesson: (String) -> Unit,
    onOpenPhoto: () -> Unit,
    onWriteReview: () -> Unit,
    onEditReview: () -> Unit,
    onDeleteReview: () -> Unit,
    contactActions: @Composable () -> Unit,
) {
    val days = rememberLessonDays(uiState.lessons)

    LazyColumn(
        state = listState,
        modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp),
    ) {
        item(key = "profile") { TeacherCard(profile = details.profile, onOpenPhoto = onOpenPhoto) }

        item(key = "contact") { contactActions() }

        item(key = "tags") {
            TeacherTagsSection(teacherId = details.profile.id, state = tags, controller = tagsController)
        }

        if (uiState.summary != TeacherSummaryBlock.Hidden) {
            item(key = "summary") {
                val own = uiState.ownReview
                TeacherSummarySection(
                    block = uiState.summary,
                    today = uiState.today,
                    onWriteReview = onWriteReview.takeIf {
                        uiState.canWriteReview && own.isKnown && own.review == null && !own.isWriting
                    },
                )
            }
        }

        details.profile.about?.takeIf { it.isNotBlank() }?.let { about ->
            item(key = "about") { AboutSection(about = about) }
        }

        if (details.profile.subjects.isNotEmpty()) {
            item(key = "subjects") { SubjectsSection(subjects = details.profile.subjects) }
        }

        if (details.profile.phone != null || details.profile.email != null) {
            item(key = "contacts") { ContactSection(profile = details.profile) }
        }

        item(key = "tabs") {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
            ) {
                TeacherTab.entries.forEachIndexed { index, tab ->
                    SegmentedButton(
                        selected = uiState.tab == tab,
                        onClick = { onTabSelected(tab) },
                        shape = SegmentedButtonDefaults.itemShape(index, TeacherTab.entries.size),
                    ) {
                        Text(
                            when (tab) {
                                TeacherTab.REVIEWS -> stringResource(R.string.teacher_tab_reviews)
                                TeacherTab.LESSONS -> stringResource(R.string.teacher_tab_lessons)
                            },
                        )
                    }
                }
            }
        }

        when (uiState.tab) {
            TeacherTab.REVIEWS -> reviewsTab(
                reviews = uiState.reviews,
                own = uiState.ownReview,
                onEditReview = onEditReview,
                onDeleteReview = onDeleteReview,
            )
            TeacherTab.LESSONS -> lessonsTab(uiState.lessons, days, onOpenLesson)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.reviewsTab(
    reviews: List<TeacherReview>,
    own: OwnReviewState,
    onEditReview: () -> Unit,
    onDeleteReview: () -> Unit,
) {
    if (reviews.isEmpty()) {
        item(key = "no-reviews") {
            EmptyTabMessage(
                titleRes = R.string.teacher_no_reviews_title,
                bodyRes = R.string.teacher_no_reviews_body,
            )
        }
    } else {
        item(key = "reviews") {
            BonchListSection(
                items = reviews,
                modifier = Modifier.padding(top = 12.dp),
            ) { review, shape ->
                if (review.id == own.review?.id) {
                    ReviewCard(
                        review = review,
                        shape = shape,
                        own = OwnReviewActions(
                            isWriting = own.isWriting,
                            onEdit = onEditReview,
                            onDelete = onDeleteReview,
                        ),
                    )
                } else {
                    ReviewCard(review = review, shape = shape)
                }
            }
        }
    }
}

@Immutable
private data class TeacherLessonDay(
    val date: LocalDate,
    val heading: String,
    val pairCount: String,
    val lessons: List<TeacherLesson>,
)

@Composable
private fun rememberLessonDays(lessons: List<TeacherLesson>?): List<TeacherLessonDay> {
    val resources = LocalResources.current
    return remember(lessons, resources) {
        lessons.orEmpty().groupBy { it.date }.map { (date, dayLessons) ->
            TeacherLessonDay(
                date = date,
                heading = formatDayHeading(date),
                pairCount = resources.getQuantityString(
                    R.plurals.pairs,
                    dayLessons.size,
                    dayLessons.size,
                ),
                lessons = dayLessons,
            )
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.lessonsTab(
    lessons: List<TeacherLesson>?,
    days: List<TeacherLessonDay>,
    onOpenLesson: (String) -> Unit,
) {
    when {
        lessons == null -> item(key = "lessons-loading") {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }

        lessons.isEmpty() -> item(key = "no-lessons") {
            EmptyTabMessage(
                titleRes = R.string.teacher_no_lessons_title,
                bodyRes = R.string.teacher_no_lessons_body,
            )
        }

        else -> {
            days.forEach { day ->
                bonchListSection(
                    items = day.lessons,
                    sectionKey = "day-${day.date}",
                    key = { it.id },
                    header = day.heading,
                    headerTrailing = day.pairCount,
                ) { lesson, shape ->
                    TeacherLessonRow(
                        lesson = lesson,
                        shape = shape,
                        onClick = { onOpenLesson(lesson.id) },
                    )
                }
            }
            item(key = "lessons-note") {
                BonchSectionFooter(text = stringResource(R.string.teacher_lessons_note))
            }
        }
    }
}

@Composable
private fun EmptyTabMessage(titleRes: Int, bodyRes: Int) {
    MessageState(
        icon = BonchIcons.People,
        title = stringResource(titleRes),
        body = stringResource(bodyRes),
        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
    )
}

@Composable
private fun TeacherCard(profile: TeacherProfile, onOpenPhoto: () -> Unit) {
    BonchListRow(
        shape = BonchListDefaults.RowShape,
        modifier = Modifier.padding(top = 8.dp),
        contentPadding = PaddingValues(16.dp),
    ) {
        val avatarModifier = if (profile.avatarUrl != null) {
            Modifier.clip(CircleShape).clickable(onClick = onOpenPhoto)
        } else {
            Modifier
        }
        BonchAvatar(
            name = profile.fullName,
            size = 56.dp,
            photoUrl = profile.avatarUrl,
            modifier = avatarModifier,
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = profile.fullName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val department = remember(profile.department) { TeacherDepartment.of(profile.department) }
            if (department != null) {
                Text(
                    text = department.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            RatingValue(
                rating = profile.rating.takeUnless { profile.isUnrated },
                textStyle = MaterialTheme.typography.titleMedium,
                starSize = 17.dp,
            )
            Text(
                text = if (profile.isUnrated) {
                    stringResource(R.string.teachers_no_reviews)
                } else {
                    pluralStringResource(R.plurals.reviews, profile.reviewCount, profile.reviewCount)
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AboutSection(about: String) {
    val clamp = rememberClampState()
    val canExpand = clamp.expanded || clamp.isClipped

    BonchListSection(
        header = stringResource(R.string.teacher_about),
        modifier = Modifier.animateContentSize(BonchMotion.Expand),
    ) {
        BonchListRow(
            shape = BonchListDefaults.rowShape(0, if (canExpand) 2 else 1),
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(
                text = about,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = clamp.maxLines(AboutCollapsedLines),
                overflow = TextOverflow.Ellipsis,
                onTextLayout = clamp.onTextLayout,
                modifier = Modifier.weight(1f),
            )
        }

        if (canExpand) {
            ExpandRow(
                shape = BonchListDefaults.rowShape(1, 2),
                label = stringResource(
                    if (clamp.expanded) {
                        R.string.teacher_collapse
                    } else {
                        R.string.teacher_show_all
                    },
                ),
                expanded = clamp.expanded,
                onClick = clamp.onClick,
            )
        }
    }
}

@Composable
private fun SubjectsSection(subjects: List<String>) {
    val clamp = rememberClampState()
    val visible = if (clamp.expanded) subjects else subjects.take(SubjectsCollapsed)
    val hidden = subjects.size - visible.size
    val canExpand = clamp.expanded || hidden > 0 || clamp.isClipped
    val rowCount = visible.size + if (canExpand) 1 else 0

    BonchListSection(
        header = stringResource(R.string.teacher_subjects),
        modifier = Modifier.animateContentSize(BonchMotion.Expand),
    ) {
        visible.forEachIndexed { index, subject ->
            BonchListRow(
                shape = BonchListDefaults.rowShape(index, rowCount),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    text = subject,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = clamp.maxLines(SubjectCollapsedLines),
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = clamp.onTextLayout,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (canExpand) {
            ExpandRow(
                shape = BonchListDefaults.rowShape(rowCount - 1, rowCount),
                label = when {
                    clamp.expanded -> stringResource(R.string.teacher_collapse)
                    hidden > 0 -> pluralStringResource(R.plurals.subjects_more, hidden, hidden)
                    else -> stringResource(R.string.teacher_show_all)
                },
                expanded = clamp.expanded,
                onClick = clamp.onClick,
            )
        }
    }
}

@Composable
private fun ExpandRow(shape: Shape, label: String, expanded: Boolean, onClick: () -> Unit) {
    BonchListRow(
        shape = shape,
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = if (expanded) {
                Icons.Default.KeyboardArrowUp
            } else {
                Icons.Default.KeyboardArrowDown
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

@Stable
private class ClampState {
    var expanded by mutableStateOf(false)
        private set
    var isClipped by mutableStateOf(false)
        private set

    val onClick: () -> Unit = { expanded = !expanded }

    val onTextLayout: (TextLayoutResult) -> Unit = { result ->
        if (!expanded && result.hasVisualOverflow) isClipped = true
    }

    fun maxLines(collapsed: Int): Int = if (expanded) Int.MAX_VALUE else collapsed
}

@Composable
private fun rememberClampState(): ClampState = remember { ClampState() }

private const val SubjectCollapsedLines = 2

private const val AboutCollapsedLines = 6

private const val SubjectsCollapsed = 4

@Composable
private fun ContactSection(profile: TeacherProfile) {
    val context = LocalContext.current
    val palette = LocalAccentPalette.current
    val contacts = listOfNotNull(
        profile.phone?.let { Triple(R.string.teacher_phone, it, "tel:") },
        profile.email?.let { Triple(R.string.teacher_email, it, "mailto:") },
    )

    BonchListSection(
        items = contacts,
        header = stringResource(R.string.teacher_contacts),
    ) { (labelRes, value, scheme), shape ->
        val isPhone = scheme == "tel:"
        BonchListRow(
            shape = shape,
            onClick = {
                val intent = android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    "$scheme${if (isPhone) value.filter { it.isDigit() || it == '+' } else value}"
                        .toUri(),
                )
                runCatching { context.startActivity(intent) }
            },
        ) {
            BonchRowIcon(
                icon = if (isPhone) Icons.Default.Phone else Icons.Default.Email,
                container = if (isPhone) palette.green.container else palette.blue.container,
                tint = if (isPhone) palette.green.onContainer else palette.blue.onContainer,
            )
            Spacer(Modifier.width(14.dp))
            BonchRowText(title = value, subtitle = stringResource(labelRes), titleMaxLines = 1)
        }
    }
}

@Immutable
private class OwnReviewActions(
    val isWriting: Boolean,
    val onEdit: () -> Unit,
    val onDelete: () -> Unit,
)

@Composable
private fun ReviewCard(review: TeacherReview, shape: Shape, own: OwnReviewActions? = null) {
    BonchListRow(shape = shape, contentPadding = PaddingValues(16.dp)) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BonchAvatar(name = review.authorName, size = 32.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = review.authorName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (own != null) {
                            Spacer(Modifier.width(6.dp))
                            BonchBadge(
                                text = stringResource(R.string.teacher_review_mine),
                                container = MaterialTheme.colorScheme.primaryContainer,
                                content = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Text(
                        text = if (review.isEdited) {
                            "${formatFullDate(review.date)} · ${stringResource(R.string.teacher_review_edited)}"
                        } else {
                            formatFullDate(review.date)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                RatingStars(rating = review.rating.toDouble(), starSize = 14.dp)
            }
            Spacer(Modifier.height(10.dp))
            MentionText(
                text = review.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (own != null) {
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = own.onEdit, enabled = !own.isWriting) {
                        Text(stringResource(R.string.teacher_review_edit))
                    }
                    TextButton(
                        onClick = own.onDelete,
                        enabled = !own.isWriting,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(stringResource(R.string.teacher_review_delete))
                    }
                }
            }
        }
    }
}
