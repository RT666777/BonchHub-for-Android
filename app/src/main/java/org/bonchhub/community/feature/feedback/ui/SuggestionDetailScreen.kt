package org.bonchhub.community.feature.feedback.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.bonchhub.community.core.designsystem.component.PhotoViewer
import org.bonchhub.community.core.designsystem.component.ViewerMedia
import org.bonchhub.community.core.designsystem.component.ViewerVideo
import org.bonchhub.community.core.video.domain.VideoStream
import org.bonchhub.community.core.video.ui.VideoTileOverlay
import org.bonchhub.community.feature.feedback.data.suggestionVideoImageUrl
import org.bonchhub.community.feature.feedback.domain.SuggestionVideo
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.ImageLoader
import coil3.compose.AsyncImage
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.SectionPage
import org.bonchhub.community.core.ui.formatUpdatedAt
import org.bonchhub.community.feature.feedback.data.suggestionImageUrl
import org.bonchhub.community.feature.feedback.domain.Suggestion
import org.bonchhub.community.feature.feedback.domain.SuggestionStatusEvent

private val ThumbnailSize = 110.dp

@Composable
fun SuggestionDetailRoute(
    onBack: () -> Unit,
    viewModel: SuggestionDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SuggestionDetailScreen(
        uiState = uiState,
        imageLoader = viewModel.imageLoader,
        videoStream = viewModel::videoStream,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
    )
}

@Composable
fun SuggestionDetailScreen(
    uiState: SuggestionDetailUiState,
    imageLoader: ImageLoader,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    videoStream: (Long) -> VideoStream = { VideoStream.Direct("") },
) {
    val suggestion = uiState.suggestion

    SectionPage(
        title = suggestion?.let { stringResource(R.string.suggestion_detail_title, it.id) }
            ?: stringResource(R.string.my_suggestions_title),
        onBack = onBack,
        content = suggestion,
        status = uiState.status,
        onRefresh = onRefresh,
        onRetry = onRetry,
        emptyIcon = BonchIcons.Lightbulb,
        emptyTitle = stringResource(R.string.suggestion_detail_missing_title),
        emptyBody = stringResource(R.string.suggestion_detail_missing_body),
    ) { item: Suggestion ->
        item(key = "stage") { StageSection(item) }
        item(key = "idea") { IdeaSection(item) }
        if (item.imagePaths.isNotEmpty() || item.videos.isNotEmpty()) {
            item(key = "images") { AttachmentsSection(item, imageLoader, videoStream) }
        }
        item(key = "history") { HistorySection(item) }
    }
}

@Composable
private fun StageSection(suggestion: Suggestion) {
    BonchListSection(header = stringResource(R.string.suggestion_detail_stage_header)) {
        BonchListRow(shape = BonchListDefaults.RowShape, contentPadding = PaddingValues(16.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                SuggestionStatusBadge(
                    status = suggestion.status,
                    rawStatus = suggestion.rawStatus,
                )
                Spacer(Modifier.height(20.dp))
                SuggestionProgressBar(suggestion)
            }
        }
    }
}

@Composable
private fun IdeaSection(suggestion: Suggestion) {
    BonchListSection(header = stringResource(R.string.suggestion_detail_idea_header)) {
        BonchListRow(shape = BonchListDefaults.RowShape, contentPadding = PaddingValues(16.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = suggestion.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                suggestion.createdAt?.let { sentAt ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(
                            R.string.suggestion_detail_sent,
                            formatUpdatedAt(sentAt),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AttachmentsSection(
    suggestion: Suggestion,
    imageLoader: ImageLoader,
    videoStream: (Long) -> VideoStream,
) {
    var playing by remember { mutableStateOf<SuggestionVideo?>(null) }
    BonchListSection(header = stringResource(R.string.suggestion_detail_images_header)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            suggestion.videos.forEach { video ->
                Box(
                    modifier = Modifier
                        .size(ThumbnailSize)
                        .clip(RoundedCornerShape(BonchListDefaults.OuterCorner))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { playing = video },
                ) {
                    AsyncImage(
                        model = suggestionVideoImageUrl(video.id),
                        imageLoader = imageLoader,
                        contentDescription = stringResource(R.string.suggestion_video_description),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                    VideoTileOverlay(
                        durationMs = video.durationMs,
                        hasAudio = false,
                        playableUri = null,
                        autoplays = false,
                    )
                }
            }
            suggestion.imagePaths.forEach { path ->
                AsyncImage(
                    model = suggestionImageUrl(path),
                    imageLoader = imageLoader,
                    contentDescription = stringResource(R.string.suggestion_image_description),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(ThumbnailSize)
                        .clip(RoundedCornerShape(BonchListDefaults.OuterCorner))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                )
            }
        }
    }
    playing?.let { video ->
        PhotoViewer(
            media = listOf(
                ViewerMedia(
                    model = suggestionVideoImageUrl(video.id, variant = "poster"),
                    video = ViewerVideo(videoStream(video.id), video.durationMs),
                ),
            ),
            initialIndex = 0,
            onDismiss = { playing = null },
            contentDescription = stringResource(R.string.suggestion_video_description),
            imageLoader = imageLoader,
        )
    }
}

@Composable
private fun HistorySection(suggestion: Suggestion) {
    BonchListSection(header = stringResource(R.string.suggestion_detail_history_header)) {
        BonchListRow(shape = BonchListDefaults.RowShape, contentPadding = PaddingValues(16.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                if (suggestion.events.isEmpty()) {
                    Text(
                        text = stringResource(R.string.suggestion_detail_history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    suggestion.events.forEachIndexed { index, event ->
                        TimelineRow(
                            event = event,
                            isFirst = index == 0,
                            isLast = index == suggestion.events.lastIndex,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineRow(event: SuggestionStatusEvent, isFirst: Boolean, isLast: Boolean) {
    val tint = event.status.tint()
    val rail = MaterialTheme.colorScheme.surfaceContainerHighest

    Row(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.width(DotSize),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Rail(
                color = if (isFirst) Color.Transparent else rail,
                modifier = Modifier.height(RailLead),
            )
            Box(
                modifier = Modifier.size(DotSize).background(tint.container, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = event.status.icon(),
                    contentDescription = null,
                    tint = tint.onContainer,
                    modifier = Modifier.size(DotGlyphSize),
                )
            }
            Rail(
                color = if (isLast) Color.Transparent else rail,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f).padding(bottom = if (isLast) 0.dp else 16.dp)) {
            Spacer(Modifier.height(RailLead))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = event.status?.let { stringResource(it.titleRes) } ?: event.rawStatus,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f, fill = false),
                )
                event.at?.let { at ->
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatUpdatedAt(at),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            event.comment?.let { comment ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = comment,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(CommentCorner))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .padding(10.dp),
                )
            }
        }
    }
}

@Composable
private fun Rail(color: Color, modifier: Modifier) {
    Box(modifier = modifier.width(RailWidth).background(color))
}

private val CommentCorner = 12.dp

private val DotSize = 26.dp
private val DotGlyphSize = 13.dp
private val RailWidth = 2.dp

private val RailLead = 6.dp
