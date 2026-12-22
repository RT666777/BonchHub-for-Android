package org.bonchhub.community.feature.announcements.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import org.bonchhub.community.feature.announcements.domain.AnnouncementBlock
import org.bonchhub.community.feature.announcements.domain.AnnouncementRichText
import org.bonchhub.community.feature.announcements.domain.InlineStyle
import org.bonchhub.community.feature.announcements.domain.InlineText

@Composable
fun AnnouncementRichTextView(
    content: AnnouncementRichText,
    onLink: (String) -> Unit,
    onMention: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val typography = MaterialTheme.typography
    val accent = MaterialTheme.colorScheme.primary
    val codeBackground = MaterialTheme.colorScheme.surfaceContainerHighest
    val link by rememberUpdatedState(onLink)
    val mention by rememberUpdatedState(onMention)

    SelectionContainer(modifier = modifier) {
        Column(Modifier.fillMaxWidth()) {
            content.blocks.forEachIndexed { index, block ->
                val annotated = remember(block, accent, codeBackground) {
                    block.text.toAnnotatedString(
                        accent = accent,
                        codeBackground = codeBackground,
                        onLink = { link(it) },
                        onMention = { mention(it) },
                    )
                }
                Text(
                    text = annotated,
                    style = block.kind.style(
                        heading = typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        subheading = typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        paragraph = typography.bodyLarge,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = if (index == 0) 0.dp else block.kind.gap),
                )
            }
        }
    }
}

private fun AnnouncementBlock.Kind.style(heading: TextStyle, subheading: TextStyle, paragraph: TextStyle) = when (this) {
    AnnouncementBlock.Kind.HEADING -> heading
    AnnouncementBlock.Kind.SUBHEADING -> subheading
    AnnouncementBlock.Kind.PARAGRAPH -> paragraph
}

private val AnnouncementBlock.Kind.gap
    get() = when (this) {
        AnnouncementBlock.Kind.HEADING -> 20.dp
        AnnouncementBlock.Kind.SUBHEADING -> 16.dp
        AnnouncementBlock.Kind.PARAGRAPH -> 10.dp
    }

private fun InlineText.toAnnotatedString(
    accent: Color,
    codeBackground: Color,
    onLink: (String) -> Unit,
    onMention: (String) -> Unit,
): AnnotatedString = buildAnnotatedString {
    append(text)
    spans.forEach { span ->
        when (val style = span.style) {
            InlineStyle.Bold -> addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), span.start, span.end)
            InlineStyle.Italic -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), span.start, span.end)
            InlineStyle.Strikethrough ->
                addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), span.start, span.end)
            InlineStyle.Code -> addStyle(
                SpanStyle(fontFamily = FontFamily.Monospace, background = codeBackground),
                span.start,
                span.end,
            )
            is InlineStyle.Link -> addLink(
                LinkAnnotation.Clickable(
                    tag = style.url,
                    styles = TextLinkStyles(SpanStyle(color = accent, textDecoration = TextDecoration.Underline)),
                    linkInteractionListener = { onLink(style.url) },
                ),
                span.start,
                span.end,
            )
            is InlineStyle.Mention -> addLink(
                LinkAnnotation.Clickable(
                    tag = style.username,
                    styles = TextLinkStyles(SpanStyle(color = accent)),
                    linkInteractionListener = { onMention(style.username) },
                ),
                span.start,
                span.end,
            )
        }
    }
}
