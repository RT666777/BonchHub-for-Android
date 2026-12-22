package org.bonchhub.community.feature.messenger.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.messenger.domain.MessageReaction
import org.bonchhub.community.feature.messenger.domain.showsReactorFaces
import org.bonchhub.community.feature.wall.domain.ReactionCatalog

@Immutable
data class ReactorFace(val name: String, val avatarUrl: String?)

@Immutable
data class BubbleReactions(
    val chips: List<MessageReaction>,
    val viewerId: String?,
    val isGroup: Boolean,
    val faceOf: (String) -> ReactorFace,
    val onToggle: ((String) -> Unit)?,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessageReactionChips(
    reactions: BubbleReactions,
    isOutgoing: Boolean,
    maxWidth: Dp,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHaptics.current
    FlowRow(
        modifier = modifier.widthIn(max = maxWidth),
        horizontalArrangement = Arrangement.spacedBy(4.dp, if (isOutgoing) Alignment.End else Alignment.Start),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        reactions.chips.forEach { chip ->
            val mine = reactions.viewerId != null && reactions.viewerId in chip.userIds
            val faces = showsReactorFaces(chip, reactions.chips, reactions.isGroup)
            val container by animateColorAsState(
                targetValue = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                animationSpec = BonchMotion.EffectsColor,
                label = "reaction-chip",
            )
            val emoji = ReactionCatalog.display(chip.emoji)
            val description = stringResource(R.string.wall_reaction_chip, emoji, chip.count)
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(container)
                    .then(
                        if (mine) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier,
                    )
                    .clickable(enabled = reactions.onToggle != null, role = Role.Button) {
                        haptics.toggle(!mine)
                        reactions.onToggle?.invoke(chip.emoji)
                    }
                    .semantics {
                        selected = mine
                        contentDescription = description
                    }
                    .padding(start = 8.dp, end = if (faces) 4.dp else 9.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = emoji, fontSize = 15.sp)
                Spacer(Modifier.width(4.dp))
                if (faces) {
                    ReactorFaces(userIds = mineFirst(chip.userIds, reactions.viewerId), faceOf = reactions.faceOf)
                } else {
                    AnimatedContent(
                        targetState = chip.count,
                        transitionSpec = {
                            val up = targetState > initialState
                            (slideInVertically(BonchMotion.Slide) { if (up) it else -it } + fadeIn(BonchMotion.Effects)) togetherWith
                                (slideOutVertically(BonchMotion.Slide) { if (up) -it else it } + fadeOut(BonchMotion.Effects))
                        },
                        label = "reaction-count",
                    ) { count ->
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (mine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReactorFaces(userIds: List<String>, faceOf: (String) -> ReactorFace) {
    Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
        userIds.forEach { userId ->
            val face = faceOf(userId)
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(1.dp),
            ) {
                BonchAvatar(name = face.name, size = FaceSize, photoUrl = face.avatarUrl)
            }
        }
    }
}

private fun mineFirst(userIds: List<String>, viewerId: String?): List<String> =
    if (viewerId == null || viewerId !in userIds) userIds else listOf(viewerId) + (userIds - viewerId)

private val FaceSize = 18.dp
