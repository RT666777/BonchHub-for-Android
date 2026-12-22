package org.bonchhub.community.feature.teachertags.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSearchField
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.teachertags.domain.TeacherTag
import org.bonchhub.community.feature.teachertags.domain.TeacherTagCategory
import org.bonchhub.community.feature.teachertags.domain.TeacherTagLimitReached
import org.bonchhub.community.feature.teachertags.domain.TeacherTagMatcher
import org.bonchhub.community.feature.teachertags.domain.TeacherTagSelection
import org.bonchhub.community.feature.teachertags.domain.TeacherTagTitle

@Composable
internal fun TeacherTagPickerSheet(state: TeacherTagPickerState, controller: TeacherTagsController) {
    val selection = state.selection
    val query = rememberTextFieldState()
    val haptics = LocalHaptics.current

    BonchModalSheet(onDismissRequest = controller::onPickerCancelled, dismissible = false) {
        BackHandler(onBack = controller::onPickerCancelled)

        Column(modifier = Modifier.fillMaxWidth()) {
            PickerHeader(
                teacherName = state.target.teacherName,
                isCommitting = state.isCommitting,
                onCancel = controller::onPickerCancelled,
                onDone = controller::onPickerCommitted,
            )

            BonchSearchField(state = query, placeholder = stringResource(R.string.teacher_tags_picker_search))

            val text = query.text.toString()
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
            ) {
                val onToggle: (TeacherTag) -> Unit = { tag ->
                    if (selection.isEnabled(tag) && !state.isCommitting) {
                        haptics.tick()
                        controller.onPickerToggled(tag)
                    }
                }
                if (TeacherTagTitle.cleaned(text).isEmpty()) {
                    BrowseSections(selection = selection, onToggle = onToggle)
                } else {
                    SearchSections(
                        query = text,
                        selection = selection,
                        onToggle = onToggle,
                        onCreate = {
                            if (controller.onPickerCreated(text)) {
                                haptics.tick()
                                query.clearText()
                            }
                        },
                    )
                }
                Spacer(Modifier.height(12.dp))
            }

            PickerStatus(state = state)
        }
    }

    if (state.isConfirmingDiscard) {
        BonchConfirmSheet(
            icon = Icons.Default.Delete,
            title = stringResource(R.string.teacher_tags_discard_title),
            body = stringResource(R.string.teacher_tags_discard_body),
            confirmLabel = stringResource(R.string.teacher_tags_discard),
            isDestructive = true,
            onConfirm = controller::onPickerDiscardConfirmed,
            onDismiss = controller::onPickerDiscardDismissed,
        )
    }
}

@Composable
private fun PickerHeader(
    teacherName: String,
    isCommitting: Boolean,
    onCancel: () -> Unit,
    onDone: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onCancel, enabled = !isCommitting) {
            Text(stringResource(R.string.action_cancel))
        }
        Column(
            modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.teacher_tags_picker_title),
                style = MaterialTheme.typography.titleMedium,
            )
            if (teacherName.isNotBlank()) {
                Text(
                    text = teacherName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val saving = stringResource(R.string.teacher_tags_picker_saving)
        Button(onClick = onDone, enabled = !isCommitting) {
            if (isCommitting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp).semantics { contentDescription = saving },
                    strokeWidth = 2.dp,
                )
            } else {
                Text(stringResource(R.string.action_save))
            }
        }
    }
}

@Composable
private fun BrowseSections(selection: TeacherTagSelection, onToggle: (TeacherTag) -> Unit) {
    TeacherTagCategoryOrder.filter { it != TeacherTagCategory.CUSTOM }.forEach { category ->
        val tags = selection.tags.filter { it.category == category }
        if (tags.isNotEmpty()) {
            BonchListSection(header = stringResource(category.titleRes)) {
                ChipsTile { tags.forEach { tag -> PickerChip(tag, selection, onToggle) } }
            }
        }
    }

    val custom = selection.pool.filter { it.category == TeacherTagCategory.CUSTOM }
    BonchListSection(
        header = stringResource(TeacherTagCategory.CUSTOM.titleRes),
        footer = pluralStringResource(
            R.plurals.teacher_tags_picker_custom_footer,
            selection.limits.maxCustomTags,
            selection.limits.maxCustomTags,
        ),
    ) {
        if (custom.isEmpty()) {
            BonchListRow(shape = BonchListDefaults.RowShape) {
                Text(
                    text = stringResource(R.string.teacher_tags_picker_custom_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            ChipsTile { custom.forEach { tag -> PickerChip(tag, selection, onToggle) } }
        }
    }
}

@Composable
private fun ChipsTile(content: @Composable () -> Unit) {
    BonchListRow(
        shape = BonchListDefaults.RowShape,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    ) {
        TeacherTagFlow(modifier = Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun PickerChip(tag: TeacherTag, selection: TeacherTagSelection, onToggle: (TeacherTag) -> Unit) {
    val isSelected = selection.isSelected(tag)
    val enabled = selection.isEnabled(tag)
    val draft = stringResource(R.string.teacher_tags_picker_draft)
    TeacherTagChip(
        title = tag.title,
        isSelected = isSelected,
        isPendingReview = tag.isPendingReview,
        enabled = enabled,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Checkbox) { onToggle(tag) }
            .semantics {
                toggleableState = ToggleableState(isSelected)
                if (tag.isPendingReview) stateDescription = draft
            },
    )
}

@Composable
private fun SearchSections(
    query: String,
    selection: TeacherTagSelection,
    onToggle: (TeacherTag) -> Unit,
    onCreate: () -> Unit,
) {
    val pool = selection.pool
    val result = remember(query, pool) { TeacherTagMatcher.search(query, pool) }

    if (result.matches.isNotEmpty()) {
        BonchListSection(items = result.matches, header = stringResource(R.string.teacher_tags_picker_similar)) { tag, shape ->
            val isSelected = selection.isSelected(tag)
            val enabled = selection.isEnabled(tag)
            BonchListRow(
                shape = shape,
                onClick = { onToggle(tag) }.takeIf { enabled },
                modifier = Modifier
                    .alpha(if (enabled) 1f else DisabledAlpha)
                    .semantics(mergeDescendants = true) { toggleableState = ToggleableState(isSelected) },
            ) {
                Icon(
                    imageVector = if (tag.isPendingReview) BonchIcons.Schedule else tag.category.icon,
                    contentDescription = null,
                    tint = if (tag.isPendingReview) MaterialTheme.colorScheme.onSurfaceVariant else tag.category.tint,
                )
                Spacer(Modifier.width(16.dp))
                BonchRowText(title = tag.title, titleMaxLines = 1)
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.alpha(if (isSelected) 1f else 0f),
                )
            }
        }
    }

    if (result.exactMatch == null) CreateSection(query = query, selection = selection, onCreate = onCreate)
}

@Composable
private fun CreateSection(query: String, selection: TeacherTagSelection, onCreate: () -> Unit) {
    val resources = LocalResources.current
    val check = TeacherTagTitle.validate(query)
    val length = TeacherTagTitle.length(TeacherTagTitle.cleaned(query))
    val limit = selection.creationLimit
    val valid = check as? TeacherTagTitle.Check.Valid
    val canCreate = valid != null && limit == null

    val footer = when {
        valid != null && limit != null -> resources.creationLimitText(limit)
        check is TeacherTagTitle.Check.Invalid && check.problem != TeacherTagTitle.Problem.TOO_SHORT ->
            resources.titleProblem(check.problem)
        else -> stringResource(R.string.teacher_tags_picker_create_hint)
    }
    val isProblem = check is TeacherTagTitle.Check.Invalid && check.problem != TeacherTagTitle.Problem.TOO_SHORT

    BonchListSection(modifier = Modifier.padding(top = 20.dp)) {
        BonchListRow(
            shape = BonchListDefaults.RowShape,
            onClick = onCreate.takeIf { canCreate },
        ) {
            Icon(
                imageVector = Icons.Default.AddCircle,
                contentDescription = null,
                tint = if (canCreate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.alpha(if (canCreate) 1f else DisabledAlpha),
            )
            Spacer(Modifier.width(16.dp))
            BonchRowText(
                title = if (valid != null && canCreate) {
                    stringResource(R.string.teacher_tags_picker_create_named, valid.title)
                } else {
                    stringResource(R.string.teacher_tags_picker_create)
                },
                titleColor = if (canCreate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (length >= TeacherTagTitle.COUNTER_THRESHOLD) {
                val described = stringResource(
                    R.string.teacher_tags_picker_length_description,
                    length,
                    TeacherTagTitle.MAX_LENGTH,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.teacher_tags_picker_length, length, TeacherTagTitle.MAX_LENGTH),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (length > TeacherTagTitle.MAX_LENGTH) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.semantics { contentDescription = described },
                )
            }
        }
        Text(
            text = footer,
            style = MaterialTheme.typography.bodySmall,
            color = if (isProblem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        )
    }
}

private fun android.content.res.Resources.creationLimitText(limit: TeacherTagLimitReached): String = when (limit) {
    is TeacherTagLimitReached.CustomTags -> getString(R.string.teacher_tags_picker_create_limit_custom, limitTitle(limit))
    is TeacherTagLimitReached.Agree,
    is TeacherTagLimitReached.Disagree,
    -> getString(R.string.teacher_tags_picker_create_limit_agree, limitTitle(limit))
}

@Composable
private fun PickerStatus(state: TeacherTagPickerState) {
    val selection = state.selection
    val resources = LocalResources.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        state.failure?.let { refusal ->
            Text(
                text = resources.refusalMessage(refusal),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Text(
            text = stringResource(
                if (selection.isAtAgreeLimit) {
                    R.string.teacher_tags_picker_counter_full
                } else {
                    R.string.teacher_tags_picker_counter
                },
                selection.agreeCount,
                selection.limits.maxAgree,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
