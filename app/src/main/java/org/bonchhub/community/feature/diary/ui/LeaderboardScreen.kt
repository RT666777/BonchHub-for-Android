package org.bonchhub.community.feature.diary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.SectionPage
import org.bonchhub.community.core.designsystem.component.StatusEmojiIcon
import org.bonchhub.community.core.designsystem.component.UserBadgeRow
import org.bonchhub.community.core.designsystem.component.bonchListSection
import org.bonchhub.community.core.ui.formatDayMonth
import org.bonchhub.community.feature.diary.data.LeaderboardEntry
import org.bonchhub.community.feature.diary.data.LeaderboardSeasonSummary

private val RankBadgeSize = 32.dp

@Composable
fun LeaderboardRoute(
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    viewModel: LeaderboardViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LeaderboardScreen(
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
        onSeasonSelected = viewModel::onSeasonSelected,
        onOpenProfile = onOpenProfile,
    )
}

@Composable
fun LeaderboardScreen(
    uiState: LeaderboardUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onSeasonSelected: (String?) -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    var seasonPickerVisible by remember { mutableStateOf(false) }

    val seasonHeadline = uiState.seasonHeadline()
    val boardFooter = stringResource(
        if (uiState.isArchive) R.string.leaderboard_footer_archive else R.string.leaderboard_footer,
    )

    SectionPage(
        title = stringResource(R.string.leaderboard_title),
        onBack = onBack,
        content = uiState.entries,
        status = uiState.status,
        onRefresh = onRefresh,
        onRetry = onRetry,
        emptyIcon = BonchIcons.Trophy,
        emptyTitle = stringResource(uiState.emptyTitleRes),
        emptyBody = stringResource(uiState.emptyBodyRes),
        isEmpty = { it.isEmpty() },
        actions = {
            if (uiState.hasArchive) {
                IconButton(onClick = { seasonPickerVisible = true }) {
                    Icon(
                        imageVector = BonchIcons.History,
                        contentDescription = stringResource(R.string.leaderboard_seasons_action),
                    )
                }
            }
        },
    ) { entries: List<LeaderboardEntry> ->
        uiState.selfEntry?.let { self ->
            item(key = "self") {
                BonchListSection(header = stringResource(R.string.leaderboard_self_header)) {
                    LeaderboardRow(
                        entry = self,
                        shape = BonchListDefaults.RowShape,
                        isSelf = true,
                        onClick = null,
                    )
                }
            }
        }

        if (uiState.isSelfUnranked) {
            item(key = "unranked") { UnrankedTile() }
        }

        bonchListSection(
            items = entries,
            sectionKey = "board",
            key = { it.rank },
            header = seasonHeadline,
            footer = boardFooter,
        ) { entry, shape ->
            LeaderboardRow(
                entry = entry,
                shape = shape,
                isSelf = entry.userId == uiState.selfUserId,
                onClick = if (entry.isIdentified) {
                    { onOpenProfile(entry.userId) }
                } else {
                    null
                },
            )
        }
    }

    if (seasonPickerVisible) {
        SeasonPickerSheet(
            seasons = uiState.seasons,
            selectedKey = uiState.season?.key,
            onSelect = { key ->
                seasonPickerVisible = false
                onSeasonSelected(key)
            },
            onDismiss = { seasonPickerVisible = false },
        )
    }
}

@Composable
private fun LeaderboardUiState.seasonHeadline(): String {
    val season = season ?: return stringResource(R.string.leaderboard_header)
    if (season.title.isEmpty()) return stringResource(R.string.leaderboard_header)
    return when {
        season.isClosed -> stringResource(R.string.leaderboard_season_archive, season.title)
        season.endsOn != null -> stringResource(
            R.string.leaderboard_season_current,
            season.title,
            formatDayMonth(season.endsOn),
        )

        else -> stringResource(R.string.leaderboard_season_current_short, season.title)
    }
}

private val LeaderboardUiState.emptyTitleRes: Int
    get() = if (isArchive) R.string.leaderboard_empty_title_archive else R.string.leaderboard_empty_title

private val LeaderboardUiState.emptyBodyRes: Int
    get() = when {
        isArchive -> R.string.leaderboard_empty_body_archive
        hasArchive -> R.string.leaderboard_empty_body_has_archive
        else -> R.string.leaderboard_empty_body
    }

@Composable
private fun LeaderboardRow(
    entry: LeaderboardEntry,
    shape: Shape,
    isSelf: Boolean,
    onClick: (() -> Unit)?,
) {
    val containerColor = if (isSelf) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (isSelf) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    val spokenAbsences =
        pluralStringResource(R.plurals.absences, entry.absences, entry.absences)

    BonchListRow(shape = shape, containerColor = containerColor, onClick = onClick) {
        RankBadge(rank = entry.rank, isSelf = isSelf)
        Spacer(Modifier.width(12.dp))
        BonchAvatar(name = entry.name, size = 40.dp, photoUrl = entry.avatarUrl)
        Spacer(Modifier.width(12.dp))
        BonchRowText(
            title = entry.name,
            titleMaxLines = 1,
            titleColor = contentColor,
            titleTrailing = if (entry.emoji != null || entry.badges.isNotEmpty()) {
                {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        entry.emoji?.let { StatusEmojiIcon(it) }
                        UserBadgeRow(badges = entry.badges)
                    }
                }
            } else {
                null
            },
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "${entry.absences}",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (isSelf) contentColor else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics {
                contentDescription = spokenAbsences
            },
        )
    }
}

@Composable
private fun RankBadge(rank: Int, isSelf: Boolean) {
    val isPodium = rank <= PODIUM_SIZE
    val container = when {
        isSelf -> MaterialTheme.colorScheme.primary
        isPodium -> MaterialTheme.colorScheme.secondaryContainer
        else -> Color.Transparent
    }
    val content = when {
        isSelf -> MaterialTheme.colorScheme.onPrimary
        isPodium -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val spoken = stringResource(R.string.leaderboard_rank, rank)

    Box(
        modifier = Modifier
            .size(RankBadgeSize)
            .background(container, CircleShape)
            .semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "$rank",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isPodium || isSelf) FontWeight.Bold else FontWeight.Medium,
            color = content,
        )
    }
}

@Composable
private fun SeasonPickerSheet(
    seasons: List<LeaderboardSeasonSummary>,
    selectedKey: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    BonchModalSheet(onDismissRequest = onDismiss) {
        BonchSheetColumn(
            title = stringResource(R.string.leaderboard_seasons_title),
            subtitle = stringResource(R.string.leaderboard_seasons_subtitle),
        ) {
            BonchListSection(items = seasons) { summary, shape ->
                SeasonRow(
                    summary = summary,
                    isSelected = summary.season.key == selectedKey,
                    onClick = { onSelect(if (summary.season.isCurrent) null else summary.season.key) },
                    shape = shape,
                )
            }
            Spacer(Modifier.height(BonchListDefaults.RowSpacing))
        }
    }
}

@Composable
private fun SeasonRow(
    summary: LeaderboardSeasonSummary,
    isSelected: Boolean,
    onClick: () -> Unit,
    shape: Shape,
) {
    val season = summary.season
    val title = if (season.isCurrent) {
        stringResource(R.string.leaderboard_season_row_current, season.title)
    } else {
        stringResource(R.string.leaderboard_season_row, season.title)
    }

    BonchListRow(
        shape = shape,
        onClick = onClick,
        containerColor = if (isSelected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
    ) {
        BonchRowText(
            title = title,
            subtitle = summary.subtitle(),
            titleMaxLines = 1,
            titleColor = if (isSelected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            subtitleColor = if (isSelected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        if (isSelected) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun LeaderboardSeasonSummary.subtitle(): String? {
    val champion = champion
    if (champion != null) {
        return if (champion.isIdentified) {
            stringResource(R.string.leaderboard_season_champion, champion.name)
        } else {
            stringResource(R.string.leaderboard_season_champion_hidden)
        }
    }
    val starts = season.startsOn ?: return null
    val ends = season.endsOn ?: return null
    return stringResource(
        R.string.leaderboard_season_range,
        formatDayMonth(starts),
        formatDayMonth(ends),
    )
}

@Composable
private fun UnrankedTile() {
    BonchListSection(header = stringResource(R.string.leaderboard_self_header)) {
        BonchListRow(
            shape = BonchListDefaults.RowShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.leaderboard_self_unranked_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.leaderboard_self_unranked_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private const val PODIUM_SIZE = 3
