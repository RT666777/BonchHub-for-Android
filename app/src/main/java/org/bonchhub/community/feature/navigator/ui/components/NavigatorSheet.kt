package org.bonchhub.community.feature.navigator.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.feature.navigator.domain.MapPlace
import org.bonchhub.community.feature.navigator.ui.placeColors
import org.bonchhub.community.feature.navigator.ui.placeGlyph

internal val SheetPadding = 12.dp

internal val SheetBottomPadding = 12.dp

@Composable
internal fun NavigatorCardLayout(
    maxHeight: Dp,
    bottomInset: Dp,
    onRestingHeight: (Dp) -> Unit,
    modifier: Modifier = Modifier,
    restingFraction: Float? = null,
    fillsHeight: Boolean = false,
    listState: LazyListState = rememberLazyListState(),
    peek: @Composable ColumnScope.() -> Unit,
    body: LazyListScope.() -> Unit,
) {
    val density = LocalDensity.current
    var peekHeight by remember { mutableIntStateOf(0) }
    var totalHeight by remember { mutableIntStateOf(0) }

    fun report() {
        val peekDp = with(density) { peekHeight.toDp() }
        val resting = if (restingFraction == null) {
            peekDp
        } else {
            minOf(with(density) { totalHeight.toDp() }, maxOf(peekDp, maxHeight * restingFraction))
        }
        onRestingHeight(resting)
    }

    val keyboard = with(density) { WindowInsets.ime.getBottom(this).toDp() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (fillsHeight) Modifier.height(maxHeight) else Modifier.heightIn(max = maxHeight))
            .onSizeChanged {
                totalHeight = it.height
                report()
            },
    ) {
        Column(
            Modifier.onSizeChanged {
                peekHeight = it.height
                report()
            },
            content = peek,
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f, fill = false),
            contentPadding = PaddingValues(
                start = SheetPadding,
                end = SheetPadding,
                bottom = maxOf(bottomInset, keyboard + SheetPadding),
            ),
            content = body,
        )
    }
}

@Composable
internal fun CardHeader(
    title: String,
    subtitle: String?,
    onClose: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = SheetPadding + 4.dp, end = SheetPadding, bottom = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f).padding(top = 4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = subtitleColor,
                )
            }
        }
        if (onClose != null) {
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                onClick = onClose,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                Icon(imageVector = Icons.Default.Close, contentDescription = stringResource(R.string.navigator_close))
            }
        }
    }
}

@Composable
internal fun PlaceRow(
    place: MapPlace,
    title: String,
    detail: String?,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = placeColors(place)
    BonchListRow(shape = shape, onClick = onClick, modifier = modifier) {
        BonchRowIcon(
            icon = ImageVector.vectorResource(placeGlyph(place)),
            container = colors.container,
            tint = colors.accent,
        )
        Spacer(Modifier.width(12.dp))
        BonchRowText(title = title, subtitle = detail?.takeIf(String::isNotEmpty))
    }
}

@Immutable
internal data class StripTile(
    val key: Any,
    @param:DrawableRes val glyph: Int,
    val colors: AccentColors,
    val title: String,
    val detail: String? = null,
    val onClick: () -> Unit,
)

@Composable
internal fun TileStrip(tiles: List<StripTile>, modifier: Modifier = Modifier) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = SheetPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(tiles, key = { it.key }) { tile ->
            Surface(
                onClick = tile.onClick,
                shape = BonchListDefaults.RowShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.width(TileWidth),
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BonchRowIcon(
                        icon = ImageVector.vectorResource(tile.glyph),
                        container = tile.colors.container,
                        tint = tile.colors.accent,
                    )
                    Text(
                        text = tile.title,
                        style = wholeWordStyle(tile.title, MaterialTheme.typography.labelLarge, TileWidth - 16.dp),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        minLines = if (tile.detail == null) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    if (tile.detail != null) {
                        Text(
                            text = tile.detail,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

internal fun Modifier.bleed(horizontal: Dp): Modifier = layout { measurable, constraints ->
    val extra = horizontal.roundToPx() * 2
    val placeable = measurable.measure(
        constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra),
    )
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
}

private val TileWidth = 92.dp

@Composable
private fun wholeWordStyle(text: String, base: TextStyle, width: Dp): TextStyle {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(text, base, width, density) {
        val available = with(density) { width.toPx() }
        val widest = text.split(' ').filter(String::isNotEmpty).maxOfOrNull { word ->
            measurer.measure(word, base, maxLines = 1, softWrap = false, density = density).size.width
        } ?: 0
        if (widest <= available) return@remember base
        val scaled = base.fontSize * (available / widest)
        base.copy(fontSize = if (scaled < MinTileTitleSize) MinTileTitleSize else scaled)
    }
}

private val MinTileTitleSize = 11.sp

@Composable
internal fun ActionRow(
    icon: ImageVector,
    title: String,
    detail: String,
    shape: Shape,
    onClick: () -> Unit,
) {
    BonchListRow(shape = shape, onClick = onClick) {
        BonchRowIcon(
            icon = icon,
            container = MaterialTheme.colorScheme.secondaryContainer,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
        )
        Spacer(Modifier.width(12.dp))
        BonchRowText(title = title, subtitle = detail, titleColor = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun RowGlyph(icon: ImageVector, tint: Color, modifier: Modifier = Modifier) {
    Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = modifier.size(22.dp))
}

internal fun <S> AnimatedContentTransitionScope<S>.fadeThroughSpec(): ContentTransform =
    fadeIn(BonchMotion.FadeThroughIn) togetherWith fadeOut(BonchMotion.FadeThroughOut)
