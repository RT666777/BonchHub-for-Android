package org.bonchhub.community.core.designsystem.component

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import org.bonchhub.community.core.media.StatusEmoji

val StatusEmojiSize = 18.dp

@Composable
fun StatusEmojiIcon(
    emoji: StatusEmoji,
    modifier: Modifier = Modifier,
    size: Dp = StatusEmojiSize,
) {
    when (emoji) {
        is StatusEmoji.Unicode -> Text(
            text = emoji.glyph,
            fontSize = size.value.sp,
            modifier = modifier,
        )

        is StatusEmoji.Custom -> AsyncImage(
            model = emoji.url,
            contentDescription = null,
            modifier = modifier.size(size),
        )
    }
}
