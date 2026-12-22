package org.bonchhub.community.feature.users.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.core.designsystem.theme.BonchMotion

enum class ProfileActionStyle { PROMINENT, STANDARD, DESTRUCTIVE }

@Immutable
data class ProfileActionItem(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val style: ProfileActionStyle = ProfileActionStyle.STANDARD,
    val description: String? = null,
    val isBusy: Boolean = false,
    val enabled: Boolean = true,
)

@Composable
fun ProfileActionsRow(items: List<ProfileActionItem>, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { item ->
            ProfileActionButton(item = item, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun ProfileActionButton(item: ProfileActionItem, modifier: Modifier = Modifier) {
    val (container, content) = item.style.colors()
    val enabled = item.enabled && !item.isBusy

    Column(
        modifier = modifier.alpha(if (item.enabled) 1f else DisabledAlpha),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            onClick = item.onClick,
            enabled = enabled,
            shape = CircleShape,
            color = container,
            contentColor = content,
            modifier = Modifier
                .size(ButtonSize)
                .semantics {
                    role = Role.Button
                    item.description?.let { contentDescription = it }
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                AnimatedContent(
                    targetState = item.isBusy,
                    transitionSpec = {
                        fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects)
                    },
                    label = "profile-action-busy",
                ) { busy ->
                    if (busy) {
                        CircularProgressIndicator(
                            color = content,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (item.style == ProfileActionStyle.DESTRUCTIVE) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

@Composable
private fun ProfileActionStyle.colors(): Pair<Color, Color> = with(MaterialTheme.colorScheme) {
    when (this@colors) {
        ProfileActionStyle.PROMINENT -> primary to onPrimary
        ProfileActionStyle.STANDARD -> secondaryContainer to onSecondaryContainer
        ProfileActionStyle.DESTRUCTIVE -> errorContainer to onErrorContainer
    }
}

private const val DisabledAlpha = 0.38f

private val ButtonSize = 56.dp
