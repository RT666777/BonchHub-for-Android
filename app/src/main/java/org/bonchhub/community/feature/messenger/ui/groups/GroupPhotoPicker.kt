package org.bonchhub.community.feature.messenger.ui.groups

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.feature.messenger.domain.GroupPhoto
import org.bonchhub.community.feature.messenger.ui.components.GroupAvatar

@Composable
fun GroupPhotoPicker(
    draft: ByteArray?,
    current: GroupPhoto?,
    title: String,
    size: Dp,
    isPreparing: Boolean,
    onPicked: (Uri) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(onPicked)
    }
    val description = stringResource(
        if (draft == null && current == null) R.string.group_photo_pick else R.string.group_photo_change,
    )
    val preview = remember(draft) {
        draft?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull() }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .clickable(enabled = enabled && !isPreparing) {
                launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        when {
            preview != null -> Image(
                bitmap = preview,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size),
            )
            current != null -> GroupAvatar(title = title, photo = current, size = size)
            else -> Box(
                modifier = Modifier.size(size).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = BonchIcons.PhotoCamera,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(size * 0.38f),
                )
            }
        }
        if (isPreparing) {
            Box(
                modifier = Modifier.size(size).background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(size * 0.36f))
            }
        }
    }
}

const val GROUP_PHOTO_SIDE = 1024

const val GROUP_PHOTO_MAX_BYTES = 1_500_000
