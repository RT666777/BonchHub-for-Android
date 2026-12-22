package org.bonchhub.community.feature.identitylink.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.SkeletonBlock
import org.bonchhub.community.core.designsystem.component.rememberSkeletonAlpha
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.openUrl
import org.bonchhub.community.feature.identitylink.domain.IdentityLinkConfirmation
import org.bonchhub.community.feature.identitylink.domain.IdentityLinkFailure
import org.bonchhub.community.feature.identitylink.domain.IdentityLinkRefusal

private val HeaderGlyphSize = 56.dp

private val MinPhaseHeight = 280.dp

@Composable
fun IdentityLinkSheet(
    state: IdentityLinkUiState,
    onApprove: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalHaptics.current
    val phase = state.phase

    LaunchedEffect(phase) {
        if (phase is IdentityLinkPhase.Approved) haptics.confirm()
    }

    BonchModalSheet(onDismissRequest = onDismiss) {
        BonchSheetColumn {
            AnimatedContent(
                targetState = phase,
                contentKey = { it.key },
                transitionSpec = {
                    fadeIn(BonchMotion.FadeThroughIn) togetherWith fadeOut(BonchMotion.FadeThroughOut)
                },
                label = "identity-link",
            ) { current ->
                Column(
                    modifier = Modifier.defaultMinSize(minHeight = MinPhaseHeight),
                    verticalArrangement = Arrangement.Center,
                ) {
                    when (current) {
                        IdentityLinkPhase.Loading -> LoadingPlaceholder()

                        is IdentityLinkPhase.Consent -> Consent(
                            confirmation = current.confirmation,
                            isSubmitting = state.isSubmitting,
                            onApprove = onApprove,
                            onDismiss = onDismiss,
                        )

                        is IdentityLinkPhase.Approved -> Approved(
                            confirmation = current.confirmation,
                            onDismiss = onDismiss,
                        )

                        is IdentityLinkPhase.Failed -> Failure(
                            refusal = current.refusal,
                            onRetry = onRetry,
                            onDismiss = onDismiss,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Consent(
    confirmation: IdentityLinkConfirmation,
    isSubmitting: Boolean,
    onApprove: () -> Unit,
    onDismiss: () -> Unit,
) {
    Header(
        title = confirmation.clientTitle,
        subtitle = stringResource(
            if (confirmation.isRelink) {
                R.string.identity_link_subtitle_relink
            } else {
                R.string.identity_link_subtitle
            },
        ),
    )

    BonchListSection(
        items = confirmation.scopeRows(),
        header = stringResource(R.string.identity_link_scope_header),
        footer = stringResource(
            R.string.identity_link_scope_footer,
            confirmation.clientTitle,
            confirmation.scopeSummary,
        ),
    ) { row, shape ->
        ScopeRow(row = row, shape = shape)
    }

    if (confirmation.subjectLabel != null) {
        Spacer(Modifier.height(16.dp))
        BonchListSection(
            items = listOf(
                ScopeRowItem(icon = Icons.AutoMirrored.Filled.Send, label = confirmation.subjectLabel),
            ),
            footer = stringResource(R.string.identity_link_account_footer),
        ) { row, shape ->
            ScopeRow(row = row, shape = shape, muted = true)
        }
    }

    Spacer(Modifier.height(20.dp))
    Button(
        onClick = onApprove,
        enabled = !isSubmitting,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (isSubmitting) {
            CircularProgressIndicator(
                modifier = Modifier.size(ButtonSpinnerSize),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp,
            )
        } else {
            Text(stringResource(R.string.identity_link_approve))
        }
    }
    TextButton(
        onClick = onDismiss,
        enabled = !isSubmitting,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.identity_link_decline))
    }
}

@Composable
private fun Approved(confirmation: IdentityLinkConfirmation, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val returnUrl = confirmation.returnUrl

    MessageState(
        icon = Icons.Default.CheckCircle,
        title = stringResource(R.string.identity_link_approved_title),
        body = stringResource(R.string.identity_link_approved_body, confirmation.clientTitle),
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth(),
    )

    Spacer(Modifier.height(24.dp))
    Button(
        onClick = {
            if (returnUrl != null) context.openUrl(returnUrl)
            onDismiss()
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            stringResource(
                if (returnUrl != null) R.string.identity_link_return else R.string.action_save,
            ),
        )
    }
}

@Composable
private fun Failure(
    refusal: IdentityLinkRefusal,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    MessageState(
        icon = refusal.failure.icon,
        title = stringResource(refusal.failure.titleRes),
        body = refusal.serverMessage ?: stringResource(refusal.failure.bodyRes),
        tint = MaterialTheme.colorScheme.error,
        modifier = Modifier.fillMaxWidth(),
    )

    Spacer(Modifier.height(24.dp))
    if (refusal.failure.isWorthRetrying) {
        Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_retry))
        }
        TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_close))
        }
    } else {
        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_close))
        }
    }
}

@Composable
private fun LoadingPlaceholder() {
    val alpha = rememberSkeletonAlpha()

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(HeaderGlyphSize)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
        SkeletonBlock(width = 140.dp, height = 20.dp, alpha = alpha)
        SkeletonBlock(width = 220.dp, height = 14.dp, alpha = alpha)
    }

    Spacer(Modifier.height(20.dp))
    Column(verticalArrangement = Arrangement.spacedBy(BonchListDefaults.RowSpacing)) {
        repeat(SKELETON_ROWS) { index ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(BonchListDefaults.rowShape(index, SKELETON_ROWS))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 16.dp, vertical = 20.dp),
            ) {
                SkeletonBlock(width = 160.dp, height = 14.dp, alpha = alpha)
            }
        }
    }
}

@Composable
private fun Header(title: String, subtitle: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 8.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(HeaderGlyphSize)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = BonchIcons.School,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }

        Spacer(Modifier.height(12.dp))
        Text(text = title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

private data class ScopeRowItem(val icon: ImageVector, val label: String)

@Composable
private fun ScopeRow(row: ScopeRowItem, shape: Shape, muted: Boolean = false) {
    BonchListRow(shape = shape) {
        Icon(
            imageVector = row.icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(ScopeIconSize),
        )
        Spacer(Modifier.width(16.dp))
        BonchRowText(
            title = row.label,
            titleColor = if (muted) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun IdentityLinkConfirmation.scopeRows(): List<ScopeRowItem> = buildList {
    add(
        ScopeRowItem(
            icon = Icons.Default.Person,
            label = student.displayName.ifEmpty { stringResource(R.string.identity_link_name_fallback) },
        ),
    )
    student.groupName?.let { add(ScopeRowItem(icon = BonchIcons.People, label = it)) }
}

private val IdentityLinkFailure.icon: ImageVector
    get() = when (this) {
        IdentityLinkFailure.CABINET_NOT_LINKED, IdentityLinkFailure.SIGNED_OUT -> Icons.Default.Lock
        IdentityLinkFailure.REQUEST_EXPIRED -> Icons.Default.Info
        IdentityLinkFailure.ALREADY_LINKED -> Icons.Default.Person
        IdentityLinkFailure.REFUSED, IdentityLinkFailure.UNAVAILABLE -> Icons.Default.Warning
    }

private val IdentityLinkFailure.titleRes: Int
    get() = when (this) {
        IdentityLinkFailure.CABINET_NOT_LINKED -> R.string.identity_link_error_cabinet_title
        IdentityLinkFailure.REQUEST_EXPIRED -> R.string.identity_link_error_expired_title
        IdentityLinkFailure.ALREADY_LINKED -> R.string.identity_link_error_taken_title
        IdentityLinkFailure.SIGNED_OUT -> R.string.identity_link_error_signed_out_title
        IdentityLinkFailure.REFUSED -> R.string.identity_link_error_refused_title
        IdentityLinkFailure.UNAVAILABLE -> R.string.identity_link_error_unavailable_title
    }

private val IdentityLinkFailure.bodyRes: Int
    get() = when (this) {
        IdentityLinkFailure.CABINET_NOT_LINKED -> R.string.identity_link_error_cabinet_body
        IdentityLinkFailure.REQUEST_EXPIRED -> R.string.identity_link_error_expired_body
        IdentityLinkFailure.ALREADY_LINKED -> R.string.identity_link_error_taken_body
        IdentityLinkFailure.SIGNED_OUT -> R.string.identity_link_error_signed_out_body
        IdentityLinkFailure.REFUSED -> R.string.identity_link_error_refused_body
        IdentityLinkFailure.UNAVAILABLE -> R.string.identity_link_error_unavailable_body
    }

private val IdentityLinkPhase.key: Int
    get() = when (this) {
        IdentityLinkPhase.Loading -> 0
        is IdentityLinkPhase.Consent -> 1
        is IdentityLinkPhase.Approved -> 2
        is IdentityLinkPhase.Failed -> 3
    }

private val ScopeIconSize = 24.dp

private val ButtonSpinnerSize = 20.dp

private const val SKELETON_ROWS = 2
