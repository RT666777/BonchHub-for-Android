package org.bonchhub.community.feature.awards.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchSheetHandle
import org.bonchhub.community.core.designsystem.component.rememberBonchSheetHandle
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.awards.domain.AwardTier
import org.bonchhub.community.feature.awards.domain.AwardsAudience
import org.bonchhub.community.feature.awards.domain.UserAward
import org.bonchhub.community.feature.awards.domain.groupedByTier

@Composable
fun AwardsGallerySheet(
    awards: List<UserAward>,
    audience: AwardsAudience,
    snackbar: SnackbarHostState,
    onOpen: (order: List<Int>, selected: Int) -> Unit,
    onLongPress: ((Int) -> Unit)?,
    onDismiss: () -> Unit,
    handle: BonchSheetHandle = rememberBonchSheetHandle(),
) {
    if (awards.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val sections = awards.groupedByTier()
    val order = sections.flatMap { (_, copies) -> copies.map { it.id } }
    val haptics = LocalHaptics.current

    BonchModalSheet(onDismissRequest = onDismiss, handle = handle) {
        Box {
            Column {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = stringResource(R.string.awards_section_title),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = awards.size.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }

                BoxWithConstraints(modifier = Modifier.weight(1f, fill = false)) {
                    val grid = AwardsGridLayout(maxWidth.value - 2 * HORIZONTAL_PADDING)
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(grid.columns),
                        horizontalArrangement = Arrangement.spacedBy(AwardsGridLayout.SPACING.dp),
                        verticalArrangement = Arrangement.spacedBy(AwardsGridLayout.SPACING.dp),
                        contentPadding = PaddingValues(
                            start = HORIZONTAL_PADDING.dp,
                            end = HORIZONTAL_PADDING.dp,
                            bottom = 24.dp,
                        ),
                    ) {
                        sections.forEach { (tier, copies) ->
                            item(
                                key = "header-${tier.name}",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "header",
                            ) {
                                TierHeader(tier = tier, count = copies.size, modifier = Modifier.animateItem())
                            }
                            items(copies, key = { it.id }, contentType = { "award" }) { award ->
                                AwardTile(
                                    award = award,
                                    showsOwnerMarks = audience == AwardsAudience.OWNER,
                                    onClick = {
                                        haptics.tick()
                                        onOpen(order, award.id)
                                    },
                                    onLongClick = onLongPress?.let { { it(award.id) } },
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
            SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun TierHeader(tier: AwardTier, count: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(start = 4.dp, top = 16.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(
                when (tier) {
                    AwardTier.LEGENDARY -> R.string.awards_tier_legendary_plural
                    AwardTier.SPECIAL -> R.string.awards_tier_special_plural
                    AwardTier.COMMON -> R.string.awards_tier_common_plural
                },
            ),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val HORIZONTAL_PADDING = 16f
