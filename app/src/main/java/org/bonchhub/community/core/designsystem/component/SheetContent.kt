package org.bonchhub.community.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.BonchMotion

@Composable
fun BonchSheetColumn(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = 12.dp)
            .padding(bottom = 24.dp),
    ) {
        if (title != null) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 4.dp).padding(top = 8.dp),
            )
        }
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp).padding(top = 4.dp),
            )
        }
        if (title != null || subtitle != null) {
            Spacer(Modifier.height(16.dp))
        }
        content()
    }
}

@Immutable
data class BonchAction(
    val icon: ImageVector,
    val label: String,
    val isDestructive: Boolean = false,
    val enabled: Boolean = true,
    val detail: String? = null,
    val confirm: BonchConfirmation? = null,
    val onClick: () -> Unit,
)

@Immutable
data class BonchConfirmation(
    val title: String,
    val confirmLabel: String,
    val body: String? = null,
)

fun <S> AnimatedContentTransitionScope<S>.bonchSheetPaneTransform(): ContentTransform =
    (fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects))
        .using(SizeTransform(clip = false) { _, _ -> BonchMotion.Expand })

@Composable
fun BonchActionSheet(
    actions: List<BonchAction>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
) {
    BonchModalSheet(onDismissRequest = onDismiss, modifier = modifier) {
        val closer = rememberSheetCloser()
        var confirming by remember { mutableStateOf<BonchAction?>(null) }
        AnimatedContent(
            targetState = confirming,
            transitionSpec = { bonchSheetPaneTransform() },
            label = "action-sheet",
        ) { pending ->
            val question = pending?.confirm
            if (pending == null || question == null) {
                BonchSheetColumn(title = title, subtitle = subtitle) {
                    BonchListSection(items = actions) { action, shape ->
                        BonchActionRow(
                            action = action.copy(
                                onClick = {
                                    if (action.confirm != null) confirming = action else closer.closeThen { onDismiss(); action.onClick() }
                                },
                            ),
                            shape = shape,
                        )
                    }
                    Spacer(Modifier.height(BonchListDefaults.RowSpacing))
                }
            } else {
                BonchConfirmContent(
                    icon = pending.icon,
                    title = question.title,
                    body = question.body,
                    confirmLabel = question.confirmLabel,
                    isDestructive = pending.isDestructive,
                    onConfirm = { closer.closeThen { onDismiss(); pending.onClick() } },
                    onCancel = { confirming = null },
                )
            }
        }
    }
}

@Composable
fun BonchActionRow(
    action: BonchAction,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    val content = when {
        !action.enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = DisabledAlpha)
        action.isDestructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }

    BonchListRow(
        shape = shape,
        modifier = modifier,
        onClick = action.onClick.takeIf { action.enabled },
    ) {
        Icon(
            imageVector = action.icon,
            contentDescription = null,
            tint = if (action.isDestructive || !action.enabled) {
                content
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(ActionIconSize),
        )
        Spacer(Modifier.width(16.dp))
        BonchRowText(title = action.label, subtitle = action.detail, titleColor = content, titleMaxLines = 1)
    }
}

@Composable
fun BonchConfirmSheet(
    icon: ImageVector,
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    body: String? = null,
    isDestructive: Boolean = false,
) {
    BonchModalSheet(onDismissRequest = onDismiss, modifier = modifier) {
        val closer = rememberSheetCloser()
        BonchConfirmContent(
            icon = icon,
            title = title,
            body = body,
            confirmLabel = confirmLabel,
            isDestructive = isDestructive,
            onConfirm = { closer.closeThen(onConfirm) },
            onCancel = { closer.closeThen(onDismiss) },
        )
    }
}

@Composable
fun BonchConfirmContent(
    icon: ImageVector,
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    body: String? = null,
    isDestructive: Boolean = false,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(top = 8.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isDestructive) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(32.dp),
        )

        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        if (body != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.height(24.dp))
        OutlinedButton(
            onClick = onConfirm,
            modifier = Modifier.fillMaxWidth(),
            colors = if (isDestructive) {
                ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                )
            } else {
                ButtonDefaults.outlinedButtonColors()
            },
        ) {
            Text(confirmLabel)
        }
        Spacer(Modifier.height(4.dp))
        TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_cancel))
        }
    }
}

private const val DisabledAlpha = 0.38f

private val ActionIconSize = 24.dp

@Composable
fun BonchNoticeSheet(
    icon: ImageVector,
    title: String,
    body: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    onDismiss: () -> Unit,
    secondaryLabel: String? = null,
) {
    BonchModalSheet(onDismissRequest = onDismiss) {
        val closer = rememberSheetCloser()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp),
            )
            Spacer(Modifier.height(16.dp))
            Text(text = title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = { closer.closeThen(onPrimary) }, modifier = Modifier.fillMaxWidth()) { Text(primaryLabel) }
            if (secondaryLabel != null) {
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = { closer.closeThen(onDismiss) }, modifier = Modifier.fillMaxWidth()) { Text(secondaryLabel) }
            }
        }
    }
}
