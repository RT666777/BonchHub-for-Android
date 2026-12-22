package org.bonchhub.community.feature.social.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.rememberLastNonNull
import org.bonchhub.community.feature.feed.ui.countText
import org.bonchhub.community.feature.social.domain.REQUEST_PREVIEW_LIMIT
import org.bonchhub.community.feature.social.domain.SocialPerson
import org.bonchhub.community.feature.social.domain.requestNames

@androidx.compose.runtime.Immutable
data class FriendRequests(val count: Int, val preview: List<SocialPerson>)

@Composable
fun FriendRequestsBannerSlot(requests: FriendRequests?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shown = rememberLastNonNull(requests)
    AnimatedVisibility(
        visible = requests != null,
        enter = fadeIn(BonchMotion.Effects) + expandVertically(BonchMotion.Expand),
        exit = fadeOut(BonchMotion.Effects) + shrinkVertically(BonchMotion.Expand),
        modifier = modifier,
    ) {
        if (shown != null) {
            FriendRequestsBanner(shown, onClick, Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
private fun FriendRequestsBanner(requests: FriendRequests, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val green = LocalAccentPalette.current.green
    val names = requestNames(requests.preview, requests.count)

    BonchListRow(
        shape = BonchListDefaults.RowShape,
        onClick = onClick,
        containerColor = green.container,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = modifier,
    ) {
        if (requests.preview.isNotEmpty()) {
            AvatarStack(people = requests.preview.take(REQUEST_PREVIEW_LIMIT), size = 36.dp, ringColor = green.container)
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = pluralStringResource(R.plurals.friends_banner_requests, requests.count, countText(requests.count)),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = green.onContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (names != null) {
                val joined = names.shown.joinToString(", ")
                Text(
                    text = if (names.rest > 0) stringResource(R.string.friends_banner_names_more, joined, names.rest) else joined,
                    style = MaterialTheme.typography.bodyMedium,
                    color = green.onContainer.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = green.onContainer.copy(alpha = 0.72f),
        )
    }
}

@Composable
private fun AvatarStack(people: List<SocialPerson>, size: Dp, ringColor: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(-size * 0.36f), verticalAlignment = Alignment.CenterVertically) {
        people.forEachIndexed { index, person ->
            BonchAvatar(
                name = person.name,
                size = size,
                photoUrl = person.avatarUrl,
                modifier = Modifier
                    .zIndex((people.size - index).toFloat())
                    .border(2.dp, ringColor, CircleShape),
            )
        }
    }
}
