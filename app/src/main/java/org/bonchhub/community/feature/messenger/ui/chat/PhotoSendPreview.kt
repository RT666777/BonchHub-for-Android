package org.bonchhub.community.feature.messenger.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import org.bonchhub.community.core.video.ui.GalleryVideoCentreButton
import org.bonchhub.community.core.video.ui.GalleryVideoLayer
import org.bonchhub.community.core.video.ui.GalleryVideoScrubber
import org.bonchhub.community.core.video.ui.rememberGalleryVideoPlayback
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.theme.BonchHubTheme
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.messenger.domain.MAX_MESSAGE_PHOTOS
import org.bonchhub.community.feature.messenger.ui.components.MESSAGE_MAX_LENGTH
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun PhotoSendPreview(
    draft: PhotoDraft,
    caption: TextFieldState,
    onAddMore: () -> Unit,
    onRemove: (Long) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onSend: () -> Unit,
    onCancel: () -> Unit,
) {
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BonchHubTheme(darkTheme = true) {
            BackHandler(onBack = onCancel)
            val items = draft.items
            val pager = rememberPagerState { items.size }
            val scope = rememberCoroutineScope()
            val current = pager.currentPage.coerceIn(0, (items.size - 1).coerceAtLeast(0))
            val hasVideo = items.any { it.staged?.video != null }
            val playback = if (hasVideo) rememberGalleryVideoPlayback() else null
            val currentVideo = items.getOrNull(current)?.staged?.video
            LaunchedEffect(playback, current, currentVideo?.sourcePath) {
                playback?.select(current, currentVideo?.let { "file://${it.sourcePath}" }, currentVideo?.durationMs ?: 0, autoplay = false)
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .safeDrawingPadding(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.chat_photo_cancel), tint = Color.White)
                    }
                    Text(
                        text = when {
                            draft.sendsWhenReady -> stringResource(R.string.chat_photo_preparing)
                            items.size > 1 -> stringResource(R.string.photo_position, current + 1, items.size)
                            currentVideo != null -> stringResource(R.string.chat_video)
                            else -> stringResource(R.string.chat_photo)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { items.getOrNull(current)?.let { onRemove(it.id) } },
                        enabled = !draft.sendsWhenReady && items.isNotEmpty(),
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = stringResource(
                                if (currentVideo != null) R.string.chat_video_remove else R.string.chat_photo_remove,
                            ),
                            tint = Color.White.copy(alpha = if (draft.sendsWhenReady) 0.38f else 1f),
                        )
                    }
                }

                HorizontalPager(
                    state = pager,
                    key = { items.getOrNull(it)?.id ?: it },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) { page ->
                    val item = items.getOrNull(page)
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        val staged = item?.staged
                        if (staged == null) {
                            CircularProgressIndicator(color = Color.White)
                        } else {
                            AsyncImage(
                                model = "file://${staged.path}",
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (staged.video != null && playback != null) {
                                if (playback.loadedPage == page) {
                                    GalleryVideoLayer(
                                        playback = playback,
                                        fallbackAspect = if (staged.height > 0) staged.width.toFloat() / staged.height else 0f,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                GalleryVideoCentreButton(playback = playback)
                            }
                        }
                    }
                }

                if (playback != null && currentVideo != null) {
                    GalleryVideoScrubber(
                        playback = playback,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .widthIn(max = 560.dp)
                            .fillMaxWidth(),
                    )
                }

                if (items.size > 1) {
                    PhotoStrip(
                        draft = draft,
                        selected = current,
                        onSelect = { index -> scope.launch { pager.animateScrollToPage(index) } },
                        onMove = onMove,
                    )
                }

                CaptionBar(
                    caption = caption,
                    canAdd = items.size < MAX_MESSAGE_PHOTOS && !draft.sendsWhenReady,
                    canSend = items.isNotEmpty() && !draft.sendsWhenReady,
                    onAddMore = onAddMore,
                    onSend = onSend,
                )
            }
        }
    }
}

@Composable
private fun PhotoStrip(
    draft: PhotoDraft,
    selected: Int,
    onSelect: (Int) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
) {
    val haptics = LocalHaptics.current
    val density = LocalDensity.current
    val step = with(density) { (StripTile + StripSpacing).toPx() }
    val items by rememberUpdatedState(draft.items)
    var dragging by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val moveEarlier = stringResource(R.string.chat_photo_move_earlier)
    val moveLater = stringResource(R.string.chat_photo_move_later)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(StripSpacing, Alignment.CenterHorizontally),
    ) {
        draft.items.forEachIndexed { index, item ->
            androidx.compose.runtime.key(item.id) {
                val isDragged = dragging == item.id
                val scale by animateFloatAsState(if (isDragged) 1.12f else 1f, BonchMotion.Effects, label = "strip-scale")
                Box(
                    modifier = Modifier
                        .size(StripTile)
                        .graphicsLayer {
                            translationX = if (isDragged) dragOffset else 0f
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .then(
                            if (index == selected) {
                                Modifier.border(2.dp, Color.White, RoundedCornerShape(8.dp))
                            } else {
                                Modifier
                            },
                        )
                        .clickable { onSelect(index) }
                        .semantics {
                            customActions = buildList {
                                if (index > 0) add(CustomAccessibilityAction(moveEarlier) { onMove(index, index - 1); true })
                                if (index < draft.items.lastIndex) {
                                    add(CustomAccessibilityAction(moveLater) { onMove(index, index + 1); true })
                                }
                            }
                        }
                        .pointerInput(item.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    dragging = item.id
                                    dragOffset = 0f
                                    haptics.tick()
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffset += amount.x
                                    val from = items.indexOfFirst { it.id == item.id }
                                    if (from < 0) return@detectDragGesturesAfterLongPress
                                    val target = (from + (dragOffset / step).roundToInt()).coerceIn(0, items.lastIndex)
                                    if (target != from) {
                                        onMove(from, target)
                                        dragOffset -= (target - from) * step
                                        haptics.tick()
                                    }
                                },
                                onDragEnd = { dragging = null; dragOffset = 0f },
                                onDragCancel = { dragging = null; dragOffset = 0f },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val staged = item.staged
                    if (staged == null) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        AsyncImage(
                            model = "file://${staged.path}",
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (staged.video != null) {
                            Icon(
                                imageVector = BonchIcons.Videocam,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(3.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .padding(2.dp)
                                    .size(12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CaptionBar(
    caption: TextFieldState,
    canAdd: Boolean,
    canSend: Boolean,
    onAddMore: () -> Unit,
    onSend: () -> Unit,
) {
    val haptics = LocalHaptics.current
    Row(
        modifier = Modifier.fillMaxWidth().imePadding().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        AnimatedVisibility(visible = canAdd, enter = fadeIn(BonchMotion.Effects), exit = fadeOut(BonchMotion.Effects)) {
            IconButton(onClick = onAddMore, modifier = Modifier.padding(bottom = 4.dp, end = 4.dp).size(48.dp)) {
                Icon(BonchIcons.AddPhotoAlternate, contentDescription = stringResource(R.string.chat_photo_add), tint = Color.White)
            }
        }
        TextField(
            state = caption,
            modifier = Modifier.weight(1f),
            placeholder = { Text(stringResource(R.string.chat_photo_caption_placeholder)) },
            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = 4),
            inputTransformation = { if (length > MESSAGE_MAX_LENGTH) revertAllChanges() },
            shape = RoundedCornerShape(28.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
            ),
        )
        Spacer(Modifier.width(8.dp))
        FilledIconButton(
            onClick = {
                haptics.confirm()
                onSend()
            },
            enabled = canSend,
            modifier = Modifier.padding(bottom = 4.dp).size(48.dp),
        ) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.chat_action_send))
        }
    }
}

private val StripTile = 52.dp
private val StripSpacing = 6.dp
