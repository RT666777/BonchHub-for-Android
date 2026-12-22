package org.bonchhub.community.feature.wall.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.webLinkRanges
import org.bonchhub.community.feature.username.domain.usernameMentions
import org.bonchhub.community.feature.username.ui.LocalOpenUsername

const val WALL_COLLAPSED_LINES = 8

@Composable
fun WallPostText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    collapsible: Boolean = true,
    leading: AnnotatedString? = null,
) {
    var expanded by rememberSaveable(text) { mutableStateOf(false) }
    var isLong by remember(text) { mutableStateOf(false) }
    val body = rememberWallText(text, MaterialTheme.colorScheme.primary)
    val annotated = remember(body, leading) {
        if (leading == null) body else buildAnnotatedString {
            append(leading)
            append(' ')
            append(body)
        }
    }

    Column(modifier = modifier.animateContentSize(BonchMotion.Expand)) {
        Text(
            text = annotated,
            style = style,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = if (collapsible && !expanded) WALL_COLLAPSED_LINES else Int.MAX_VALUE,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { layout -> if (layout.hasVisualOverflow) isLong = true },
        )
        if (collapsible && isLong) {
            TextButton(
                onClick = { expanded = !expanded },
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
            ) {
                Text(stringResource(if (expanded) R.string.wall_post_show_less else R.string.wall_post_show_more))
            }
        }
    }
}

@Composable
private fun rememberWallText(text: String, linkColor: Color): AnnotatedString {
    val openUsername = LocalOpenUsername.current
    return remember(text, linkColor, openUsername) {
        val links = webLinkRanges(text)
        val mentions = usernameMentions(text).filter { mention ->
            links.none { link -> mention.range.first <= link.last && link.first <= mention.range.last }
        }
        if (links.isEmpty() && mentions.isEmpty()) return@remember AnnotatedString(text)
        val styles = TextLinkStyles(style = SpanStyle(color = linkColor))
        buildAnnotatedString {
            append(text)
            links.forEach { range ->
                addLink(LinkAnnotation.Url(text.substring(range), styles), range.first, range.last + 1)
            }
            mentions.forEach { mention ->
                addLink(
                    LinkAnnotation.Clickable(
                        tag = mention.username,
                        styles = styles,
                        linkInteractionListener = { openUsername(mention.username) },
                    ),
                    mention.range.first,
                    mention.range.last + 1,
                )
            }
        }
    }
}
