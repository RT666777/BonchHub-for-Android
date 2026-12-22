package org.bonchhub.community.feature.feed.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchChoiceSection
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.BonchTextField
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.ErrorState
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.toLoadError
import org.bonchhub.community.core.video.ui.VideoTileOverlay
import org.bonchhub.community.feature.feed.domain.FEED_MAX_POST_PHOTOS
import org.bonchhub.community.feature.feed.domain.FeedAudience
import org.bonchhub.community.feature.feed.domain.FeedCounterState
import org.bonchhub.community.feature.feed.domain.FeedLesson
import org.bonchhub.community.feature.feed.domain.FeedPollDuration
import org.bonchhub.community.feature.feed.domain.FeedPollProblem
import org.bonchhub.community.feature.feed.domain.FeedReplyPolicy
import org.bonchhub.community.feature.feed.domain.counterState
import org.bonchhub.community.feature.feed.domain.details
import org.bonchhub.community.feature.feed.domain.pollProblem
import org.bonchhub.community.feature.wall.data.AttachmentItem
import org.bonchhub.community.feature.wall.ui.components.wallErrorText
import java.io.File
import java.util.UUID

private sealed interface FeedComposerSheet {
    data object Audience : FeedComposerSheet
    data object ReplyPolicy : FeedComposerSheet
    data object PollDuration : FeedComposerSheet
    data object Lesson : FeedComposerSheet
    data object Close : FeedComposerSheet
    data object Camera : FeedComposerSheet
    data class Photo(val id: String) : FeedComposerSheet
}

@Composable
fun FeedComposerRoute(
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    viewModel: FeedComposerViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.uiEvents.collect { event ->
            when (event) {
                FeedComposerEvent.Close -> onBack()
                FeedComposerEvent.SignIn -> onSignIn()
            }
        }
    }
    FeedComposerScreen(
        uiState = uiState,
        acceptsVideos = viewModel.acceptsVideos,
        onBack = onBack,
        onRetry = viewModel::retry,
        onText = viewModel::changeText,
        onAddPhotos = viewModel::addPhotos,
        onRemovePhoto = viewModel::removePhoto,
        onRetryPhoto = viewModel::retryPhoto,
        onMakePhotoFirst = viewModel::makePhotoFirst,
        onAddPoll = viewModel::addPoll,
        onRemovePoll = viewModel::removePoll,
        onPollOption = viewModel::changePollOption,
        onAddPollOption = viewModel::addPollOption,
        onRemovePollOption = viewModel::removePollOption,
        onPollDuration = viewModel::selectPollDuration,
        onLesson = viewModel::selectLesson,
        onAudience = viewModel::selectAudience,
        onReplyPolicy = viewModel::selectReplyPolicy,
        onSubmit = viewModel::submit,
        onDiscard = viewModel::discard,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedComposerScreen(
    uiState: FeedComposerUiState,
    acceptsVideos: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onText: (String) -> Unit,
    onAddPhotos: (List<Uri>) -> Unit,
    onRemovePhoto: (String) -> Unit,
    onRetryPhoto: (String) -> Unit,
    onMakePhotoFirst: (String) -> Unit,
    onAddPoll: () -> Unit,
    onRemovePoll: () -> Unit,
    onPollOption: (Int, String) -> Unit,
    onAddPollOption: () -> Unit,
    onRemovePollOption: (Int) -> Unit,
    onPollDuration: (FeedPollDuration) -> Unit,
    onLesson: (FeedLesson?) -> Unit,
    onAudience: (FeedAudience) -> Unit,
    onReplyPolicy: (FeedReplyPolicy) -> Unit,
    onSubmit: () -> Unit,
    onDiscard: () -> Unit,
) {
    var sheet by remember { mutableStateOf<FeedComposerSheet?>(null) }
    val textState = rememberTextFieldState()
    val context = LocalContext.current
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(4)) { uris ->
        if (uris.isNotEmpty()) onAddPhotos(uris)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        if (captured) cameraUri?.let { onAddPhotos(listOf(it)) }
        cameraUri = null
    }
    val videoCamera = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { captured ->
        if (captured) cameraUri?.let { onAddPhotos(listOf(it)) }
        cameraUri = null
    }
    fun shoot(extension: String, launch: (Uri) -> Unit) {
        val directory = File(context.cacheDir, "feed_camera").apply { mkdirs() }
        val file = File(directory, "${UUID.randomUUID()}.$extension")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        cameraUri = uri
        launch(uri)
    }

    LaunchedEffect(textState) {
        snapshotFlow { textState.text.toString() }.collect(onText)
    }
    LaunchedEffect(uiState.isLoading, uiState.values.text) {
        if (!uiState.isLoading && textState.text.toString() != uiState.values.text) {
            textState.edit { replace(0, length, uiState.values.text) }
        }
    }

    val close: () -> Unit = {
        if (uiState.hasUnsavedContent) sheet = FeedComposerSheet.Close else onBack()
    }
    BackHandler(onBack = close)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (uiState.isEditing) R.string.feed_composer_edit else R.string.feed_composer_new))
                },
                navigationIcon = {
                    IconButton(onClick = close) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                },
                actions = {
                    TextButton(onClick = onSubmit, enabled = uiState.canSubmit) {
                        if (uiState.isPublishing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(stringResource(if (uiState.isEditing) R.string.feed_save else R.string.feed_publish))
                    }
                },
            )
        },
        bottomBar = {
            if (!uiState.isLoading) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .imePadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val full = uiState.photos.size >= FEED_MAX_POST_PHOTOS
                        IconButton(enabled = !full, onClick = {
                            val kind = if (acceptsVideos) {
                                ActivityResultContracts.PickVisualMedia.ImageAndVideo
                            } else {
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            }
                            gallery.launch(PickVisualMediaRequest(kind))
                        }) {
                            Icon(
                                BonchIcons.AddPhotoAlternate,
                                contentDescription = stringResource(if (acceptsVideos) R.string.video_add_media else R.string.feed_add_photo),
                            )
                        }
                        IconButton(enabled = !full, onClick = {
                            if (acceptsVideos) sheet = FeedComposerSheet.Camera else shoot("jpg", camera::launch)
                        }) {
                            Icon(BonchIcons.PhotoCamera, contentDescription = stringResource(R.string.feed_add_photo))
                        }
                        IconButton(onClick = onAddPoll, enabled = !uiState.isEditing && uiState.values.pollOptions == null) {
                            Icon(BonchIcons.BarChart, contentDescription = stringResource(R.string.feed_add_poll))
                        }
                        IconButton(onClick = { sheet = FeedComposerSheet.Lesson }, enabled = !uiState.isEditing) {
                            Icon(BonchIcons.Schedule, contentDescription = stringResource(R.string.feed_add_lesson))
                        }
                        Spacer(Modifier.weight(1f))
                        FeedCharacterCounter(text = uiState.values.text)
                    }
                }
            }
        },
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            when {
                uiState.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                uiState.isEditRoute && uiState.original == null && uiState.failure != null -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { ErrorState(error = uiState.failure!!.toLoadError(), onRetry = onRetry) }
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "body") {
                        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            TextField(
                                state = textState,
                                placeholder = { Text(stringResource(R.string.feed_composer_hint)) },
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                ),
                                modifier = Modifier.fillMaxWidth().height(180.dp),
                            )
                        }
                    }
                    if (uiState.photos.isNotEmpty()) {
                        item(key = "photos") {
                            FeedPhotoStrip(
                                items = uiState.photos,
                                onRetry = onRetryPhoto,
                                onRemove = onRemovePhoto,
                                onMenu = { sheet = FeedComposerSheet.Photo(it) },
                            )
                        }
                    }
                    uiState.values.pollOptions?.let { options ->
                        item(key = "poll") {
                            FeedPollEditor(
                                options = options,
                                readOnly = uiState.isEditing,
                                onOption = onPollOption,
                                onAdd = onAddPollOption,
                                onRemove = onRemovePollOption,
                                onRemovePoll = onRemovePoll,
                                onDuration = { sheet = FeedComposerSheet.PollDuration },
                            )
                        }
                    }
                    uiState.values.lesson?.let { lesson ->
                        item(key = "lesson") {
                            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(BonchIcons.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(lesson.subject, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            lesson.details,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (!uiState.isEditing) {
                                        IconButton(onClick = { onLesson(null) }) {
                                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.feed_lesson_remove))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item(key = "settings") {
                        BonchListSection(
                            items = listOf(FeedComposerSetting.AUDIENCE, FeedComposerSetting.REPLIES),
                        ) { setting, shape ->
                            BonchListRow(
                                shape = shape,
                                onClick = if (uiState.isEditing) null else {
                                    {
                                        sheet = if (setting == FeedComposerSetting.AUDIENCE) {
                                            FeedComposerSheet.Audience
                                        } else {
                                            FeedComposerSheet.ReplyPolicy
                                        }
                                    }
                                },
                            ) {
                                BonchRowText(
                                    title = stringResource(
                                        if (setting == FeedComposerSetting.AUDIENCE) R.string.feed_audience else R.string.feed_reply_policy,
                                    ),
                                    subtitle = if (setting == FeedComposerSetting.AUDIENCE) {
                                        stringResource(feedAudienceText(uiState.values.audience))
                                    } else {
                                        stringResource(feedReplyPolicyText(uiState.values.replyPolicy))
                                    },
                                )
                            }
                        }
                    }
                    uiState.failure?.let { failure ->
                        item(key = "failure") {
                            Text(
                                text = wallErrorText(failure),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    when (val current = sheet) {
        FeedComposerSheet.Audience -> FeedChoiceSheet(
            title = stringResource(R.string.feed_audience),
            options = FeedAudience.entries,
            selected = uiState.values.audience,
            label = { stringResource(feedAudienceText(it)) },
            onSelect = {
                sheet = null
                onAudience(it)
            },
            onDismiss = { sheet = null },
        )
        FeedComposerSheet.ReplyPolicy -> FeedChoiceSheet(
            title = stringResource(R.string.feed_reply_policy),
            options = FeedReplyPolicy.entries,
            selected = uiState.values.replyPolicy,
            label = { stringResource(feedReplyPolicyText(it)) },
            onSelect = {
                sheet = null
                onReplyPolicy(it)
            },
            onDismiss = { sheet = null },
        )
        FeedComposerSheet.PollDuration -> FeedChoiceSheet(
            title = stringResource(R.string.feed_poll_duration),
            options = FeedPollDuration.entries,
            selected = uiState.values.pollDuration,
            label = {
                stringResource(
                    when (it) {
                        FeedPollDuration.DAY -> R.string.feed_poll_day
                        FeedPollDuration.THREE_DAYS -> R.string.feed_poll_three_days
                        FeedPollDuration.WEEK -> R.string.feed_poll_week
                    },
                )
            },
            onSelect = {
                sheet = null
                onPollDuration(it)
            },
            onDismiss = { sheet = null },
        )
        FeedComposerSheet.Lesson -> BonchModalSheet(onDismissRequest = { sheet = null }) {
            BonchSheetColumn(title = stringResource(R.string.feed_lesson_choose)) {
                if (uiState.lessons.isEmpty()) {
                    Text(
                        text = stringResource(R.string.feed_lesson_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                } else {
                    BonchListSection(items = uiState.lessons) { lesson, shape ->
                        BonchListRow(shape = shape, onClick = {
                            sheet = null
                            onLesson(lesson)
                        }) {
                            BonchRowText(title = lesson.subject, subtitle = lesson.details)
                        }
                    }
                }
            }
        }
        FeedComposerSheet.Close -> BonchModalSheet(onDismissRequest = { sheet = null }) {
            BonchSheetColumn(
                title = stringResource(R.string.feed_close_draft_title),
                subtitle = stringResource(R.string.feed_close_draft_body),
            ) {
                Button(onClick = {
                    sheet = null
                    onBack()
                }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.feed_keep_draft))
                }
                OutlinedButton(onClick = {
                    sheet = null
                    onDiscard()
                }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.feed_discard_draft), color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = { sheet = null }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.feed_continue_editing))
                }
            }
        }
        FeedComposerSheet.Camera -> BonchActionSheet(
            actions = listOf(
                BonchAction(BonchIcons.PhotoCamera, stringResource(R.string.video_take_photo)) {
                    sheet = null
                    shoot("jpg", camera::launch)
                },
                BonchAction(BonchIcons.Videocam, stringResource(R.string.video_take_video)) {
                    sheet = null
                    shoot("mp4", videoCamera::launch)
                },
            ),
            onDismiss = { sheet = null },
        )
        is FeedComposerSheet.Photo -> BonchActionSheet(
            actions = buildList {
                val index = uiState.photos.indexOfFirst { it.id == current.id }
                val isVideo = uiState.photos.getOrNull(index)?.video != null
                if (index > 0) {
                    add(BonchAction(BonchIcons.Star, stringResource(R.string.wall_photo_make_first)) {
                        sheet = null
                        onMakePhotoFirst(current.id)
                    })
                }
                add(BonchAction(Icons.Default.Close, stringResource(if (isVideo) R.string.video_remove else R.string.wall_photo_remove), isDestructive = true) {
                    sheet = null
                    onRemovePhoto(current.id)
                })
            },
            onDismiss = { sheet = null },
        )
        null -> Unit
    }
}

private enum class FeedComposerSetting { AUDIENCE, REPLIES }

private fun feedAudienceText(audience: FeedAudience): Int = when (audience) {
    FeedAudience.EVERYONE -> R.string.feed_audience_everyone
    FeedAudience.GROUP -> R.string.feed_audience_group
    FeedAudience.FOLLOWERS -> R.string.feed_audience_followers
}

private fun feedReplyPolicyText(policy: FeedReplyPolicy): Int = when (policy) {
    FeedReplyPolicy.EVERYONE -> R.string.feed_reply_everyone
    FeedReplyPolicy.FOLLOWERS -> R.string.feed_reply_followers
    FeedReplyPolicy.NOBODY -> R.string.feed_reply_nobody
}

@Composable
private fun <T> FeedChoiceSheet(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    BonchModalSheet(onDismissRequest = onDismiss) {
        BonchSheetColumn(title = title) {
            BonchChoiceSection(options = options, selected = selected, label = label, onSelect = onSelect)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedPollEditor(
    options: List<String>,
    readOnly: Boolean,
    onOption: (Int, String) -> Unit,
    onAdd: () -> Unit,
    onRemove: (Int) -> Unit,
    onRemovePoll: () -> Unit,
    onDuration: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { index, option ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                BonchTextField(
                    value = option,
                    onValueChange = { onOption(index, it) },
                    label = stringResource(R.string.feed_poll_option, index + 1),
                    enabled = !readOnly,
                    modifier = Modifier.weight(1f),
                )
                if (!readOnly && options.size > 2) {
                    IconButton(onClick = { onRemove(index) }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }
            }
        }
        pollProblem(options)?.let { problem ->
            Text(
                text = stringResource(
                    when (problem) {
                        FeedPollProblem.TOO_FEW -> R.string.feed_poll_problem_few
                        FeedPollProblem.TOO_MANY -> R.string.feed_poll_problem_many
                        FeedPollProblem.TOO_LONG -> R.string.feed_poll_problem_long
                        FeedPollProblem.DUPLICATE -> R.string.feed_poll_problem_duplicate
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (!readOnly) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (options.size < 4) OutlinedButton(onClick = onAdd) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text(stringResource(R.string.feed_poll_add_option))
                }
                TextButton(onClick = onDuration) { Text(stringResource(R.string.feed_poll_duration)) }
                TextButton(onClick = onRemovePoll) { Text(stringResource(R.string.feed_poll_remove)) }
            }
        }
    }
}

@Composable
private fun FeedPhotoStrip(
    items: List<AttachmentItem>,
    onRetry: (String) -> Unit,
    onRemove: (String) -> Unit,
    onMenu: (String) -> Unit,
) {
    val context = LocalContext.current
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items = items, key = AttachmentItem::id) { item ->
            val failed = item.state is AttachmentItem.State.Failed
            val busy = item.state == AttachmentItem.State.Preparing || item.state == AttachmentItem.State.Uploading
            val video = item.video
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .clickable { if (failed) onRetry(item.id) else onMenu(item.id) },
            ) {
                item.displayModel?.let {
                    AsyncImage(
                        model = it,
                        contentDescription = stringResource(R.string.wall_post_photo),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (video != null) {
                    VideoTileOverlay(
                        durationMs = video.durationMs,
                        hasAudio = video.hasAudio,
                        playableUri = video.playableUri,
                        autoplays = false,
                        showsPlayGlyph = !busy && !failed,
                    )
                }
                if (busy || failed) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        val progress = item.progress
                        when {
                            failed -> Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White)
                            progress != null -> {
                                val shown by animateFloatAsState(progress, BonchMotion.Effects, label = "upload")
                                val uploadingLabel = stringResource(R.string.video_uploading, (progress * 100).toInt())
                                CircularProgressIndicator(
                                    progress = { shown },
                                    color = Color.White,
                                    trackColor = Color.White.copy(alpha = 0.3f),
                                    modifier = Modifier
                                        .size(28.dp)
                                        .semantics {
                                            contentDescription = uploadingLabel
                                        },
                                )
                            }
                            else -> CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable(role = Role.Button) { onRemove(item.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                }
            }
        }
    }
}

@Composable
private fun FeedCharacterCounter(text: String) {
    when (val state = counterState(text)) {
        FeedCounterState.Hidden -> Unit
        is FeedCounterState.Ring -> CircularProgressIndicator(
            progress = { state.fraction },
            modifier = Modifier.size(22.dp),
            strokeWidth = 2.dp,
        )
        is FeedCounterState.Warning -> Text(
            text = state.remaining.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp),
        )
        is FeedCounterState.Over -> Text(
            text = "−${state.excess}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(end = 8.dp),
        )
    }
}
