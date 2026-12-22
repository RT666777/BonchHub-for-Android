package org.bonchhub.community.feature.groupboard.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import android.text.format.Formatter
import coil3.compose.AsyncImage
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchBadge
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.PhotoViewer
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.openFile
import org.bonchhub.community.core.ui.rememberLastNonNull
import org.bonchhub.community.feature.groupboard.data.GroupAttachmentFiles
import org.bonchhub.community.feature.groupboard.domain.GroupAttachment
import org.bonchhub.community.feature.groupboard.domain.GroupBoardLimits
import org.bonchhub.community.feature.groupboard.domain.GroupPost
import org.bonchhub.community.feature.messenger.ui.components.rememberMessengerImageLoader
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun GroupPost.accent(): AccentColors = with(LocalAccentPalette.current) {
    when {
        isImportant -> orange
        isHomework -> blue
        else -> indigo
    }
}

@Composable
fun GroupPost.glyph(): ImageVector = when {
    isImportant -> BonchIcons.Warning
    isHomework -> BonchIcons.MenuBook
    else -> BonchIcons.Campaign
}

@Composable
fun GroupImportantBadge(modifier: Modifier = Modifier) {
    val orange = LocalAccentPalette.current.orange
    BonchBadge(
        text = stringResource(R.string.group_board_important),
        container = orange.container,
        content = orange.onContainer,
        modifier = modifier,
    )
}

@Composable
fun GroupAuthorHeader(
    name: String,
    caption: String,
    modifier: Modifier = Modifier,
    avatarName: String = name,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        BonchAvatar(name = avatarName, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun GroupReadProgress(read: Int, audience: Int, modifier: Modifier = Modifier) {
    val fraction = if (audience > 0) (read.toFloat() / audience).coerceIn(0f, 1f) else 0f
    val drawn = remember { Animatable(0f) }
    LaunchedEffect(fraction) { drawn.animateTo(fraction, BonchMotion.Progress) }
    val track = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
    val fill = MaterialTheme.colorScheme.primary
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(34.dp)) {
            val stroke = 5.dp.toPx()
            val inset = stroke / 2
            val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
            drawArc(track, 0f, 360f, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(stroke))
            drawArc(fill, -90f, 360f * drawn.value, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = pluralStringResource(R.plurals.group_board_read_progress, audience, read, audience),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun GroupAttachmentsView(
    attachments: List<GroupAttachment>,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val photos = remember(attachments) { attachments.filter(GroupAttachment::isPhoto) }
    val files = remember(attachments) { attachments.filterNot(GroupAttachment::isPhoto) }
    val loader = rememberMessengerImageLoader()
    var viewerIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var loadingId by remember { mutableStateOf<Long?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val opener = remember(context) { groupAttachmentFiles(context) }
    val failed = stringResource(R.string.group_board_file_open_failed)
    val noApp = stringResource(R.string.group_board_file_no_app)
    val demo = stringResource(R.string.group_board_file_demo)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BonchListDefaults.RowSpacing)) {
        if (photos.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(BonchListDefaults.rowShape(0, if (files.isEmpty()) 1 else files.size + 1))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                photos.forEachIndexed { index, photo ->
                    val description = stringResource(R.string.group_board_photo_of, index + 1, photos.size)
                    AsyncImage(
                        model = photo.previewUrl ?: photo.url,
                        imageLoader = loader,
                        contentDescription = description,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(ThumbSize)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .clickable { viewerIndex = index },
                    )
                }
            }
        }
        files.forEachIndexed { index, file ->
            val offset = if (photos.isEmpty()) 0 else 1
            GroupFileRow(
                file = file,
                isLoading = loadingId == file.id,
                shape = BonchListDefaults.rowShape(index + offset, files.size + offset),
                onClick = {
                    if (loadingId == file.id) return@GroupFileRow
                    loadingId = file.id
                    scope.launch {
                        try {
                            val (uri, mime) = opener.fetch(file)
                            if (!context.openFile(uri, mime)) onMessage(noApp)
                        } catch (cancellation: CancellationException) {
                            throw cancellation
                        } catch (_: GroupAttachmentFiles.DemoFileException) {
                            onMessage(demo)
                        } catch (_: Exception) {
                            onMessage(failed)
                        } finally {
                            loadingId = null
                        }
                    }
                },
            )
        }
    }

    viewerIndex?.let { index ->
        PhotoViewer(
            photos = photos.map(GroupAttachment::url),
            initialIndex = index,
            onDismiss = { viewerIndex = null },
            contentDescription = null,
            imageLoader = loader,
        )
    }
}

@Composable
private fun GroupFileRow(file: GroupAttachment, isLoading: Boolean, shape: androidx.compose.ui.graphics.Shape, onClick: () -> Unit) {
    val context = LocalContext.current
    val accent = fileAccent(file.fileName)
    BonchListRow(shape = shape, onClick = onClick) {
        Box(contentAlignment = Alignment.Center) {
            BonchRowIcon(icon = fileGlyph(file.fileName), container = accent.container, tint = accent.onContainer)
            androidx.compose.animation.AnimatedVisibility(
                visible = isLoading,
                enter = fadeIn(BonchMotion.Effects),
                exit = fadeOut(BonchMotion.Effects),
            ) { CircularProgressIndicator(modifier = Modifier.size(40.dp), strokeWidth = 2.dp) }
        }
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = file.fileName,
            subtitle = Formatter.formatShortFileSize(context, file.size),
        )
    }
}

@Composable
private fun fileGlyph(name: String): ImageVector = when (name.substringAfterLast('.', "").lowercase()) {
    "pdf" -> BonchIcons.PictureAsPdf
    "xls", "xlsx" -> BonchIcons.TableChart
    "ppt", "pptx" -> BonchIcons.Slideshow
    "zip" -> BonchIcons.FolderZip
    "doc", "docx", "txt" -> BonchIcons.Description
    else -> BonchIcons.InsertDriveFile
}

@Composable
private fun fileAccent(name: String): AccentColors = with(LocalAccentPalette.current) {
    when (name.substringAfterLast('.', "").lowercase()) {
        "pdf" -> red
        "doc", "docx" -> blue
        "xls", "xlsx" -> green
        "ppt", "pptx" -> orange
        else -> cyan
    }
}

@Composable
fun GroupAttachmentsEditor(
    items: List<UploadItem>,
    onAddPhotos: (List<android.net.Uri>) -> Unit,
    onAddFiles: (List<android.net.Uri>) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val remaining = (GroupBoardLimits.MAX_ATTACHMENTS - items.size).coerceAtLeast(0)
    val photos = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(GroupBoardLimits.MAX_ATTACHMENTS),
    ) { uris -> if (uris.isNotEmpty()) onAddPhotos(uris) }
    val documents = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onAddFiles(uris)
    }
    val loader = rememberMessengerImageLoader()
    val resources = LocalContext.current.resources

    Column(modifier = modifier.fillMaxWidth()) {
        BonchSectionHeader(
            text = if (items.isEmpty()) {
                stringResource(R.string.group_board_attachments)
            } else {
                stringResource(R.string.group_board_attachments_count, items.size, GroupBoardLimits.MAX_ATTACHMENTS)
            },
        )
        val addPhotos = { photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        val addFiles = { documents.launch(AcceptedDocuments) }
        AnimatedContent(
            targetState = items.isEmpty(),
            transitionSpec = {
                (fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects))
                    .using(SizeTransform(clip = false) { _, _ -> BonchMotion.Expand })
            },
            label = "attachments-editor",
        ) { empty ->
            if (empty) {
                Column {
                    Column(verticalArrangement = Arrangement.spacedBy(BonchListDefaults.RowSpacing)) {
                        AddRow(BonchIcons.AddPhotoAlternate, stringResource(R.string.group_board_add_photo_row), BonchListDefaults.rowShape(0, 2), addPhotos)
                        AddRow(BonchIcons.AttachFile, stringResource(R.string.group_board_add_file_row), BonchListDefaults.rowShape(1, 2), addFiles)
                    }
                    BonchSectionFooter(stringResource(R.string.group_board_attachments_footer, GroupBoardLimits.MAX_ATTACHMENTS))
                }
            } else {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(BonchListDefaults.RowShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(items, key = UploadItem::localId) { item ->
                        UploadTile(item, loader, onRemove, Modifier.animateItem())
                    }
                    if (remaining > 0) {
                        item(key = "add-photo") {
                            AddTile(BonchIcons.AddPhotoAlternate, stringResource(R.string.group_board_add_photo), addPhotos, Modifier.animateItem())
                        }
                        item(key = "add-file") {
                            AddTile(BonchIcons.AttachFile, stringResource(R.string.group_board_add_file), addFiles, Modifier.animateItem())
                        }
                    }
                }
            }
        }
        val failing = items.firstOrNull { it.failure != null }
        val failure = failing?.let { item ->
            val reason = when (item.failure) {
                UploadFailure.TOO_BIG -> resources.getString(R.string.group_board_attachment_too_big)
                UploadFailure.UNREADABLE -> resources.getString(R.string.group_board_attachment_unreadable)
                else -> resources.getString(R.string.group_board_attachment_upload_failed)
            }
            resources.getString(R.string.group_board_attachment_failed, item.fileName, reason)
        }
        val failureLine = rememberLastNonNull(failure).orEmpty()
        androidx.compose.animation.AnimatedVisibility(
            visible = failing != null,
            enter = expandVertically(BonchMotion.Expand) + fadeIn(BonchMotion.Effects),
            exit = shrinkVertically(BonchMotion.Expand) + fadeOut(BonchMotion.Effects),
        ) {
            Text(
                text = failureLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
        }
    }
}

@Composable
private fun UploadTile(item: UploadItem, loader: coil3.ImageLoader, onRemove: (String) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(TileSize)
            .clip(RoundedCornerShape(14.dp))
            .background(scheme.surfaceContainerHighest),
    ) {
        val photoModel: Any? = item.preview ?: item.attachment?.takeIf { it.isPhoto }?.let { it.previewUrl ?: it.url }
        if (item.isPhoto && photoModel != null) {
            AsyncImage(
                model = photoModel,
                imageLoader = loader,
                contentDescription = item.fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(fileGlyph(item.fileName), contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                Spacer(Modifier.size(4.dp))
                Text(
                    text = item.fileName,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = item.isUploading,
            enter = fadeIn(BonchMotion.Effects),
            exit = fadeOut(BonchMotion.Effects),
            modifier = Modifier.matchParentSize(),
        ) {
            Box(
                modifier = Modifier.fillMaxSize().background(scheme.scrim.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp, color = scheme.inverseOnSurface) }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = !item.isUploading && item.failure != null,
            enter = fadeIn(BonchMotion.Effects),
            exit = fadeOut(BonchMotion.Effects),
            modifier = Modifier.matchParentSize(),
        ) {
            Box(
                modifier = Modifier.fillMaxSize().background(scheme.errorContainer.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Default.Warning, contentDescription = null, tint = scheme.onErrorContainer) }
        }
        val removeLabel = stringResource(R.string.group_board_attachment_remove, item.fileName)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(scheme.scrim.copy(alpha = 0.6f))
                .clickable { onRemove(item.localId) }
                .semantics { contentDescription = removeLabel },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Close, contentDescription = null, tint = scheme.inverseOnSurface, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun AddTile(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .size(TileSize)
            .clip(RoundedCornerShape(14.dp))
            .background(scheme.surfaceContainerHighest)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.size(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = scheme.primary)
    }
}

@Composable
private fun AddRow(icon: ImageVector, label: String, shape: androidx.compose.ui.graphics.Shape, onClick: () -> Unit) {
    BonchListRow(shape = shape, onClick = onClick) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        BonchRowText(title = label, titleColor = MaterialTheme.colorScheme.primary)
    }
}

private val ThumbSize: Dp = 76.dp
private val TileSize: Dp = 76.dp

private val AcceptedDocuments = arrayOf(
    "application/pdf",
    "application/msword",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.ms-excel",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.ms-powerpoint",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "text/plain",
    "application/zip",
)

private fun groupAttachmentFiles(context: Context): GroupAttachmentFiles =
    EntryPointAccessors.fromApplication(context, GroupAttachmentFilesEntryPoint::class.java).files()

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface GroupAttachmentFilesEntryPoint {
    fun files(): GroupAttachmentFiles
}
