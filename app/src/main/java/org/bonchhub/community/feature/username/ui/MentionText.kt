package org.bonchhub.community.feature.username.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import org.bonchhub.community.feature.username.domain.usernameMentions

val LocalOpenUsername: ProvidableCompositionLocal<(String) -> Unit> =
    compositionLocalOf { {} }

@Composable
fun MentionText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    mentionColor: Color = MaterialTheme.colorScheme.primary,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val open = LocalOpenUsername.current
    val annotated = rememberMentionedText(text = text, mentionColor = mentionColor, onOpen = open)

    Text(
        text = annotated,
        modifier = modifier,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = overflow,
    )
}

@Composable
fun rememberMentionedText(
    text: String,
    mentionColor: Color,
    onOpen: (String) -> Unit,
): AnnotatedString = remember(text, mentionColor, onOpen) {
    val mentions = usernameMentions(text)
    if (mentions.isEmpty()) {
        AnnotatedString(text)
    } else {
        buildAnnotatedString {
            append(text)
            mentions.forEach { mention ->
                addLink(
                    clickable = LinkAnnotation.Clickable(
                        tag = mention.username,
                        styles = TextLinkStyles(style = SpanStyle(color = mentionColor)),
                        linkInteractionListener = { onOpen(mention.username) },
                    ),
                    start = mention.range.first,
                    end = mention.range.last + 1,
                )
            }
        }
    }
}
