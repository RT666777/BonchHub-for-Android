package org.bonchhub.community.feature.widgets.ui.config

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.widgets.domain.WidgetBackground
import org.bonchhub.community.feature.widgets.domain.cardAlpha

@Composable
internal fun WidgetBackgroundPicker(
    selected: WidgetBackground,
    onSelect: (WidgetBackground) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        WidgetBackground.entries.forEach { background ->
            WidgetBackgroundOption(
                background = background,
                selected = background == selected,
                onClick = { onSelect(background) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun WidgetBackgroundOption(
    background: WidgetBackground,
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
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .border(
                    width = 2.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shape = RoundedCornerShape(MiniatureRingCorner),
                )
                .padding(MiniatureRingGap),
        ) {
            WidgetMiniature(background)
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(background.labelRes),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(
                minFontSize = 10.sp,
                maxFontSize = MaterialTheme.typography.labelLarge.fontSize,
            ),
        )
    }
}

@Composable
private fun WidgetMiniature(background: WidgetBackground) {
    val scheme = MaterialTheme.colorScheme
    val accents = LocalAccentPalette.current
    val wallpaper = Brush.linearGradient(listOf(accents.indigo.accent, accents.orange.container))
    val transparent = background == WidgetBackground.TRANSPARENT
    val strong = if (transparent) Color.White else scheme.onSurface
    val weak = if (transparent) Color.White.copy(alpha = 0.8f) else scheme.onSurfaceVariant

    Box(
        modifier = Modifier
            .size(width = MiniatureWidth, height = MiniatureHeight)
            .clip(RoundedCornerShape(MiniatureCorner))
            .background(wallpaper)
            .padding(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(scheme.surface.copy(alpha = background.cardAlpha))
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(16.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(scheme.primaryContainer),
            )
            Spacer(Modifier.width(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                TextBar(color = strong, width = 36.dp)
                TextBar(color = weak, width = 24.dp)
            }
        }
    }
}

@Composable
private fun TextBar(color: Color, width: Dp) {
    Box(
        modifier = Modifier
            .size(width = width, height = 5.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(color),
    )
}

internal val WidgetBackground.labelRes: Int
    @StringRes get() = when (this) {
        WidgetBackground.SOLID -> R.string.widget_config_background_solid
        WidgetBackground.TRANSLUCENT -> R.string.widget_config_background_translucent
        WidgetBackground.TRANSPARENT -> R.string.widget_config_background_transparent
    }

private val MiniatureWidth = 80.dp
private val MiniatureHeight = 60.dp
private val MiniatureCorner = 16.dp
private val MiniatureRingGap = 5.dp

private val MiniatureRingCorner = 20.dp
