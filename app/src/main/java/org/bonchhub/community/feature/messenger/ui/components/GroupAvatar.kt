package org.bonchhub.community.feature.messenger.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.media.MessengerImageLoader
import org.bonchhub.community.feature.messenger.domain.GroupPhoto
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@Composable
fun GroupAvatar(
    title: String,
    photo: GroupPhoto?,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.size(size).clip(CircleShape), contentAlignment = Alignment.Center) {
        BonchAvatar(name = title, size = size)
        if (photo != null) {
            val placeholder = remember(photo.placeholder) { decodePlaceholder(photo.placeholder) }
            if (placeholder != null) {
                Image(
                    bitmap = placeholder,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize().blur(size * PlaceholderBlur),
                )
            }
            AsyncImage(
                model = photo.thumbnailUrl,
                imageLoader = rememberMessengerImageLoader(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

private const val PlaceholderBlur = 0.04f

internal fun decodePlaceholder(base64: String?): ImageBitmap? {
    if (base64.isNullOrBlank()) return null
    return runCatching {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()
}

@Composable
fun rememberMessengerImageLoader(): ImageLoader {
    val context = LocalContext.current
    return remember(context) { messengerImageLoader(context) }
}

private fun messengerImageLoader(context: Context): ImageLoader =
    EntryPointAccessors.fromApplication(context, MessengerImageEntryPoint::class.java).imageLoader()

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface MessengerImageEntryPoint {
    @MessengerImageLoader
    fun imageLoader(): ImageLoader
}
