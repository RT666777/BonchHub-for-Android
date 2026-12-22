package org.bonchhub.community.feature.users.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.feature.presence.domain.UserPresence
import org.bonchhub.community.feature.presence.ui.PresenceAvatar
import org.bonchhub.community.feature.users.domain.PublicUser

private val ShelfAvatarSize = 56.dp

private val ShelfItemWidth = 68.dp

@Composable
fun OnlineShelf(
    users: List<PublicUser>,
    labels: Map<String, String>,
    presence: Map<String, UserPresence>,
    gutter: Dp,
    onOpenProfile: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        BonchSectionHeader(stringResource(R.string.users_online_now))
        LazyRow(
            modifier = Modifier.bleed(gutter),
            contentPadding = PaddingValues(horizontal = gutter),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(items = users, key = { it.userId }) { user ->
                ShelfFace(
                    user = user,
                    label = labels[user.userId] ?: user.displayName,
                    presence = presence[user.userId] ?: UserPresence.Online,
                    onClick = { onOpenProfile(user.userId) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ShelfFace(
    user: PublicUser,
    label: String,
    presence: UserPresence,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(ShelfItemWidth)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClickLabel = user.displayName, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PresenceAvatar(
            name = user.displayName,
            photoUrl = user.avatarUrl,
            size = ShelfAvatarSize,
            presence = presence,
            ringColor = MaterialTheme.colorScheme.surface,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

private fun Modifier.bleed(by: Dp): Modifier = layout { measurable, constraints ->
    val extra = by.roundToPx() * 2
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = constraints.minWidth + extra,
            maxWidth = constraints.maxWidth + extra,
        ),
    )
    layout(constraints.maxWidth, placeable.height) {
        placeable.place(-extra / 2, 0)
    }
}
