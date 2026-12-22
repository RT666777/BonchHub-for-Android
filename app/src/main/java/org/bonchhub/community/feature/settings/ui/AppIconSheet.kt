package org.bonchhub.community.feature.settings.ui

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.settings.domain.AppIcon

@Composable
fun AppIconSheet(
    selected: AppIcon,
    onSelect: (AppIcon) -> Unit,
    onDismiss: () -> Unit,
) {
    BonchModalSheet(onDismissRequest = onDismiss) {
        BonchSheetColumn(
            title = stringResource(R.string.settings_app_icon),
            subtitle = stringResource(R.string.settings_app_icon_hint),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AppIcon.entries.chunked(TilesPerRow).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.forEach { icon ->
                            AppIconOption(
                                icon = icon,
                                selected = icon == selected,
                                onClick = { onSelect(icon) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(TilesPerRow - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppIconOption(
    icon: AppIcon,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHaptics.current

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = {
                    haptics.tick()
                    onClick()
                },
            )
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .border(
                    width = 2.dp,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.Transparent
                    },
                    shape = RoundedCornerShape(TileRingCorner),
                )
                .padding(TileRingGap),
        ) {
            AppIconMark(icon = icon, size = TileSize)
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(icon.labelRes),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun AppIconMark(
    icon: AppIcon,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(percent = 28),
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(colorResource(icon.backgroundRes)),
        contentAlignment = Alignment.Center,
    ) {
        val layer = Modifier.size(size * LayerToMask)

        val artwork = icon.artworkRes
        if (artwork != null) {
            Image(
                painter = painterResource(artwork),
                contentDescription = null,
                modifier = layer,
            )
        } else {
            Image(
                painter = painterResource(R.drawable.ic_launcher_wordmark),
                contentDescription = null,
                colorFilter = ColorFilter.tint(colorResource(icon.wordmarkRes)),
                modifier = layer,
            )
            Image(
                painter = painterResource(R.drawable.ic_launcher_badge),
                contentDescription = null,
                modifier = layer,
            )
        }
    }
}

private val AppIcon.backgroundRes: Int
    @ColorRes get() = when (this) {
        AppIcon.LIGHT -> R.color.ic_launcher_background_light
        AppIcon.DARK -> R.color.ic_launcher_background_dark
        AppIcon.WAVES, AppIcon.PILL, AppIcon.RING, AppIcon.SWOOSH ->
            R.color.ic_launcher_background_artwork
    }

private val AppIcon.wordmarkRes: Int
    @ColorRes get() = when (this) {
        AppIcon.LIGHT -> R.color.ic_launcher_wordmark_light
        else -> R.color.ic_launcher_wordmark_dark
    }

private val AppIcon.artworkRes: Int?
    @DrawableRes get() = when (this) {
        AppIcon.LIGHT, AppIcon.DARK -> null
        AppIcon.WAVES -> R.drawable.ic_launcher_waves_art
        AppIcon.PILL -> R.drawable.ic_launcher_pill_art
        AppIcon.RING -> R.drawable.ic_launcher_ring_art
        AppIcon.SWOOSH -> R.drawable.ic_launcher_swoosh_art
    }

private const val LayerToMask = 108f / 72f

private const val TilesPerRow = 3

private val TileSize = 60.dp
private val TileRingGap = 5.dp

private val TileRingCorner = 24.dp
