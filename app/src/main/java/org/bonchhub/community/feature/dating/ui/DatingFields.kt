package org.bonchhub.community.feature.dating.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import org.bonchhub.community.core.designsystem.component.BonchDateSheet
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.rememberSheetCloser
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.dating.domain.DatingAudience
import org.bonchhub.community.feature.dating.domain.DatingCatalog
import org.bonchhub.community.feature.dating.domain.DatingGender
import org.bonchhub.community.feature.dating.domain.DatingMode
import org.bonchhub.community.feature.dating.domain.DatingPhoto
import org.bonchhub.community.feature.dating.domain.DatingPromptAnswer
import org.bonchhub.community.feature.dating.domain.DatingRules
import org.bonchhub.community.feature.dating.domain.DatingRules.codePointCount
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

private val ModesFieldOrder = listOf(DatingMode.FRIENDSHIP, DatingMode.STUDY, DatingMode.RELATIONSHIP)

@Composable
fun DatingModesField(modes: List<DatingMode>, onChange: (List<DatingMode>) -> Unit) {
    val haptics = LocalHaptics.current
    val count = ModesFieldOrder.size
    Column(verticalArrangement = Arrangement.spacedBy(BonchListDefaults.RowSpacing)) {
        ModesFieldOrder.forEachIndexed { index, mode ->
            val on = mode in modes
            val shape = BonchListDefaults.rowShape(index, count)
            val wash by animateColorAsState(
                if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else Color.Transparent,
                BonchMotion.EffectsColor,
                label = "mode",
            )
            val accent by animateColorAsState(
                if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                BonchMotion.EffectsColor,
                label = "mode-title",
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .background(wash)
                    .toggleable(value = on, role = Role.Checkbox) {
                        haptics.toggle(!on)
                        onChange(if (on) modes - mode else modes + mode)
                    }
                    .padding(horizontal = 16.dp, vertical = 16.dp),
            ) {
                Icon(
                    if (on) mode.selectedIcon else mode.icon,
                    contentDescription = null,
                    tint = if (on) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(26.dp),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(mode.lookingForRes), style = MaterialTheme.typography.titleMedium, color = accent)
                    Text(stringResource(mode.subtitleRes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private val BirthFormat = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("ru"))

@Composable
fun DatingBirthDateField(birthDate: LocalDate?, today: LocalDate, onChange: (LocalDate) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val haptics = LocalHaptics.current
    BonchListRow(shape = BonchListDefaults.RowShape, onClick = { picking = true }) {
        BonchRowText(
            title = stringResource(R.string.dating_birth_title),
            subtitle = birthDate?.let { date ->
                stringResource(R.string.dating_birth_value, BirthFormat.format(date), yearsText(DatingRules.age(date, today)))
            },
        )
        AnimatedVisibility(visible = birthDate == null, enter = fadeIn(BonchMotion.Effects), exit = fadeOut(BonchMotion.Effects)) {
            Text(
                stringResource(R.string.dating_birth_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
    }
    if (picking) {
        val bounds = remember(today) { DatingRules.birthDateBounds(today) }
        BonchDateSheet(
            title = stringResource(R.string.dating_wizard_birth),
            initial = birthDate,
            onPick = { date ->
                haptics.confirm()
                onChange(date)
            },
            onDismiss = { picking = false },
            earliest = bounds.start,
            latest = bounds.endInclusive,
            displayedMonth = bounds.endInclusive,
        )
    }
}

@Composable
fun DatingGenderField(
    gender: DatingGender?,
    audience: DatingAudience?,
    onGender: (DatingGender) -> Unit,
    onAudience: (DatingAudience) -> Unit,
    showsNote: Boolean = true,
) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldCaption(stringResource(R.string.dating_gender_me))
            Choice(DatingGender.entries, gender, { stringResource(it.titleRes) }, onGender)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldCaption(stringResource(R.string.dating_gender_show))
            Choice(DatingAudience.entries, audience, { stringResource(it.titleRes) }, onAudience)
        }
        if (showsNote) {
            Text(stringResource(R.string.dating_gender_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FieldCaption(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun <T> Choice(values: List<T>, current: T?, title: @Composable (T) -> String, onSelect: (T) -> Unit) {
    val haptics = LocalHaptics.current
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        values.forEachIndexed { index, value ->
            val on = value == current
            SegmentedButton(
                selected = on,
                onClick = {
                    if (!on) haptics.tick()
                    onSelect(value)
                },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = values.size),
                colors = datingSegmentColors(),
                modifier = Modifier.height(48.dp),
            ) {
                Text(title(value), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun DatingPhotoGrid(
    photos: List<DatingPhoto>,
    onChange: (List<DatingPhoto>) -> Unit,
    upload: suspend (Uri) -> DatingPhoto,
    errorText: (Throwable) -> String,
) {
    val scope = rememberCoroutineScope()
    var uploading by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var actionsFor by remember { mutableStateOf<DatingPhoto?>(null) }
    val current = androidx.compose.runtime.rememberUpdatedState(photos)
    val free = (DatingRules.MAX_PHOTOS - photos.size - uploading).coerceAtLeast(0)
    val uploadingLabel = stringResource(R.string.dating_photo_uploading)

    val pick = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = DatingRules.MAX_PHOTOS),
    ) { uris ->
        val accepted = uris.take((DatingRules.MAX_PHOTOS - current.value.size - uploading).coerceAtLeast(0))
        if (accepted.isEmpty()) return@rememberLauncherForActivityResult
        uploading += accepted.size
        scope.launch {
            for (uri in accepted) {
                try {
                    val photo = upload(uri)
                    onChange(current.value + photo)
                } catch (cancellation: kotlinx.coroutines.CancellationException) {
                    throw cancellation
                } catch (failure: Exception) {
                    error = errorText(failure)
                } finally {
                    uploading -= 1
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val spacing = 8.dp
            val cell = (maxWidth - spacing * 2) / 3
            val cellHeight = cell / DatingRules.PHOTO_ASPECT
            val frames = listOf(
                Triple(0, 0, 2), Triple(2, 0, 1), Triple(2, 1, 1), Triple(0, 2, 1), Triple(1, 2, 1), Triple(2, 2, 1),
            )
            Box(Modifier.fillMaxWidth().height(cellHeight * 3 + spacing * 2)) {
                frames.forEachIndexed { slot, (column, row, span) ->
                    val width = cell * span + spacing * (span - 1)
                    val height = cellHeight * span + spacing * (span - 1)
                    val shape = if (slot == 0) DatingMetrics.InnerShape else DatingMetrics.ThumbShape
                    val tile = Modifier
                        .offset(x = (cell + spacing) * column, y = (cellHeight + spacing) * row)
                        .size(width, height)
                        .clip(shape)
                    val photo = photos.getOrNull(slot)
                    when {
                        photo != null -> PhotoTile(photo, slot, tile, onRemove = { onChange(photos - photo) }, onClick = { actionsFor = photo })
                        slot < photos.size + uploading -> Box(
                            tile.background(MaterialTheme.colorScheme.surfaceContainerHighest).semantics {
                                contentDescription = uploadingLabel
                            },
                            contentAlignment = Alignment.Center,
                        ) { CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(24.dp)) }
                        else -> AddTile(slot == 0, shape, tile) {
                            error = null
                            if (free > 0) pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    }
                }
            }
        }
        Text(
            error ?: stringResource(if (photos.size > 1) R.string.dating_photos_hint_reorder else R.string.dating_photos_hint),
            style = MaterialTheme.typography.bodySmall,
            color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    actionsFor?.let { photo ->
        val index = photos.indexOf(photo)
        if (index < 0) {
            actionsFor = null
            return@let
        }
        fun move(to: Int) {
            val reordered = photos.toMutableList().apply { removeAt(index); add(to.coerceIn(0, size), photo) }
            onChange(reordered)
        }
        BonchActionSheet(
            actions = buildList {
                if (index > 0) {
                    add(BonchAction(BonchIcons.Star, stringResource(R.string.dating_photo_actions_make_main)) { move(0) })
                }
                if (index > 1) {
                    add(BonchAction(BonchIcons.ArrowUpward, stringResource(R.string.dating_photo_actions_earlier)) { move(index - 1) })
                }
                if (index < photos.size - 1) {
                    add(BonchAction(BonchIcons.ArrowDownward, stringResource(R.string.dating_photo_actions_later)) { move(index + 1) })
                }
                add(BonchAction(Icons.Filled.Delete, stringResource(R.string.dating_photo_actions_remove), isDestructive = true) { onChange(photos - photo) })
            },
            onDismiss = { actionsFor = null },
        )
    }
}

@Composable
private fun PhotoTile(photo: DatingPhoto, slot: Int, modifier: Modifier, onRemove: () -> Unit, onClick: () -> Unit) {
    Box(modifier.clickable(onClick = onClick)) {
        DatingPhotoView(photo, Modifier.fillMaxSize())
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .size(44.dp)
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.dating_photo_remove, slot + 1), onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.dating_photo_remove, slot + 1), tint = Color.White, modifier = Modifier.size(16.dp))
            }
        }
        if (slot == 0) {
            Text(
                stringResource(R.string.dating_main_photo),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun AddTile(large: Boolean, shape: RoundedCornerShape, modifier: Modifier, onClick: () -> Unit) {
    val dash = MaterialTheme.colorScheme.outline
    Box(
        modifier
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .drawDashedBorder(dash, shape)
            .clickable(onClickLabel = stringResource(R.string.dating_photo_add), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Add,
            contentDescription = stringResource(R.string.dating_photo_add),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(if (large) 36.dp else 28.dp),
        )
    }
}

private fun Modifier.drawDashedBorder(color: Color, shape: RoundedCornerShape): Modifier =
    drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val stroke = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
        onDrawWithContent {
            drawContent()
            drawOutline(outline, color.copy(alpha = 0.5f), style = stroke)
        }
    }

@Composable
fun DatingPromptsField(answers: List<DatingPromptAnswer>, onChange: (List<DatingPromptAnswer>) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    var replacing by remember { mutableStateOf<String?>(null) }
    var actionsFor by remember { mutableStateOf<String?>(null) }
    var pendingFocus by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        answers.forEach { answer ->
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(BonchListDefaults.RowShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(start = 16.dp, top = 4.dp, bottom = 12.dp, end = 4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(DatingCatalogText.prompt(answer.promptId)),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { actionsFor = answer.promptId }) {
                        Icon(BonchIcons.MoreHoriz, contentDescription = stringResource(R.string.dating_prompt_actions))
                    }
                }
                val focus = remember { FocusRequester() }
                LaunchedEffect(pendingFocus) {
                    if (pendingFocus == answer.promptId) {
                        focus.requestFocus()
                        pendingFocus = null
                    }
                }
                BasicTextField(
                    value = answer.answer,
                    onValueChange = { text ->
                        val clamped = DatingRules.clamp(text, DatingRules.ANSWER_LIMIT)
                        onChange(answers.map { if (it.promptId == answer.promptId) it.copy(answer = clamped) else it })
                    },
                    textStyle = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth().padding(end = 12.dp, top = 2.dp, bottom = 4.dp).focusRequester(focus),
                    decorationBox = { field ->
                        Box {
                            if (answer.answer.isEmpty()) {
                                Text(
                                    stringResource(R.string.dating_prompt_answer),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            field()
                        }
                    },
                )
                val written = answer.answer.codePointCount()
                AnimatedVisibility(visible = written > 0, enter = fadeIn(BonchMotion.Effects), exit = fadeOut(BonchMotion.Effects)) {
                    Text(
                        stringResource(R.string.dating_counter, written.coerceAtLeast(1), DatingRules.ANSWER_LIMIT),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth().padding(end = 12.dp),
                    )
                }
            }
        }
        if (answers.size < DatingRules.MAX_ANSWERS) {
            OutlinedButton(
                onClick = {
                    replacing = null
                    picking = true
                },
                shape = BonchListDefaults.RowShape,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text(stringResource(if (answers.isEmpty()) R.string.dating_prompt_pick else R.string.dating_prompt_add), style = MaterialTheme.typography.titleMedium)
            }
        }
    }

    actionsFor?.let { id ->
        BonchActionSheet(
            title = stringResource(DatingCatalogText.prompt(id)),
            actions = listOf(
                BonchAction(Icons.Filled.Refresh, stringResource(R.string.dating_prompt_other)) {
                    replacing = id
                    picking = true
                },
                BonchAction(Icons.Filled.Delete, stringResource(R.string.dating_prompt_remove), isDestructive = true) {
                    onChange(answers.filterNot { it.promptId == id })
                },
            ),
            onDismiss = { actionsFor = null },
        )
    }
    if (picking) {
        PromptPicker(
            excluded = answers.map { it.promptId }.toSet(),
            onPick = { prompt ->
                val target = replacing
                onChange(
                    if (target != null) {
                        answers.map { if (it.promptId == target) it.copy(promptId = prompt) else it }
                    } else {
                        answers + DatingPromptAnswer(prompt, "")
                    },
                )
                pendingFocus = prompt
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun PromptPicker(excluded: Set<String>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    BonchModalSheet(onDismissRequest = onDismiss) {
        val closer = rememberSheetCloser()
        BonchSheetColumn(title = stringResource(R.string.dating_prompt_title)) {
            val prompts = DatingCatalog.promptIds.filterNot { it in excluded }
            BonchListSection(items = prompts) { id, shape ->
                BonchListRow(shape = shape, onClick = { closer.closeThen { onPick(id) ; onDismiss() } }) {
                    BonchRowText(title = stringResource(DatingCatalogText.prompt(id)))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DatingInterestsField(
    ids: List<String>,
    onChange: (List<String>) -> Unit,
    title: String? = null,
    hint: String? = null,
) {
    val haptics = LocalHaptics.current
    val scope = rememberCoroutineScope()
    val shake = remember { Animatable(0f) }
    val full = ids.size >= DatingRules.MAX_INTERESTS
    Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (title != null) DatingFieldTitle(title, Modifier.weight(1f))
                Text(
                    stringResource(R.string.dating_interests_count, ids.size, DatingRules.MAX_INTERESTS),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (full) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer { translationX = shake.value * density },
                )
            }
            if (hint != null) {
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        DatingCatalog.interestGroups.forEach { group ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(DatingCatalogText.interestGroup(group.id)),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    group.interests.forEach { interest ->
                        val on = interest.id in ids
                        FilterChip(
                            selected = on,
                            onClick = {
                                when {
                                    on -> {
                                        haptics.tick()
                                        onChange(ids - interest.id)
                                    }
                                    !full -> {
                                        haptics.tick()
                                        onChange(ids + interest.id)
                                    }
                                    else -> {
                                        haptics.threshold()
                                        scope.launch {
                                            for (x in listOf(-8f, 8f, -5f, 5f, 0f)) shake.animateTo(x, tween(60))
                                        }
                                    }
                                }
                            },
                            label = { Text("${interest.emoji} ${stringResource(DatingCatalogText.interest(interest.id))}") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier.graphicsLayer { alpha = if (!on && full) 0.4f else 1f },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DatingAboutField(about: String, onChange: (String) -> Unit) {
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TextField(
            value = about,
            onValueChange = { onChange(DatingRules.clamp(it, DatingRules.ABOUT_LIMIT)) },
            placeholder = { Text(stringResource(R.string.dating_about_placeholder)) },
            minLines = 4,
            maxLines = 10,
            shape = BonchListDefaults.RowShape,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        val written = about.codePointCount()
        AnimatedVisibility(visible = written > 0, enter = fadeIn(BonchMotion.Effects), exit = fadeOut(BonchMotion.Effects)) {
            Text(
                stringResource(R.string.dating_counter, written.coerceAtLeast(1), DatingRules.ABOUT_LIMIT),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(end = 4.dp),
            )
        }
    }
}

@Composable
fun datingSegmentColors() = SegmentedButtonDefaults.colors(
    activeContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
    activeContentColor = MaterialTheme.colorScheme.primary,
    activeBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
    inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant,
)
