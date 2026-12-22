package org.bonchhub.community.feature.presence.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.presence.domain.UserPresence

private const val DotShare = 14f / 48f

private val DotRing = 2.dp

@Composable
fun PresenceAvatar(
    name: String,
    photoUrl: String?,
    size: Dp,
    presence: UserPresence?,
    ringColor: Color,
    modifier: Modifier = Modifier,
) {
    val dot = size * DotShare
    val green = LocalAccentPalette.current.green.accent

    Box(modifier = modifier.size(size)) {
        BonchAvatar(name = name, size = size, photoUrl = photoUrl)
        AnimatedVisibility(
            visible = presence?.online == true,
            enter = scaleIn(BonchMotion.Effects) + fadeIn(BonchMotion.Effects),
            exit = scaleOut(BonchMotion.Effects) + fadeOut(BonchMotion.Effects),
            modifier = Modifier.align(Alignment.BottomEnd),
        ) {
            Box(
                modifier = Modifier
                    .size(dot)
                    .clip(CircleShape)
                    .background(green)
                    .border(DotRing, ringColor, CircleShape),
            )
        }
    }
}
