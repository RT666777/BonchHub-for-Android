package org.bonchhub.community.feature.teachertags.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchNoticeSheet
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.teachertags.domain.TeacherTagEntry
import org.bonchhub.community.feature.teachertags.domain.TeacherTagLimitReached
import org.bonchhub.community.feature.teachertags.domain.TeacherTagReportReason
import org.bonchhub.community.feature.teachertags.domain.TeacherTagVote
import kotlinx.coroutines.flow.Flow

@Composable
fun TeacherTagsOverlays(
    state: TeacherTagsState,
    controller: TeacherTagsController,
    listSnackbarHostState: SnackbarHostState,
    onSignIn: () -> Unit,
) {
    state.list?.let { target ->
        TeacherTagsListSheet(
            target = target,
            state = state,
            controller = controller,
            snackbarHostState = listSnackbarHostState,
        )
    }

    state.picker?.let { picker ->
        TeacherTagPickerSheet(state = picker, controller = controller)
    }

    when (val overlay = state.overlay) {
        null -> Unit
        is TeacherTagsOverlay.Actions -> {
            val entry = state.boards[overlay.teacherId]?.snapshot?.entry(overlay.tagId)
            if (entry == null) {
                LaunchedEffect(overlay) { controller.dismissOverlay() }
            } else {
                TagActionsSheet(teacherId = overlay.teacherId, entry = entry, controller = controller)
            }
        }

        is TeacherTagsOverlay.Report -> ReportSheet(overlay = overlay, controller = controller)

        is TeacherTagsOverlay.Limit -> BonchNoticeSheet(
            icon = Icons.Default.Info,
            title = LocalResources.current.limitTitle(overlay.limit),
            body = LocalResources.current.limitBody(overlay.limit),
            primaryLabel = if (overlay.limit is TeacherTagLimitReached.Agree) {
                stringResource(R.string.teacher_tags_limit_edit)
            } else {
                stringResource(R.string.teacher_tags_ok)
            },
            onPrimary = {
                if (overlay.limit is TeacherTagLimitReached.Agree) {
                    controller.openPicker(overlay.target.teacherId)
                } else {
                    controller.dismissOverlay()
                }
            },
            secondaryLabel = stringResource(R.string.teacher_tags_ok).takeIf {
                overlay.limit is TeacherTagLimitReached.Agree
            },
            onDismiss = controller::dismissOverlay,
        )

        TeacherTagsOverlay.SignIn -> BonchNoticeSheet(
            icon = Icons.Default.Person,
            title = stringResource(R.string.teacher_tags_sign_in_title),
            body = stringResource(R.string.teacher_tags_sign_in_body),
            primaryLabel = stringResource(R.string.teacher_tags_sign_in),
            onPrimary = {
                controller.dismissOverlay()
                onSignIn()
            },
            secondaryLabel = stringResource(R.string.teacher_tags_not_now),
            onDismiss = controller::dismissOverlay,
        )
    }
}

@Composable
fun TeacherTagsEvents(events: Flow<TeacherTagsEvent>, host: () -> SnackbarHostState) {
    val resources = LocalResources.current
    val haptics = LocalHaptics.current
    LaunchedEffect(events) {
        events.collect { event ->
            when (event) {
                TeacherTagsEvent.Committed -> haptics.confirm()
                TeacherTagsEvent.Reported -> {
                    haptics.confirm()
                    host().showSnackbar(resources.getString(R.string.teacher_tags_reported))
                }

                is TeacherTagsEvent.Failed -> host().showSnackbar(resources.refusalMessage(event.refusal))
            }
        }
    }
}

@Composable
private fun TeacherTagsListSheet(
    target: TeacherTagsTarget,
    state: TeacherTagsState,
    controller: TeacherTagsController,
    snackbarHostState: SnackbarHostState,
) {
    val board = state.boards[target.teacherId]
    val entries = board?.listedEntries.orEmpty()
    val teacherId = target.teacherId

    BonchModalSheet(onDismissRequest = controller::closeList) {
        Box {
            BonchSheetColumn(
                title = stringResource(R.string.teacher_tags_title),
                subtitle = target.teacherName.takeIf { it.isNotBlank() },
            ) {
                BonchListRow(
                    shape = BonchListDefaults.RowShape,
                    onClick = { controller.openPicker(teacherId) },
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(16.dp))
                    BonchRowText(
                        title = stringResource(R.string.teacher_tags_mark_description),
                        titleColor = MaterialTheme.colorScheme.primary,
                        titleMaxLines = 1,
                    )
                }

                TeacherTagCategoryOrder.forEach { category ->
                    val inCategory = entries.filter { it.tag.category == category }
                    if (inCategory.isNotEmpty()) {
                        BonchListSection(items = inCategory, header = stringResource(category.titleRes)) { entry, shape ->
                            TagListRow(
                                entry = entry,
                                shape = shape,
                                onTap = { controller.onTagTapped(teacherId, entry.id) },
                                onLongPress = { controller.onTagLongPressed(teacherId, entry.id) },
                            )
                        }
                    }
                }

                BonchSectionFooter(text = stringResource(R.string.teacher_tags_list_footer))
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp),
            )
        }
    }
}

@Composable
private fun TagListRow(
    entry: TeacherTagEntry,
    shape: Shape,
    onTap: () -> Boolean,
    onLongPress: () -> Unit,
) {
    val haptics = LocalHaptics.current
    val title = entry.tag.title
    val state = LocalResources.current.stateDescription(entry)

    BonchListRow(
        shape = shape,
        onClick = { if (onTap()) haptics.toggle(!entry.isVotedByMe) },
        onLongClick = onLongPress,
        modifier = Modifier.clearAndSetSemantics {
            contentDescription = title
            stateDescription = state
            role = Role.Checkbox
            selected = entry.isVotedByMe
        },
    ) {
        BonchRowText(
            title = title,
            titleColor = if (entry.isDisagreedByMe) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            subtitle = when {
                entry.tag.isPendingReview -> stringResource(R.string.teacher_tags_pending)
                entry.disagreeCount > 0 -> pluralStringResource(
                    R.plurals.teacher_tags_people_against,
                    entry.disagreeCount,
                    entry.disagreeCount,
                )

                else -> null
            },
        )
        if (!entry.tag.isPendingReview) {
            Spacer(Modifier.width(12.dp))
            Text(
                text = entry.agreeCount.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Icon(
            imageVector = if (entry.isDisagreedByMe) BonchIcons.ThumbDown else Icons.Default.Check,
            contentDescription = null,
            tint = if (entry.isDisagreedByMe) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.primary
            },
            modifier = Modifier.size(20.dp).alpha(if (entry.myVote == null) 0f else 1f),
        )
    }
}

@Composable
private fun TagActionsSheet(teacherId: Int, entry: TeacherTagEntry, controller: TeacherTagsController) {
    val haptics = LocalHaptics.current
    val resources = LocalResources.current

    if (entry.tag.isPendingReview) {
        BonchActionSheet(
            title = entry.tag.title,
            subtitle = stringResource(R.string.teacher_tags_pending_subtitle),
            actions = listOf(
                BonchAction(
                    icon = Icons.Default.Delete,
                    label = stringResource(R.string.teacher_tags_delete_action),
                    isDestructive = true,
                    onClick = { controller.deleteCustomTag(teacherId, entry.id) },
                ),
            ),
            onDismiss = controller::dismissOverlay,
        )
        return
    }

    fun vote(vote: TeacherTagVote) {
        val next = if (entry.myVote == vote) null else vote
        if (controller.setVote(teacherId, entry.id, next)) haptics.toggle(next != null)
    }

    val actions = buildList {
        add(
            BonchAction(
                icon = BonchIcons.ThumbUp,
                label = stringResource(
                    if (entry.isVotedByMe) R.string.teacher_tags_unmark_action else R.string.teacher_tags_agree_action,
                ),
                onClick = { vote(TeacherTagVote.AGREE) },
            ),
        )
        add(
            BonchAction(
                icon = BonchIcons.ThumbDown,
                label = stringResource(
                    if (entry.isDisagreedByMe) {
                        R.string.teacher_tags_undisagree_action
                    } else {
                        R.string.teacher_tags_disagree_action
                    },
                ),
                onClick = { vote(TeacherTagVote.DISAGREE) },
            ),
        )
        if (entry.isReportable) {
            add(
                BonchAction(
                    icon = BonchIcons.Flag,
                    label = stringResource(R.string.teacher_tags_report_action),
                    isDestructive = true,
                    onClick = { controller.requestReport(teacherId, entry.id) },
                ),
            )
        }
    }

    BonchActionSheet(
        title = entry.tag.title,
        subtitle = resources.votesSummary(entry),
        actions = actions,
        onDismiss = controller::dismissOverlay,
    )
}

@Composable
private fun ReportSheet(overlay: TeacherTagsOverlay.Report, controller: TeacherTagsController) {
    val actions = TeacherTagReportReason.entries.map { reason ->
        BonchAction(
            icon = reason.icon(),
            label = stringResource(reason.titleRes),
            onClick = { controller.report(overlay.teacherId, overlay.tagId, reason) },
        )
    }
    BonchActionSheet(
        title = stringResource(R.string.teacher_tags_report_title, overlay.title),
        subtitle = stringResource(R.string.teacher_tags_report_body),
        actions = actions,
        onDismiss = controller::dismissOverlay,
    )
}

@Composable
private fun TeacherTagReportReason.icon(): ImageVector = when (this) {
    TeacherTagReportReason.OFFENSIVE -> Icons.Default.Warning
    TeacherTagReportReason.PERSONAL_DATA -> Icons.Default.Person
    TeacherTagReportReason.NOT_ABOUT_CLASSES -> Icons.Default.Info
    TeacherTagReportReason.SPAM -> BonchIcons.Block
}
