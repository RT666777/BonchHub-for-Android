package org.bonchhub.community.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.core.designsystem.theme.BonchMotion

@Composable
fun StrikethroughText(
    text: String,
    struck: Boolean,
    color: Color,
    struckColor: Color,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    val progress by animateFloatAsState(if (struck) 1f else 0f, BonchMotion.Progress, label = "strike")
    val shown by animateColorAsState(if (struck) struckColor else color, BonchMotion.EffectsColor, label = "strike-colour")
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = text,
        style = style,
        color = shown,
        fontWeight = fontWeight,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { layout = it },
        modifier = modifier.drawWithContent {
            drawContent()
            val result = layout ?: return@drawWithContent
            if (progress <= 0f) return@drawWithContent
            val widths = (0 until result.lineCount).map { result.getLineRight(it) - result.getLineLeft(it) }
            var remaining = widths.sum() * progress.coerceAtMost(1f)
            val stroke = 1.5.dp.toPx()
            for (line in 0 until result.lineCount) {
                if (remaining <= 0f) break
                val left = result.getLineLeft(line)
                val length = minOf(widths[line], remaining)
                val y = result.getLineBaseline(line) - (result.getLineBaseline(line) - result.getLineTop(line)) * 0.3f
                drawLine(shown, Offset(left, y), Offset(left + length, y), strokeWidth = stroke)
                remaining -= length
            }
        },
    )
}
