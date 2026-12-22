package org.bonchhub.community.feature.wall.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.PhotoViewer
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.wall.data.AttachmentItem
import org.bonchhub.community.feature.wall.domain.WALL_MAX_POST_PHOTOS
import org.bonchhub.community.feature.wall.domain.WALL_POST_MAX_LENGTH
import org.bonchhub.community.feature.wall.ui.WallComposer

private const val COUNTER_VISIBLE_FROM = WALL_POST_MAX_LENGTH - 200

private val PhotoTileSize = 76.dp
private val PhotoTileShape = RoundedCornerShape(12.dp)

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun WallComposerCard(
    composer: WallComposer,
    placeholder: String,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    onCancelEditing: (() -> Unit)? = null,
) {
    val items by composer.attachments.items.collectAsStateWithLifecycle()
    val isPublishing by composer.isPublishing.collectAsStateWithLifecycle()
    val error by composer.error.collectAsStateWithLifecycle()
    val haptics = LocalHaptics.current
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    val focusRequester = remember { FocusRequester() }
    var text by remember(composer) { mutableStateOf(composer.text.text.toString()) }
    var viewing by rememberSaveable { mutableStateOf<Int?>(null) }
    var tileMenu by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(composer) {
        snapshotFlow { composer.text.text.toString() }.collect { text = it }
    }
    val bringIntoView = remember { BringIntoViewRequester() }
    val imeVisible = WindowInsets.isImeVisible
    LaunchedEffect(isFocused, imeVisible) {
        if (isFocused) {
            withFrameNanos { }
            bringIntoView.bringIntoView()
        }
    }
    LaunchedEffect(composer) {
        if (composer.isEditing) focusRequester.requestFocus()
    }

    val pickOne = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { composer.attachments.add(listOf(it)) }
    }
    val pickSeveral = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(WALL_MAX_POST_PHOTOS),
    ) { uris -> if (uris.isNotEmpty()) composer.attachments.add(uris) }
    val pickPhotos: () -> Unit = {
        val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        if (composer.attachments.remainingSlots > 1) pickSeveral.launch(request) else pickOne.launch(request)
    }

    val expanded = isFocused || composer.isEditing || text.isNotBlank() || items.isNotEmpty()
    val canSubmit = composer.canSubmit(text, items, isPublishing)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(BonchListDefaults.RowShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .animateContentSize(BonchMotion.Expand)
            .bringIntoViewRequester(bringIntoView)
            .padding(vertical = 4.dp),
    ) {
        if (composer.isEditing && onCancelEditing != null) {
            EditingBanner(onCancel = onCancelEditing)
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            TextField(
                state = composer.text,
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                placeholder = { Text(placeholder) },
                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = 12),
                interactionSource = interaction,
                textStyle = MaterialTheme.typography.bodyLarge,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                ),
            )
            if (items.isEmpty()) {
                IconButton(onClick = pickPhotos, modifier = Modifier.padding(end = 4.dp)) {
                    Icon(
                        imageVector = BonchIcons.AddPhotoAlternate,
                        contentDescription = stringResource(R.string.wall_composer_add_photo),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = items.isNotEmpty(),
            enter = expandVertically(BonchMotion.Expand) + fadeIn(BonchMotion.Effects),
            exit = shrinkVertically(BonchMotion.Expand) + fadeOut(BonchMotion.Effects),
        ) {
            PhotoStrip(
                items = items,
                canAdd = items.size < WALL_MAX_POST_PHOTOS,
                onAdd = pickPhotos,
                onOpen = { index -> viewing = index },
                onRetry = composer.attachments::retry,
                onRemove = composer.attachments::remove,
                onLongPress = { id ->
                    haptics.tick()
                    tileMenu = id
                },
            )
        }

        AnimatedVisibility(
            visible = error != null,
            enter = expandVertically(BonchMotion.Expand) + fadeIn(BonchMotion.Effects),
            exit = shrinkVertically(BonchMotion.Expand) + fadeOut(BonchMotion.Effects),
        ) {
            error?.let {
                Text(
                    text = wallErrorText(it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(BonchMotion.Expand) + fadeIn(BonchMotion.Effects),
            exit = shrinkVertically(BonchMotion.Expand) + fadeOut(BonchMotion.Effects),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                if (text.length >= COUNTER_VISIBLE_FROM) {
                    Text(
                        text = stringResource(R.string.wall_composer_counter, text.length, WALL_POST_MAX_LENGTH),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (text.length > WALL_POST_MAX_LENGTH) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Button(
                    onClick = {
                        haptics.confirm()
                        onSubmit()
                    },
                    enabled = canSubmit,
                ) {
                    if (isPublishing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        stringResource(
                            if (composer.isEditing) R.string.wall_composer_save else R.string.wall_composer_publish,
                        ),
                    )
                }
            }
        }
    }

    viewing?.let { index ->
        val models = items.mapNotNull { it.displayModel }
        if (models.isNotEmpty()) {
            PhotoViewer(
                photos = models,
                initialIndex = index,
                onDismiss = { viewing = null },
                contentDescription = stringResource(R.string.wall_post_photo),
            )
        }
    }

    tileMenu?.let { id ->
        val index = items.indexOfFirst { it.id == id }
        if (index < 0) {
            LaunchedEffect(id) { tileMenu = null }
        } else {
            BonchActionSheet(
                onDismiss = { tileMenu = null },
                actions = buildList {
                    if (index > 0) {
                        add(
                            BonchAction(icon = BonchIcons.Star, label = stringResource(R.string.wall_photo_make_first)) {
                                tileMenu = null
                                composer.attachments.move(index, 0)
                            },
                        )
                    }
                    add(
                        BonchAction(
                            icon = Icons.Default.Close,
                            label = stringResource(R.string.wall_photo_remove),
                            isDestructive = true,
                        ) {
                            tileMenu = null
                            composer.attachments.remove(id)
                        },
                    )
                },
            )
        }
    }
}

@Composable
private fun EditingBanner(onCancel: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.Edit,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.wall_composer_editing),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onCancel) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.wall_composer_cancel_edit),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoStrip(
    items: List<AttachmentItem>,
    canAdd: Boolean,
    onAdd: () -> Unit,
    onOpen: (Int) -> Unit,
    onRetry: (String) -> Unit,
    onRemove: (String) -> Unit,
    onLongPress: (String) -> Unit,
) {
    LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
            val failed = item.state is AttachmentItem.State.Failed
            val busy = item.state == AttachmentItem.State.Preparing || item.state == AttachmentItem.State.Uploading
            Box(
                modifier = Modifier
                    .animateItem()
                    .size(PhotoTileSize)
                    .clip(PhotoTileShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .combinedClickable(
                        onClick = { if (failed) onRetry(item.id) else onOpen(index) },
                        onLongClick = { onLongPress(item.id) },
                    ),
            ) {
                item.displayModel?.let { model ->
                    AsyncImage(
                        model = model,
                        contentDescription = stringResource(R.string.wall_post_photo),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (busy || failed) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (busy) {
                            val uploading = stringResource(R.string.wall_photo_uploading)
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp).semantics { contentDescription = uploading },
                                strokeWidth = 2.5.dp,
                                color = Color.White,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.wall_photo_retry),
                                tint = Color.White,
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable(role = Role.Button) { onRemove(item.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.wall_photo_remove),
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        if (canAdd) {
            item(key = "add") {
                Box(
                    modifier = Modifier
                        .animateItem()
                        .size(PhotoTileSize)
                        .clip(PhotoTileShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .clickable(role = Role.Button, onClick = onAdd),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = BonchIcons.AddPhotoAlternate,
                        contentDescription = stringResource(R.string.wall_composer_add_photo),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
