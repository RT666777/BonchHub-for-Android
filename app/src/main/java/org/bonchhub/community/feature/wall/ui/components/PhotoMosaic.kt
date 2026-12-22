package org.bonchhub.community.feature.wall.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.ViewerMedia
import org.bonchhub.community.core.designsystem.component.ViewerVideo
import org.bonchhub.community.core.video.domain.videoDurationText
import org.bonchhub.community.core.video.ui.VideoTileOverlay
import org.bonchhub.community.feature.wall.domain.MOSAIC_SPACING
import org.bonchhub.community.feature.wall.domain.PostPhoto
import org.bonchhub.community.feature.wall.domain.mosaicCorners
import org.bonchhub.community.feature.wall.domain.photoMosaicLayout

private val MosaicCorner = 12.dp

@Composable
fun PhotoMosaic(
    photos: List<PostPhoto>,
    onOpen: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
    onDoubleTap: (() -> Unit)? = null,
) {
    if (photos.isEmpty()) return
    val description = stringResource(R.string.wall_post_photo)
    val resources = LocalContext.current.resources

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val width = maxWidth.value
        val layout = remember(photos, width) { photoMosaicLayout(photos.map(PostPhoto::aspectRatio), width, MOSAIC_SPACING) }

        Box(modifier = Modifier.fillMaxWidth().height(layout.height.dp)) {
            layout.tiles.forEachIndexed { index, tile ->
                val photo = photos[index]
                val corners = mosaicCorners(tile, width, layout.height)
                val shape = RoundedCornerShape(
                    topStart = if (corners.topStart) MosaicCorner else 0.dp,
                    topEnd = if (corners.topEnd) MosaicCorner else 0.dp,
                    bottomEnd = if (corners.bottomEnd) MosaicCorner else 0.dp,
                    bottomStart = if (corners.bottomStart) MosaicCorner else 0.dp,
                )
                val video = photo.video
                val autoplays = video != null && photos.size == 1
                val label = when {
                    video == null -> description
                    photos.size > 1 -> resources.getString(R.string.video_tile_position, index + 1, photos.size, videoDurationText(video.durationMs))
                    autoplays && video.hasAudio -> resources.getString(R.string.video_tile_muted, videoDurationText(video.durationMs))
                    else -> resources.getString(R.string.video_tile, videoDurationText(video.durationMs))
                }
                Box(
                    modifier = Modifier
                        .offset(tile.x.dp, tile.y.dp)
                        .size(tile.width.dp, tile.height.dp)
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .combinedClickable(role = Role.Image, onDoubleClick = onDoubleTap) { onOpen(index) }
                        .semantics(mergeDescendants = true) { contentDescription = label },
                ) {
                    AsyncImage(
                        model = photo.previewUrl,
                        contentDescription = null,
                        placeholder = rememberPlaceholderPainter(photo.placeholder),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (video != null) {
                        VideoTileOverlay(
                            durationMs = video.durationMs,
                            hasAudio = video.hasAudio,
                            playableUri = video.playableUri,
                            autoplays = autoplays,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun rememberPlaceholderPainter(base64: String?): Painter? = remember(base64) {
    base64 ?: return@remember null
    runCatching {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()?.let(::BitmapPainter)
    }.getOrNull()
}

fun List<PostPhoto>.viewerMedia(): List<ViewerMedia> = map { photo ->
    ViewerMedia(
        model = photo.url,
        video = photo.video?.playableUri?.let { ViewerVideo(it, photo.video.durationMs) },
    )
}
