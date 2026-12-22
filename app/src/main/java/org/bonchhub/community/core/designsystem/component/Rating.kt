package org.bonchhub.community.core.designsystem.component

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import kotlin.math.roundToInt

@Composable
fun RatingStars(
    rating: Double,
    modifier: Modifier = Modifier,
    starSize: Dp = 16.dp,
    max: Int = 5,
) {
    val filled = rating.roundToInt().coerceIn(0, max)
    val accent = LocalAccentPalette.current.orange.accent

    Row(
        modifier = modifier.clearAndSetSemantics { },
    ) {
        repeat(max) { index ->
            Icon(
                imageVector = if (index < filled) Icons.Filled.Star else Icons.Outlined.Star,
                contentDescription = null,
                tint = if (index < filled) accent else MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.size(starSize),
            )
        }
    }
}

@Composable
fun RatingValue(
    rating: Double?,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.labelLarge,
    starSize: Dp = 15.dp,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = rating?.let { String.format(java.util.Locale.ROOT, "%.1f", it) } ?: "—",
            style = textStyle,
            fontWeight = FontWeight.SemiBold,
            color = if (rating != null) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Spacer(Modifier.width(3.dp))
        Icon(
            imageVector = if (rating != null) Icons.Filled.Star else Icons.Outlined.Star,
            contentDescription = null,
            tint = if (rating != null) {
                LocalAccentPalette.current.orange.accent
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
            modifier = Modifier.size(starSize),
        )
    }
}
