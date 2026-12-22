package org.bonchhub.community.feature.username.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.shareText
import org.bonchhub.community.feature.username.domain.Username

@Composable
fun UsernameRow(
    username: String?,
    shape: Shape,
    onOpenEditor: () -> Unit,
    onShowActions: () -> Unit,
    onShowCode: () -> Unit,
) {
    val accent = LocalAccentPalette.current.blue

    BonchListRow(
        shape = shape,
        onClick = onOpenEditor,
        onLongClick = onShowActions.takeIf { username != null },
        contentPadding = if (username == null) {
            PaddingValues(horizontal = 16.dp, vertical = 14.dp)
        } else {
            PaddingValues(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
        },
    ) {
        BonchRowIcon(
            icon = BonchIcons.AlternateEmail,
            container = accent.container,
            tint = accent.onContainer,
        )
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = stringResource(R.string.username_title),
            subtitle = username?.let(Username::display)
                ?: stringResource(R.string.username_none),
            subtitleColor = if (username != null) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            titleMaxLines = 1,
        )
        Spacer(Modifier.width(8.dp))
        if (username == null) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            IconButton(onClick = onShowCode) {
                Icon(
                    imageVector = BonchIcons.QrCode,
                    contentDescription = stringResource(R.string.username_code_title),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
fun UsernameActionSheet(
    username: String,
    onCopy: (String) -> Unit,
    onShowCode: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val display = Username.display(username)
    val link = Username.link(username)

    BonchActionSheet(
        onDismiss = onDismiss,
        title = display,
        actions = listOf(
            BonchAction(
                icon = BonchIcons.ContentCopy,
                label = stringResource(R.string.username_copy_name),
                onClick = {
                    onDismiss()
                    onCopy(display)
                },
            ),
            BonchAction(
                icon = BonchIcons.Link,
                label = stringResource(R.string.username_copy_link),
                onClick = {
                    onDismiss()
                    onCopy(link)
                },
            ),
            BonchAction(
                icon = Icons.Default.Share,
                label = stringResource(R.string.username_share),
                onClick = {
                    onDismiss()
                    context.shareText(link)
                },
            ),
            BonchAction(
                icon = BonchIcons.QrCode,
                label = stringResource(R.string.username_code_title),
                onClick = {
                    onDismiss()
                    onShowCode()
                },
            ),
        ),
    )
}
