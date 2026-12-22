package org.bonchhub.community.feature.messenger.ui.chat

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.PhotoViewer
import org.bonchhub.community.core.designsystem.component.ViewerMedia
import org.bonchhub.community.core.designsystem.component.ViewerVideo
import org.bonchhub.community.feature.messenger.data.messengerVideoLinks
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.core.ui.formatChatTime
import org.bonchhub.community.core.ui.formatFullDate
import org.bonchhub.community.feature.messenger.domain.ChatMessage
import org.bonchhub.community.feature.messenger.domain.MessagePhoto
import org.bonchhub.community.feature.messenger.ui.components.rememberMessengerImageLoader
import java.io.File
import java.time.LocalDate
import java.util.UUID

@Stable
class PhotoPickers(val gallery: (room: Int) -> Unit, val camera: () -> Unit, val videoCamera: () -> Unit)

@Composable
fun rememberPhotoPickers(onPicked: (List<Uri>) -> Unit): PhotoPickers {
    val context = LocalContext.current
    var cameraFile by rememberSaveable { mutableStateOf<String?>(null) }
    val many = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK)) { uris ->
        if (uris.isNotEmpty()) onPicked(uris)
    }
    val one = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPicked(listOf(uri))
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val path = cameraFile
        cameraFile = null
        if (taken && path != null) onPicked(listOf(Uri.fromFile(File(path))))
    }
    val videoCamera = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { taken ->
        val path = cameraFile
        cameraFile = null
        if (taken && path != null) onPicked(listOf(FileProvider.getUriForFile(context, "${context.packageName}.files", File(path))))
    }
    fun shoot(extension: String, launch: (Uri) -> Unit) {
        val directory = File(context.cacheDir, CAMERA_FOLDER).apply { mkdirs() }
        val file = File(directory, "${UUID.randomUUID()}.$extension")
        cameraFile = file.absolutePath
        launch(FileProvider.getUriForFile(context, "${context.packageName}.files", file))
    }
    return remember(many, one, camera, videoCamera) {
        PhotoPickers(
            gallery = { room ->
                val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                if (room <= 1) one.launch(request) else many.launch(request)
            },
            camera = { shoot("jpg", camera::launch) },
            videoCamera = { shoot("mp4", videoCamera::launch) },
        )
    }
}

private const val MAX_PICK = 10

private const val CAMERA_FOLDER = "messenger_camera"

@Composable
fun AlbumViewer(
    message: ChatMessage,
    initialIndex: Int,
    author: String,
    today: LocalDate,
    savedKeys: Set<String>,
    canDelete: Boolean,
    onSave: (MessagePhoto) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val photos = message.photos
    val sentDate = message.sentAt.atZone(UniversityZone).toLocalDate()
    val day = when (sentDate) {
        today -> stringResource(R.string.chat_day_today)
        today.minusDays(1) -> stringResource(R.string.chat_day_yesterday)
        else -> formatFullDate(sentDate)
    }
    val stamp = "$day, ${formatChatTime(message.sentAt)}"
    val caption = message.body?.takeIf { it.isNotBlank() }
    val context = LocalContext.current
    PhotoViewer(
        media = remember(photos) {
            val links = context.messengerVideoLinks()
            photos.map { photo ->
                ViewerMedia(
                    model = photo.fullModel.orEmpty(),
                    video = photo.video?.let { video ->
                        links.streamOf(photo)?.let { ViewerVideo(it, video.durationMs) }
                    },
                )
            }
        },
        initialIndex = initialIndex,
        onDismiss = onDismiss,
        contentDescription = caption ?: stringResource(R.string.chat_photo),
        imageLoader = rememberMessengerImageLoader(),
        header = { page ->
            Column {
                Text(
                    text = author,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (photos.size > 1) {
                        stringResource(
                            R.string.chat_viewer_subtitle,
                            stringResource(R.string.photo_position, page + 1, photos.size),
                            stamp,
                        )
                    } else {
                        stamp
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1,
                )
            }
        },
        footer = { page ->
            Column(Modifier.fillMaxWidth()) {
                if (caption != null) ViewerCaption(caption)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val photo = photos.getOrNull(page)
                    val saved = photo != null && photo.key in savedKeys
                    IconButton(onClick = { if (photo != null && !saved) onSave(photo) }) {
                        AnimatedContent(
                            targetState = saved,
                            transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
                            label = "viewer-save",
                        ) { done ->
                            Icon(
                                imageVector = if (done) Icons.Default.Check else BonchIcons.Download,
                                contentDescription = stringResource(
                                    if (done) R.string.chat_viewer_saved else R.string.chat_viewer_save,
                                ),
                                tint = Color.White,
                            )
                        }
                    }
                    if (canDelete) {
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = stringResource(R.string.chat_viewer_delete),
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun ViewerCaption(caption: String) {
    var expanded by remember { mutableStateOf(false) }
    Text(
        text = caption,
        style = MaterialTheme.typography.bodyMedium,
        color = Color.White,
        maxLines = if (expanded) Int.MAX_VALUE else 3,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 240.dp)
            .then(if (expanded) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .clickable { expanded = !expanded }
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
