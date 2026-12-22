package org.bonchhub.community.feature.lesson.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.PhotoViewer
import org.bonchhub.community.feature.lesson.domain.RoomPhoto

@Composable
fun RoomPhotoViewer(
    photos: List<RoomPhoto>,
    initialIndex: Int,
    onDismiss: () -> Unit,
) {
    PhotoViewer(
        photos = photos.map { it.url },
        initialIndex = initialIndex,
        onDismiss = onDismiss,
        contentDescription = stringResource(R.string.lesson_room_photo),
    )
}
