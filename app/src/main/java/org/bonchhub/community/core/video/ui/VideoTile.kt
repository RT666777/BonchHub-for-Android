package org.bonchhub.community.core.video.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.video.domain.videoDurationText
import org.bonchhub.community.core.video.domain.VideoStream
import org.bonchhub.community.core.video.domain.videoTimeText
import kotlin.math.ceil

private val BadgeScrim = Color.Black.copy(alpha = 0.55f)

private val BadgeMinTileWidth = 72.dp

@Composable
fun VideoTileOverlay(
    durationMs: Long,
    hasAudio: Boolean,
    playableUri: String?,
    autoplays: Boolean,
    modifier: Modifier = Modifier,
    showsPlayGlyph: Boolean = true,
) = VideoTileOverlay(
    durationMs = durationMs,
    hasAudio = hasAudio,
    stream = remember(playableUri) { playableUri?.let(VideoStream::Direct) },
    autoplays = autoplays,
    modifier = modifier,
    showsPlayGlyph = showsPlayGlyph,
)

@Composable
fun VideoTileOverlay(
    durationMs: Long,
    hasAudio: Boolean,
    stream: VideoStream?,
    autoplays: Boolean,
    modifier: Modifier = Modifier,
    showsPlayGlyph: Boolean = true,
) {
    val key = remember { Any() }
    val autoplay = rememberInlineVideoAutoplay()
    val plays = autoplays && stream != null
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        if (plays) InlineVideoSurface(key = key, stream = stream!!, modifier = Modifier.fillMaxSize())

        if (!plays && showsPlayGlyph) {
            val small = maxWidth < 140.dp
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(if (small) 36.dp else 48.dp)
                    .clip(CircleShape)
                    .background(BadgeScrim),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(if (small) 22.dp else 30.dp),
                )
            }
        }

        if (maxWidth >= BadgeMinTileWidth) {
            val text = if (plays && autoplay.activeKey == key) {
                videoTimeText(ceil((durationMs - autoplay.positionMs).coerceAtLeast(0) / 1000.0).toLong())
            } else {
                videoDurationText(durationMs)
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(BadgeScrim)
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
                if (plays && hasAudio) {
                    Icon(BonchIcons.VolumeOff, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                }
            }
        }
    }
}
