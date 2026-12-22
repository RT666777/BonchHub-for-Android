package org.bonchhub.community.feature.awards.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.awards.domain.AwardsAudience
import org.bonchhub.community.feature.awards.domain.UserAward

fun LazyListScope.awardsSection(
    state: AwardsUiState,
    sheets: AwardsSheetsState,
) {
    val awards = state.awards.orEmpty()
    if (awards.isEmpty()) return
    item(key = "awards", contentType = "awards") {
        AwardsSection(
            awards = awards,
            showsOwnerMarks = state.audience == AwardsAudience.OWNER,
            onOpen = { award -> sheets.openDetail(order = awards.map { it.id }, selected = award.id) },
            onLongPress = { award: UserAward -> sheets.openMenu(award.id) }.takeIf { state.audience == AwardsAudience.OWNER },
            onShowAll = { sheets.openGallery() },
        )
    }
}

@Composable
private fun AwardsSection(
    awards: List<UserAward>,
    showsOwnerMarks: Boolean,
    onOpen: (UserAward) -> Unit,
    onLongPress: ((UserAward) -> Unit)?,
    onShowAll: () -> Unit,
) {
    val haptics = LocalHaptics.current
    val shown = awards.take(AWARDS_PREVIEW_LIMIT)

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val grid = AwardsGridLayout(maxWidth.value)
        val inset = grid.leadingInset(shown.size).dp

        Column(modifier = Modifier.fillMaxWidth()) {
            AwardsHeader(
                count = awards.size,
                onShowAll = if (awards.size > AWARDS_PREVIEW_LIMIT) {
                    {
                        haptics.tick()
                        onShowAll()
                    }
                } else {
                    null
                },
                modifier = Modifier.padding(horizontal = inset),
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(grid.columns),
                userScrollEnabled = false,
                horizontalArrangement = Arrangement.spacedBy(AwardsGridLayout.SPACING.dp),
                verticalArrangement = Arrangement.spacedBy(AwardsGridLayout.SPACING.dp),
                modifier = Modifier
                    .padding(start = inset)
                    .width((grid.columns * grid.side + (grid.columns - 1) * AwardsGridLayout.SPACING).dp)
                    .animateContentSize(BonchMotion.Expand)
                    .height(grid.height(shown.size).dp),
            ) {
                items(shown, key = { it.id }, contentType = { "award" }) { award ->
                    AwardTile(
                        award = award,
                        showsOwnerMarks = showsOwnerMarks,
                        onClick = {
                            haptics.tick()
                            onOpen(award)
                        },
                        onLongClick = onLongPress?.let { { it(award) } },
                        modifier = Modifier
                            .animateItem(
                                fadeInSpec = BonchMotion.Effects,
                                placementSpec = BonchMotion.Slide,
                                fadeOutSpec = BonchMotion.Effects,
                            )
                            .aspectRatio(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun AwardsHeader(count: Int, onShowAll: (() -> Unit)?, modifier: Modifier = Modifier) {
    val countDescription = pluralStringResource(R.plurals.awards_count, count, count)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(HeaderHeight)
            .padding(start = 16.dp, end = 4.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.awards_section_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { contentDescription = countDescription },
        )
        Spacer(Modifier.weight(1f))
        if (onShowAll != null) {
            val label = stringResource(R.string.awards_show_all_description)
            TextButton(
                onClick = onShowAll,
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.height(36.dp).semantics { contentDescription = label },
            ) {
                Text(stringResource(R.string.awards_show_all))
            }
        }
    }
}

const val AWARDS_PREVIEW_LIMIT = 6

private val HeaderHeight = 48.dp
