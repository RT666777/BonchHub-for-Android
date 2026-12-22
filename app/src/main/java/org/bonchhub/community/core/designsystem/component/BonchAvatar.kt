package org.bonchhub.community.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette

@Composable
fun BonchAvatar(
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
    photoUrl: String? = null,
) {
    val palette = LocalAccentPalette.current
    val family = palette.families[avatarColorIndex(name, palette.families.size)]

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(family.container),
        contentAlignment = Alignment.Center,
    ) {
        val fontSize = avatarFontSize(size)
        Text(
            text = initialsOf(name),
            color = family.onContainer,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = fontSize,
                lineHeight = fontSize,
                fontWeight = FontWeight.SemiBold,
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both,
                ),
            ),
        )

        if (photoUrl != null) {
            AsyncImage(
                model = photoUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

fun initialsOf(name: String): String {
    val letters = name.trim()
        .split(' ', ' ', '\t')
        .mapNotNull { word -> word.firstOrNull { it.isDrawableLetter() } }
        .take(2)
    return if (letters.isEmpty()) "?" else letters.joinToString("").uppercase()
}

fun avatarColorIndex(name: String, familyCount: Int): Int =
    ((name.hashCode() % familyCount) + familyCount) % familyCount

private fun avatarFontSize(size: Dp): TextUnit = (size.value * 0.38f).sp

private fun Char.isDrawableLetter(): Boolean = isLetter() && this !in BlankLetters

private val BlankLetters = setOf(
    '\u115F',
    '\u1160',
    '\u3164',
    '\uFFA0',
    '\u17B4',
    '\u17B5',
)
