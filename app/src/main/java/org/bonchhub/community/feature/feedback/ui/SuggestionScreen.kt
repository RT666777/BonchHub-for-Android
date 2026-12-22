package org.bonchhub.community.feature.feedback.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.BonchTextField
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.PhotoViewer
import org.bonchhub.community.core.designsystem.component.ViewerMedia
import org.bonchhub.community.core.designsystem.component.ViewerVideo
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.video.ui.VideoTileOverlay
import org.bonchhub.community.feature.feedback.data.SuggestionVideoItem
import org.bonchhub.community.feature.feedback.domain.SuggestionLimits
import org.bonchhub.community.feature.feedback.domain.SuggestionProblem
import org.bonchhub.community.feature.feedback.domain.suggestionProblem
import org.bonchhub.community.feature.wall.ui.components.videoFailureMessage

private val ThumbnailSize = 88.dp

@Composable
fun SuggestionRoute(
    onBack: () -> Unit,
    onOpenMine: () -> Unit,
    viewModel: SuggestionViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val videoItems by viewModel.videos.items.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val networkMessage = stringResource(R.string.suggestion_error_network)
    val unknownMessage = stringResource(R.string.suggestion_error_unknown)
    val videoMessage = stringResource(R.string.suggestion_error_video)

    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                is SuggestionEvent.Failed -> snackbarHostState.showSnackbar(
                    when (event.error) {
                        LoadError.NETWORK -> networkMessage
                        else -> unknownMessage
                    },
                )
                is SuggestionEvent.VideoFailed -> snackbarHostState.showSnackbar(
                    event.error?.let { videoFailureMessage(it, context) }
                        ?: videoMessage,
                )
            }
        }
    }

    SuggestionScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onSend = viewModel::send,
        onBack = onBack,
        onOpenMine = onOpenMine,
        videos = SuggestionVideoActions(
            items = videoItems,
            isAvailable = viewModel.videos.isAvailable,
            isVideo = viewModel.videos::isVideo,
            onAdd = viewModel.videos::add,
            onRemove = viewModel.videos::remove,
            onRetry = viewModel.videos::retry,
        ),
    )
}

@Composable
fun SuggestionScreen(
    uiState: SuggestionUiState,
    snackbarHostState: SnackbarHostState,
    onSend: (String, List<Uri>) -> Unit,
    onBack: () -> Unit,
    onOpenMine: () -> Unit,
    videos: SuggestionVideoActions = SuggestionVideoActions(),
) {
    DetailScaffold(
        title = stringResource(R.string.suggestion_title),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            AnimatedContent(
                targetState = uiState.isSent,
                transitionSpec = {
                    fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects)
                },
                label = "suggestion-sent",
            ) { isSent ->
                if (isSent) {
                    SuggestionSent(onDone = onBack, onOpenMine = onOpenMine)
                } else {
                    SuggestionForm(
                        isSending = uiState.isSending,
                        isWaitingForVideos = uiState.isWaitingForVideos,
                        videos = videos,
                        onSend = onSend,
                    )
                }
            }
        }
    }
}

@Composable
private fun SuggestionForm(
    isSending: Boolean,
    isWaitingForVideos: Boolean,
    videos: SuggestionVideoActions,
    onSend: (String, List<Uri>) -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current

    var text by rememberSaveable { mutableStateOf("") }
    var images by rememberSaveable(saver = UriListSaver) { mutableStateOf(emptyList<Uri>()) }

    val remainingSlots = SuggestionLimits.MAX_IMAGES - images.size
    val remainingVideos = if (videos.isAvailable) SuggestionLimits.MAX_VIDEOS - videos.items.size else 0
    val pickerContract = remember(remainingSlots, remainingVideos) {
        ActivityResultContracts.PickMultipleVisualMedia(
            maxItems = (remainingSlots.coerceAtLeast(0) + remainingVideos.coerceAtLeast(0)).coerceAtLeast(2),
        )
    }
    var overflowNotice by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(pickerContract) { picked ->
        if (picked.isEmpty()) return@rememberLauncherForActivityResult
        val (pickedVideos, pickedPhotos) = picked.partition { videos.isAvailable && videos.isVideo(it) }
        val acceptedVideos = pickedVideos.take(remainingVideos.coerceAtLeast(0))
        val newImages = (images + pickedPhotos).distinct()
        images = newImages.take(SuggestionLimits.MAX_IMAGES)
        if (acceptedVideos.isNotEmpty()) videos.onAdd(acceptedVideos)
        overflowNotice = acceptedVideos.size < pickedVideos.size || newImages.size > SuggestionLimits.MAX_IMAGES
    }
    val pickerFilter = when {
        remainingVideos <= 0 -> ActivityResultContracts.PickVisualMedia.ImageOnly
        remainingSlots <= 0 -> ActivityResultContracts.PickVisualMedia.VideoOnly
        else -> ActivityResultContracts.PickVisualMedia.ImageAndVideo
    }

    val problem = suggestionProblem(text = text, imageCount = images.size)
    val canSend = problem == null && !isSending

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .collapsingAppBarScroll()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp)
            .padding(bottom = 32.dp),
    ) {
        BonchSectionHeader(stringResource(R.string.suggestion_idea_header))

        BonchTextField(
            value = text,
            onValueChange = { updated ->
                if (updated.length <= SuggestionLimits.MAX_TEXT_LENGTH) text = updated
            },
            label = stringResource(R.string.suggestion_idea_label),
            singleLine = false,
            enabled = !isSending,
            shape = BonchListDefaults.RowShape,
            modifier = Modifier.heightIn(min = 180.dp),
        )

        Text(
            text = stringResource(
                R.string.suggestion_counter,
                text.trim().length,
                SuggestionLimits.MAX_TEXT_LENGTH,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, end = 4.dp),
        )

        BonchSectionHeader(
            if (videos.isAvailable) {
                stringResource(
                    R.string.suggestion_media_header,
                    images.size,
                    SuggestionLimits.MAX_IMAGES,
                    videos.items.size,
                    SuggestionLimits.MAX_VIDEOS,
                )
            } else {
                stringResource(
                    R.string.suggestion_images_header,
                    images.size,
                    SuggestionLimits.MAX_IMAGES,
                )
            },
        )
        ThumbnailStrip(
            images = images,
            videos = videos,
            enabled = !isSending,
            canAdd = remainingSlots > 0 || remainingVideos > 0,
            onAdd = {
                overflowNotice = false
                picker.launch(PickVisualMediaRequest(pickerFilter))
            },
            onRemove = { uri -> images = images - uri },
        )
        if (overflowNotice) {
            BonchSectionFooter(stringResource(R.string.suggestion_media_overflow))
        }
        BonchSectionFooter(
            stringResource(
                if (videos.isAvailable) R.string.suggestion_media_footer else R.string.suggestion_images_footer,
            ),
        )

        Spacer(Modifier.height(24.dp))
        Button(
            onClick = {
                keyboard?.hide()
                onSend(text, images)
            },
            enabled = canSend,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (isSending) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    if (isWaitingForVideos) {
                        val progress = videos.items.map { it.progress }.average().takeIf { !it.isNaN() } ?: 0.0
                        Spacer(Modifier.width(10.dp))
                        Text(
                            stringResource(R.string.suggestion_waiting_videos, (progress * 100).toInt()),
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            } else {
                Text(stringResource(R.string.suggestion_send))
            }
        }

        if (problem != null && !isSending) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(problem.hintRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ThumbnailStrip(
    images: List<Uri>,
    videos: SuggestionVideoActions,
    enabled: Boolean,
    canAdd: Boolean,
    onAdd: () -> Unit,
    onRemove: (Uri) -> Unit,
) {
    var previewing by remember { mutableStateOf<SuggestionVideoItem?>(null) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        images.forEach { uri ->
            Thumbnail(uri = uri, enabled = enabled, onRemove = { onRemove(uri) })
        }
        videos.items.forEach { item ->
            key(item.id) {
                VideoThumbnail(
                    item = item,
                    enabled = enabled,
                    onOpen = { previewing = item },
                    onRetry = { videos.onRetry(item.id) },
                    onRemove = { videos.onRemove(item.id) },
                )
            }
        }
        if (canAdd) {
            AddThumbnail(enabled = enabled, onClick = onAdd)
        }
    }
    previewing?.let { item ->
        val poster = item.poster
        PhotoViewer(
            media = listOf(
                ViewerMedia(
                    model = poster?.let { Uri.fromFile(it).toString() } ?: item.sourceUri,
                    video = ViewerVideo(item.sourceUri, item.durationMs),
                ),
            ),
            initialIndex = 0,
            onDismiss = { previewing = null },
            contentDescription = null,
        )
    }
}

@Composable
private fun VideoThumbnail(
    item: SuggestionVideoItem,
    enabled: Boolean,
    onOpen: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
) {
    val state = item.state
    Box(
        modifier = Modifier
            .size(ThumbnailSize)
            .clip(RoundedCornerShape(BonchListDefaults.OuterCorner))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(enabled = enabled && (state is SuggestionVideoItem.State.Ready || state is SuggestionVideoItem.State.Failed)) {
                if (state is SuggestionVideoItem.State.Failed) onRetry() else onOpen()
            },
    ) {
        if (item.poster != null) {
            AsyncImage(
                model = item.poster,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
        when (state) {
            SuggestionVideoItem.State.Reading -> CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center).size(24.dp),
                strokeWidth = 2.dp,
            )
            SuggestionVideoItem.State.Uploading -> Box(
                modifier = Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center,
            ) {
                val progress by animateFloatAsState(item.progress.coerceAtLeast(0.04f), label = "video-upload")
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.size(34.dp),
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.3f),
                    strokeWidth = 3.dp,
                )
            }
            is SuggestionVideoItem.State.Failed -> Box(
                modifier = Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.suggestion_retry_video),
                    tint = Color.White,
                    modifier = Modifier.size(30.dp),
                )
            }
            is SuggestionVideoItem.State.Ready -> VideoTileOverlay(
                durationMs = item.durationMs,
                hasAudio = false,
                playableUri = null,
                autoplays = false,
            )
        }
        Box(
            modifier = Modifier
                .padding(4.dp)
                .align(Alignment.TopEnd)
                .size(24.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f))
                .clickable(enabled = enabled, onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.suggestion_remove_video),
                tint = MaterialTheme.colorScheme.surface,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun Thumbnail(uri: Uri, enabled: Boolean, onRemove: () -> Unit) {
    Box {
        AsyncImage(
            model = uri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(ThumbnailSize)
                .clip(RoundedCornerShape(BonchListDefaults.OuterCorner))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
        Box(
            modifier = Modifier
                .padding(4.dp)
                .align(Alignment.TopEnd)
                .size(24.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f))
                .clickable(enabled = enabled, onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.suggestion_remove_image),
                tint = MaterialTheme.colorScheme.surface,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun AddThumbnail(enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(ThumbnailSize)
            .clip(RoundedCornerShape(BonchListDefaults.OuterCorner))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Default.Add,
            contentDescription = stringResource(R.string.suggestion_add_image),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SuggestionSent(onDone: () -> Unit, onOpenMine: () -> Unit) {
    val haptics = LocalHaptics.current

    LaunchedEffect(Unit) { haptics.confirm() }

    Box(
        modifier = Modifier.fillMaxSize().padding(bottom = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        MessageState(
            icon = Icons.Default.CheckCircle,
            title = stringResource(R.string.suggestion_sent_title),
            body = stringResource(R.string.suggestion_sent_body),
            action = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Button(onClick = onOpenMine) {
                        Text(stringResource(R.string.suggestion_sent_open_mine))
                    }
                    TextButton(onClick = onDone) {
                        Text(stringResource(R.string.suggestion_sent_done))
                    }
                }
            },
        )
    }
}

@Immutable
data class SuggestionVideoActions(
    val items: List<SuggestionVideoItem> = emptyList(),
    val isAvailable: Boolean = false,
    val isVideo: (Uri) -> Boolean = { false },
    val onAdd: (List<Uri>) -> Unit = {},
    val onRemove: (String) -> Unit = {},
    val onRetry: (String) -> Unit = {},
)

private val SuggestionProblem.hintRes: Int
    get() = when (this) {
        SuggestionProblem.TOO_SHORT -> R.string.suggestion_hint_too_short
        SuggestionProblem.TOO_LONG -> R.string.suggestion_hint_too_long
        SuggestionProblem.TOO_MANY_IMAGES -> R.string.suggestion_hint_too_many_images
    }

private val UriListSaver = listSaver<androidx.compose.runtime.MutableState<List<Uri>>, String>(
    save = { state -> state.value.map(Uri::toString) },
    restore = { saved -> mutableStateOf(saved.map(String::toUri)) },
)
