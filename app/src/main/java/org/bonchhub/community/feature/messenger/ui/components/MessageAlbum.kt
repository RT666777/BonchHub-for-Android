package org.bonchhub.community.feature.messenger.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.bonchhub.community.core.designsystem.component.BubbleJointCorner
import org.bonchhub.community.core.designsystem.component.BubbleOuterCorner
import org.bonchhub.community.core.designsystem.component.BubblePosition
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.R
import org.bonchhub.community.core.video.domain.VideoStream
import org.bonchhub.community.core.video.domain.videoDurationText
import org.bonchhub.community.core.video.ui.VideoTileOverlay
import org.bonchhub.community.feature.messenger.data.messengerVideoLinks
import org.bonchhub.community.feature.messenger.domain.ChatMosaicResult
import org.bonchhub.community.feature.messenger.domain.MessagePhoto
import org.bonchhub.community.feature.messenger.domain.chatAlbumLayout

val AlbumInset = 2.dp

fun albumLayout(photos: List<MessagePhoto>, maxWidth: Dp): ChatMosaicResult =
    chatAlbumLayout(photos.map { it.width to it.height }, maxWidth.value.toDouble())

fun albumBlockShape(
    position: BubblePosition,
    isOutgoing: Boolean,
    squareTop: Boolean,
    squareBottom: Boolean,
): RoundedCornerShape {
    val outer = BubbleOuterCorner - AlbumInset
    val joint = BubbleJointCorner - AlbumInset / 2
    val opensRun = position == BubblePosition.FIRST || position == BubblePosition.SINGLE
    val closesRun = position == BubblePosition.LAST || position == BubblePosition.SINGLE
    val topNear = if (opensRun) outer else joint
    val bottomNear = if (closesRun) outer else joint
    val top: (Dp) -> Dp = { if (squareTop) 0.dp else it }
    val bottom: (Dp) -> Dp = { if (squareBottom) 0.dp else it }
    return if (isOutgoing) {
        RoundedCornerShape(topStart = top(outer), topEnd = top(topNear), bottomEnd = bottom(bottomNear), bottomStart = bottom(outer))
    } else {
        RoundedCornerShape(topStart = top(topNear), topEnd = top(outer), bottomEnd = bottom(outer), bottomStart = bottom(bottomNear))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageAlbum(
    photos: List<MessagePhoto>,
    layout: ChatMosaicResult,
    uploadFractions: Map<String, Float>,
    onOpen: (Int) -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val loader = rememberMessengerImageLoader()
    Box(modifier.size(layout.width.dp, layout.height.dp)) {
        layout.items.forEachIndexed { index, item ->
            val photo = photos.getOrNull(index) ?: return@forEachIndexed
            Box(
                modifier = Modifier
                    .offset(item.x.dp, item.y.dp)
                    .size(item.width.dp, item.height.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .combinedClickable(
                        role = if (photo.video != null) Role.Button else Role.Image,
                        onClick = { onOpen(index) },
                        onLongClick = onLongPress,
                    )
                    .then(
                        photo.video?.let { video ->
                            val words = stringResource(
                                if (photos.size == 1 && video.hasAudio) R.string.video_tile_muted else R.string.video_tile,
                                videoDurationText(video.durationMs),
                            )
                            Modifier.semantics { contentDescription = words }
                        } ?: Modifier,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val placeholder = remember(photo.placeholder) { decodePlaceholder(photo.placeholder) }
                if (placeholder != null) {
                    Image(
                        bitmap = placeholder,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        filterQuality = FilterQuality.High,
                        modifier = Modifier.matchParentSize().blur(12.dp),
                    )
                }
                var model by remember(photo.previewModel) { mutableStateOf(photo.previewModel) }
                AsyncImage(
                    model = model,
                    imageLoader = loader,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onError = {
                        val remote = photo.previewUrl ?: photo.fullUrl
                        if (model != remote && remote != null) model = remote
                    },
                    modifier = Modifier.matchParentSize(),
                )
                val fraction = photo.localFile?.let { uploadFractions[photo.key.removePrefix("outbox-")] }
                photo.video?.let { video ->
                    VideoTileOverlay(
                        durationMs = video.durationMs,
                        hasAudio = video.hasAudio,
                        stream = rememberVideoStream(photo),
                        autoplays = photos.size == 1 && (video.localFile == null || video.isPrepared),
                        showsPlayGlyph = fraction == null,
                    )
                }
                UploadRing(fraction = fraction)
            }
        }
    }
}

@Composable
fun rememberVideoStream(photo: MessagePhoto): VideoStream? {
    val context = LocalContext.current
    return remember(photo.key, photo.serverId, photo.video?.localFile) { context.messengerVideoLinks().streamOf(photo) }
}

@Composable
private fun UploadRing(fraction: Float?) {
    AnimatedVisibility(
        visible = fraction != null,
        enter = fadeIn(BonchMotion.Effects),
        exit = fadeOut(BonchMotion.Effects),
    ) {
        var last by remember { mutableStateOf(0f) }
        if (fraction != null) last = fraction
        val animated by animateFloatAsState(last.coerceAtLeast(0.04f), BonchMotion.Progress, label = "upload")
        Box(
            modifier = Modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                progress = { animated },
                modifier = Modifier.size(32.dp),
                color = Color.White,
                trackColor = Color.Transparent,
                strokeWidth = 2.5.dp,
                strokeCap = StrokeCap.Round,
            )
        }
    }
}
