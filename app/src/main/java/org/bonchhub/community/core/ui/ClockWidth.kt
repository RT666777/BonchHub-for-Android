package org.bonchhub.community.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.max

@Composable
fun rememberClockWidth(style: TextStyle, minimum: Dp): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(style, density, minimum, measurer) {
        val widest = ('0'..'9').maxOf { digit ->
            measurer.measure("$digit$digit:$digit$digit", style, maxLines = 1, softWrap = false).size.width
        }
        max(minimum, with(density) { widest.toDp() })
    }
}
