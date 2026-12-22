package org.bonchhub.community.feature.teachers.ui.components

import android.content.res.Resources
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Create
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.core.ui.formatDayMonth
import org.bonchhub.community.core.ui.formatFullDate
import org.bonchhub.community.feature.teachers.domain.TeacherAiSummary
import org.bonchhub.community.feature.teachers.domain.TeacherSummaryBlock
import java.time.Instant
import java.time.LocalDate

@Composable
fun TeacherSummarySection(
    block: TeacherSummaryBlock,
    today: LocalDate,
    onWriteReview: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    when (block) {
        TeacherSummaryBlock.Hidden -> Unit
        is TeacherSummaryBlock.Summary -> SummaryTile(block.summary, today, modifier)
        is TeacherSummaryBlock.NotEnoughReviews -> NotEnoughTile(block.have, onWriteReview, modifier)
    }
}

@Composable
private fun SummaryTile(summary: TeacherAiSummary, today: LocalDate, modifier: Modifier) {
    val resources = LocalResources.current
    val source = remember(summary, today, resources) { resources.summarySourceLine(summary, today) }

    Column(modifier = modifier.fillMaxWidth()) {
        BonchSectionHeader(
            text = stringResource(R.string.teacher_summary_title),
            icon = BonchIcons.AutoAwesome,
            iconTint = LocalAccentPalette.current.purple.accent,
        )
        BonchListRow(shape = BonchListDefaults.RowShape, contentPadding = PaddingValues(16.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SelectionContainer {
                    Text(
                        text = summary.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = source,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun NotEnoughTile(have: Int, onWriteReview: (() -> Unit)?, modifier: Modifier) {
    val resources = LocalResources.current
    val explanation = remember(have, resources) { resources.summaryMissingText(have) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val rows = if (onWriteReview != null) 2 else 1

    Column(modifier = modifier.fillMaxWidth().animateContentSize(BonchMotion.Expand)) {
        BonchSectionHeader(
            text = stringResource(R.string.teacher_summary_missing_title),
            color = muted,
            icon = BonchIcons.AutoAwesome,
        )
        Column(verticalArrangement = Arrangement.spacedBy(BonchListDefaults.RowSpacing)) {
            BonchListRow(
                shape = BonchListDefaults.rowShape(0, rows),
                contentPadding = PaddingValues(16.dp),
            ) {
                Text(
                    text = explanation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = muted,
                    modifier = Modifier.weight(1f),
                )
            }
            if (onWriteReview != null) {
                BonchListRow(
                    shape = BonchListDefaults.rowShape(1, rows),
                    onClick = onWriteReview,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.teacher_write_review),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Default.Create,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

internal fun Resources.summarySourceLine(summary: TeacherAiSummary, today: LocalDate): String {
    val reviews = getQuantityString(
        R.plurals.teacher_summary_source_reviews,
        summary.reviewsCount,
        summary.reviewsCount,
    )
    val source = if (summary.tagsCount > 0) {
        val tags = getQuantityString(R.plurals.teacher_summary_source_tags, summary.tagsCount, summary.tagsCount)
        getString(R.string.teacher_summary_source_with_tags, reviews, tags)
    } else {
        reviews
    }
    val generatedAt = summary.generatedAt ?: return source
    return getString(R.string.teacher_summary_source_updated, source, summaryUpdatedDate(generatedAt, today))
}

internal fun Resources.summaryMissingText(have: Int): String {
    val need = TeacherAiSummary.MINIMUM_REVIEWS
    val base = getQuantityString(R.plurals.teacher_summary_missing_body, need, need)
    return if (have > 0) getString(R.string.teacher_summary_missing_have, base, have) else base
}

internal fun summaryUpdatedDate(generatedAt: Instant, today: LocalDate): String {
    val day = generatedAt.atZone(UniversityZone).toLocalDate()
    return if (day.year == today.year) formatDayMonth(day) else formatFullDate(day)
}
