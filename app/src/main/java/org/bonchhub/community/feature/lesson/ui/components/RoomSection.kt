package org.bonchhub.community.feature.lesson.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.lesson.domain.RoomPhoto

private val ThumbnailSize = 150.dp

private val ThumbnailShape = RoundedCornerShape(14.dp)

@Composable
fun RoomSection(
    room: String,
    photos: List<RoomPhoto>?,
    canOpenMap: Boolean,
    canAddPhoto: Boolean,
    isUploading: Boolean,
    photoSubmitted: Boolean,
    onOpenMap: () -> Unit,
    onAddPhoto: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accents = LocalAccentPalette.current
    var openedPhoto by rememberSaveable { mutableIntStateOf(NO_PHOTO_OPEN) }

    BonchListSection(
        modifier = modifier,
        header = stringResource(R.string.lesson_room),
        footer = when {
            photoSubmitted -> stringResource(R.string.lesson_photo_pending)
            photos?.isEmpty() == true && canAddPhoto -> stringResource(R.string.lesson_photos_empty)
            else -> null
        },
    ) {
        val hasRoom = room.isNotEmpty()
        BonchListRow(
            shape = BonchListDefaults.RowShape,
            onClick = onOpenMap.takeIf { canOpenMap },
        ) {
            BonchRowIcon(
                icon = Icons.Default.Place,
                container = accents.red.container,
                tint = accents.red.accent,
                enabled = hasRoom,
            )
            Spacer(Modifier.size(12.dp))
            BonchRowText(
                title = if (hasRoom) room else stringResource(R.string.lesson_room_unknown),
                subtitle = stringResource(R.string.lesson_room_on_map).takeIf { canOpenMap },
            )
            if (canOpenMap) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline,
                )
            }
        }

        if (photos != null && (photos.isNotEmpty() || canAddPhoto)) {
            Spacer(Modifier.height(8.dp))
            PhotoStrip(
                photos = photos,
                canAdd = canAddPhoto,
                isUploading = isUploading,
                onAdd = onAddPhoto,
                onOpen = { index -> openedPhoto = index },
            )
        }
    }

    if (openedPhoto != NO_PHOTO_OPEN && photos != null && photos.isNotEmpty()) {
        RoomPhotoViewer(
            photos = photos,
            initialIndex = openedPhoto.coerceIn(photos.indices),
            onDismiss = { openedPhoto = NO_PHOTO_OPEN },
        )
    }
}

@Composable
internal fun PhotoStrip(
    photos: List<RoomPhoto>,
    canAdd: Boolean,
    isUploading: Boolean,
    onAdd: () -> Unit,
    onOpen: (Int) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (canAdd) {
            item(key = "add") {
                AddPhotoTile(isUploading = isUploading, onClick = onAdd)
            }
        }
        itemsIndexed(photos, key = { _, photo -> photo.id }) { index, photo ->
            AsyncImage(
                model = photo.url,
                contentDescription = stringResource(R.string.lesson_room_photo),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(ThumbnailSize)
                    .clip(ThumbnailShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .clickable { onOpen(index) },
            )
        }
    }
}

@Composable
private fun AddPhotoTile(isUploading: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(ThumbnailSize)
            .clip(ThumbnailShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(enabled = !isUploading, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isUploading) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.size(4.dp))
                Text(
                    text = stringResource(R.string.lesson_photo_add),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

private const val NO_PHOTO_OPEN = -1
