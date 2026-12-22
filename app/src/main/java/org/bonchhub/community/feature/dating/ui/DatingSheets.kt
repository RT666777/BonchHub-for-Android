package org.bonchhub.community.feature.dating.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import org.bonchhub.community.feature.dating.domain.DatingLikeTarget
import kotlin.math.roundToInt
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchChoiceSection
import org.bonchhub.community.core.designsystem.component.BonchConfirmation
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.BonchSwitchRow
import org.bonchhub.community.core.designsystem.component.BonchTextField
import org.bonchhub.community.core.designsystem.component.rememberBonchSheetHandle
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.dating.domain.DatingFilters
import org.bonchhub.community.feature.dating.domain.DatingMode
import org.bonchhub.community.feature.dating.domain.DatingProfile
import org.bonchhub.community.feature.dating.domain.DatingRules
import org.bonchhub.community.feature.dating.domain.DatingRules.codePointCount
import org.bonchhub.community.feature.wall.ui.components.WallReportSheet
import kotlinx.coroutines.launch

@Composable
fun DatingLikeSheet(draft: DatingLikeDraft, onSend: (String) -> Unit, onDismissed: () -> Unit) {
    val handle = rememberBonchSheetHandle()
    val comment = rememberTextFieldState()
    val haptics = LocalHaptics.current
    LaunchedEffect(comment) {
        snapshotFlow { comment.text.toString() }.collect { text ->
            val clamped = DatingRules.clamp(text, DatingRules.COMMENT_LIMIT)
            if (clamped != text) comment.edit { replace(0, length, clamped) }
        }
    }
    LaunchedEffect(draft.isSent) {
        if (draft.isSent) {
            haptics.confirm()
            handle.close()
            onDismissed()
        }
    }

    BonchModalSheet(onDismissRequest = onDismissed, handle = handle, dismissible = !draft.isSending) {
        BonchSheetColumn(
            title = draft.profile.firstName,
            subtitle = stringResource(
                if (draft.target is DatingLikeTarget.Photo) R.string.dating_like_title_photo else R.string.dating_like_title_answer,
            ),
        ) {
            DatingTargetPreview(draft.profile, draft.target, large = true)
            Spacer(Modifier.height(18.dp))
            BonchTextField(state = comment, placeholder = stringResource(R.string.dating_like_comment), minHeight = 56.dp)
            val length = comment.text.toString().codePointCount()
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            ) {
                Text(
                    stringResource(R.string.dating_like_comment_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                AnimatedVisibility(visible = length > 0, enter = fadeIn(BonchMotion.Effects), exit = fadeOut(BonchMotion.Effects)) {
                    Text(
                        stringResource(R.string.dating_counter, length.coerceAtLeast(1), DatingRules.COMMENT_LIMIT),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
            AnimatedVisibility(visible = draft.error != null) {
                draft.error?.let { error ->
                    Text(
                        datingErrorText(error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { if (!draft.isSending) onSend(comment.text.toString()) },
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                AnimatedContent(
                    targetState = when {
                        draft.isSent -> 2
                        draft.isSending -> 1
                        else -> 0
                    },
                    transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
                    label = "like-send",
                ) { stage ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (stage) {
                            1 -> CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp),
                            )
                            2 -> Icon(Icons.Filled.Favorite, contentDescription = null, modifier = Modifier.size(20.dp))
                            else -> Icon(Icons.Outlined.FavoriteBorder, contentDescription = null, modifier = Modifier.size(20.dp))
                        }
                        Text(
                            stringResource(if (stage == 2) R.string.dating_like_done else R.string.dating_like_send),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DatingFiltersSheet(
    current: DatingFilters,
    availableModes: List<DatingMode>,
    onApply: (DatingFilters) -> Unit,
    onDismiss: () -> Unit,
) {
    var filters by remember { mutableStateOf(current) }
    val handle = rememberBonchSheetHandle()
    val scope = rememberCoroutineScope()
    val haptics = LocalHaptics.current

    BonchModalSheet(onDismissRequest = onDismiss, handle = handle) {
        BonchSheetColumn(title = stringResource(R.string.dating_filters)) {
            if (availableModes.size > 1) {
                BonchChoiceSection(
                    options = listOf<DatingMode?>(null) + availableModes,
                    selected = filters.mode,
                    label = { mode -> stringResource(mode?.titleRes ?: R.string.dating_filters_all_modes) },
                    onSelect = { mode -> filters = filters.copy(mode = mode) },
                    header = stringResource(R.string.dating_filters_mode),
                )
                Spacer(Modifier.height(16.dp))
            }

            BonchSectionHeader(
                text = stringResource(R.string.dating_filters_age),
                trailing = "${filters.ageMin}–${pluralStringResource(R.plurals.dating_years, filters.ageMax, filters.ageMax)}",
            )
            RangeSlider(
                value = filters.ageMin.toFloat()..filters.ageMax.toFloat(),
                onValueChange = { range ->
                    val min = range.start.roundToInt()
                    val max = range.endInclusive.roundToInt()
                    if (min != filters.ageMin || max != filters.ageMax) haptics.tick()
                    filters = filters.copy(ageMin = min, ageMax = max)
                },
                valueRange = DatingRules.FILTER_AGE_MIN.toFloat()..DatingRules.FILTER_AGE_MAX.toFloat(),
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(12.dp))

            BonchSwitchRow(
                shape = BonchListDefaults.rowShape(0, 1),
                checked = filters.verifiedOnly,
                onCheckedChange = { filters = filters.copy(verifiedOnly = it) },
            ) {
                BonchRowText(title = stringResource(R.string.dating_filters_verified))
            }
            BonchSectionFooter(stringResource(R.string.dating_filters_verified_footer))
            Spacer(Modifier.height(8.dp))

            BonchSectionHeader(text = stringResource(R.string.dating_filters_course))
            MultiChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                (1..6).forEach { course ->
                    val selected = course in filters.courses
                    val label = stringResource(R.string.dating_course, course)
                    SegmentedButton(
                        checked = selected,
                        onCheckedChange = {
                            haptics.tick()
                            filters = filters.copy(courses = if (selected) filters.courses - course else filters.courses + course)
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = course - 1, count = 6),
                        colors = datingSegmentColors(),
                        icon = {},
                        modifier = Modifier.semantics { contentDescription = label },
                    ) {
                        Text(course.toString())
                    }
                }
            }
            BonchSectionFooter(
                stringResource(if (filters.courses.isEmpty()) R.string.dating_filters_course_any else R.string.dating_filters_course_footer),
            )
            Spacer(Modifier.height(24.dp))

            Button(
                onClick = {
                    scope.launch {
                        handle.close()
                        onDismiss()
                        if (filters != current) onApply(filters)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(DatingMetrics.ControlHeight),
            ) {
                Text(
                    stringResource(if (filters != current) R.string.dating_filters_show else R.string.dating_filters_apply),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            AnimatedVisibility(visible = !filters.isDefault, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                TextButton(onClick = { filters = DatingFilters() }, modifier = Modifier.padding(top = 4.dp)) {
                    Text(stringResource(R.string.dating_filters_reset))
                }
            }
        }
    }
}

@Composable
fun DatingProfileMenu(
    profile: DatingProfile,
    reportFooter: String,
    blockBody: String,
    onReport: (String) -> Unit,
    onBlock: () -> Unit,
    onDismiss: () -> Unit,
) {
    var reporting by remember { mutableStateOf(false) }
    if (reporting) {
        WallReportSheet(
            placeholder = stringResource(R.string.dating_report_placeholder),
            footer = reportFooter,
            onSend = onReport,
            onDismiss = onDismiss,
        )
        return
    }
    BonchActionSheet(
        title = nameLine(profile),
        actions = listOf(
            BonchAction(BonchIcons.Flag, stringResource(R.string.dating_report)) { reporting = true },
            BonchAction(
                icon = BonchIcons.Block,
                label = stringResource(R.string.dating_block),
                isDestructive = true,
                confirm = BonchConfirmation(
                    title = stringResource(R.string.dating_block_title),
                    body = blockBody,
                    confirmLabel = stringResource(R.string.dating_block),
                ),
            ) {
                onDismiss()
                onBlock()
            },
        ),
        onDismiss = onDismiss,
    )
}
