package org.bonchhub.community.feature.diary.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.SectionPage
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.diary.domain.DiaryBadge
import org.bonchhub.community.feature.diary.domain.DiarySubject
import org.bonchhub.community.feature.diary.domain.MarkKind
import kotlinx.coroutines.delay

@Composable
fun DiaryRoute(
    onBack: () -> Unit,
    onOpenSubject: (String) -> Unit,
    onOpenLeaderboard: () -> Unit,
    viewModel: DiaryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    DiaryScreen(
        uiState = uiState,
        onBack = onBack,
        onOpenSubject = onOpenSubject,
        onOpenLeaderboard = onOpenLeaderboard,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
        onReplay = viewModel::onReplay,
    )
}

@Composable
fun DiaryScreen(
    uiState: DiaryUiState,
    onBack: () -> Unit,
    onOpenSubject: (String) -> Unit,
    onOpenLeaderboard: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onReplay: () -> Unit,
) {
    SectionPage(
        title = stringResource(R.string.menu_diary),
        onBack = onBack,
        content = uiState.subjects,
        status = uiState.status,
        onRefresh = onRefresh,
        onRetry = onRetry,
        emptyIcon = BonchIcons.MenuBook,
        emptyTitle = stringResource(R.string.diary_empty_title),
        emptyBody = stringResource(R.string.diary_empty_body),
        isEmpty = { it.isEmpty() },
        actions = {
            IconButton(onClick = onReplay) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.diary_replay),
                )
            }
            IconButton(onClick = onOpenLeaderboard) {
                Icon(
                    imageVector = BonchIcons.Trophy,
                    contentDescription = stringResource(R.string.diary_leaderboard),
                )
            }
        },
    ) { subjects: List<DiarySubject> ->
        item(key = "subjects") {
            BonchListSection(items = subjects) { subject, shape ->
                SubjectRow(
                    subject = subject,
                    shape = shape,
                    replayToken = uiState.replayToken,
                    onClick = { onOpenSubject(subject.name) },
                )
            }
        }
    }
}

@Composable
private fun SubjectRow(
    subject: DiarySubject,
    shape: Shape,
    replayToken: Int,
    onClick: () -> Unit,
) {
    BonchListRow(shape = shape, onClick = onClick) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = subject.name,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))

            if (subject.badges.isEmpty()) {
                Text(
                    text = stringResource(R.string.diary_no_marks),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    subject.badges.forEach { badge ->
                        MarkBadge(badge = badge, replayToken = replayToken)
                    }
                }
            }

            val absences = subject.absences
            if (absences > 0) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = pluralStringResource(R.plurals.absences, absences, absences),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val CASCADE_STEP_MS = 110L
private const val POP_IN_MS = 200
private const val SETTLE_MS = 200
private const val OVERSHOOT_SCALE = 1.7f

@Composable
private fun MarkBadge(badge: DiaryBadge, replayToken: Int) {
    val isReplaying = replayToken > 0
    val shouldAnimate = badge.isNew || isReplaying
    val scale = remember(badge.id) { Animatable(if (shouldAnimate) 0.01f else 1f) }
    val alpha = remember(badge.id) { Animatable(if (shouldAnimate) 0f else 1f) }

    LaunchedEffect(badge.id, replayToken) {
        val index = if (isReplaying) badge.orderIndex else badge.newIndex
        if (index == null) {
            scale.snapTo(1f)
            alpha.snapTo(1f)
            return@LaunchedEffect
        }
        scale.snapTo(0.01f)
        alpha.snapTo(0f)
        delay(index * CASCADE_STEP_MS)
        alpha.animateTo(1f, tween(POP_IN_MS))
        scale.animateTo(OVERSHOOT_SCALE, tween(POP_IN_MS))
        scale.animateTo(1f, tween(SETTLE_MS))
    }

    Text(
        text = badge.mark,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = badge.color(),
        modifier = Modifier
            .scale(scale.value)
            .alpha(alpha.value),
    )
}

@Composable
private fun DiaryBadge.color(): Color = with(LocalAccentPalette.current) {
    when {
        kind == MarkKind.ABSENCE -> MaterialTheme.colorScheme.onSurfaceVariant
        mark == "5" -> green.accent
        mark == "4" -> blue.accent
        mark == "3" -> orange.accent
        mark == "2" -> red.accent
        else -> MaterialTheme.colorScheme.onSurface
    }
}
