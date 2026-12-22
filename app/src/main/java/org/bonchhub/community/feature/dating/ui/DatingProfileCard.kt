package org.bonchhub.community.feature.dating.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.easedScrim
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.dating.domain.DatingLikeTarget
import org.bonchhub.community.feature.dating.domain.DatingProfile
import org.bonchhub.community.feature.dating.domain.DatingRules

class DatingCardActions(
    val onLike: ((DatingLikeTarget) -> Unit)? = null,
    val likedTarget: DatingLikeTarget? = null,
    val likesDimmed: Boolean = false,
    val onOpenPhoto: ((Int) -> Unit)? = null,
    val onMenu: (() -> Unit)? = null,
)

fun LazyListScope.datingProfileCard(
    profile: DatingProfile,
    sharedInterests: Set<String>,
    actions: DatingCardActions,
) {
    val blocks = cardBlocksOf(profile)
    blocks.forEach { block ->
        item(key = "${profile.id}:$block", contentType = block::class) {
            DatingCardBlock(profile, block, sharedInterests, actions)
        }
    }
}

@Composable
fun DatingProfileCardColumn(
    profile: DatingProfile,
    modifier: Modifier = Modifier,
    sharedInterests: Set<String> = emptySet(),
    actions: DatingCardActions = DatingCardActions(),
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DatingMetrics.BlockSpacing)) {
        cardBlocksOf(profile).forEach { block -> DatingCardBlock(profile, block, sharedInterests, actions) }
    }
}

private fun cardBlocksOf(profile: DatingProfile): List<DatingRules.CardBlock> = DatingRules.cardBlocks(
    photoCount = profile.photos.size,
    answerCount = profile.answers.size,
    hasAbout = profile.about.isNotEmpty(),
    hasFacts = profile.academic?.isEmpty == false ||
        profile.interestIds.any { org.bonchhub.community.feature.dating.domain.DatingCatalog.interest(it) != null },
)

@Composable
private fun DatingCardBlock(
    profile: DatingProfile,
    block: DatingRules.CardBlock,
    sharedInterests: Set<String>,
    actions: DatingCardActions,
) {
    when (block) {
        DatingRules.CardBlock.Hero -> Hero(profile, actions)
        DatingRules.CardBlock.Facts -> Facts(profile, sharedInterests)
        DatingRules.CardBlock.About -> About(profile.about)
        is DatingRules.CardBlock.Photo -> if (block.index in profile.photos.indices) PhotoFrame(profile, block.index, actions) {}
        is DatingRules.CardBlock.Prompt -> profile.answers.getOrNull(block.index)?.let { answer ->
            PromptBlock(answer.promptId, answer.answer, actions)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Hero(profile: DatingProfile, actions: DatingCardActions) {
    PhotoFrame(profile, index = 0, actions = actions) {
        Box(
            Modifier
                .fillMaxSize()
                .background(easedScrim(Color.Black, startFraction = 0.3f, endFraction = 1f, endAlpha = 0.8f)),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 18.dp, bottom = 18.dp, end = if (actions.onLike == null) 18.dp else 80.dp),
        ) {
            Text(
                text = nameLine(profile),
                style = MaterialTheme.typography.headlineLarge.copy(
                    shadow = Shadow(Color.Black.copy(alpha = 0.35f), blurRadius = 16f),
                ),
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (profile.isVerifiedStudent) {
                    PhotoChip(tint = Color(0xFF1E5EFF).copy(alpha = 0.55f)) {
                        DatingVerifiedBadge(tint = Color.White)
                    }
                }
                profile.modes.forEach { mode ->
                    PhotoChip { DatingModeLabel(mode, color = Color.White) }
                }
            }
        }
        actions.onMenu?.let { onMenu ->
            Surface(
                onClick = onMenu,
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.32f),
                contentColor = Color.White,
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(BonchIcons.MoreHoriz, contentDescription = stringResource(R.string.dating_more))
                }
            }
        }
    }
}

@Composable
private fun PhotoChip(tint: Color = Color.Black.copy(alpha = 0.36f), content: @Composable () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(tint)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color.White) {
            content()
        }
    }
}

@Composable
private fun PhotoFrame(
    profile: DatingProfile,
    index: Int,
    actions: DatingCardActions,
    overlay: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val photo = profile.photos.getOrNull(index)
    val openLabel = stringResource(R.string.dating_open_photo)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(DatingRules.PHOTO_ASPECT)
            .clip(DatingMetrics.CardShape)
            .then(
                if (photo != null && actions.onOpenPhoto != null) {
                    Modifier.clickable(onClickLabel = openLabel, role = Role.Image) { actions.onOpenPhoto.invoke(index) }
                } else {
                    Modifier
                },
            ),
    ) {
        DatingPhotoView(photo = photo, modifier = Modifier.fillMaxSize())
        overlay()
        if (photo != null) {
            LikeButton(
                target = DatingLikeTarget.Photo(photo.id),
                label = stringResource(R.string.dating_like_photo, index + 1, profile.photos.size),
                actions = actions,
                onPhoto = true,
                modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp),
            )
        }
    }
}

@Composable
private fun Facts(profile: DatingProfile, shared: Set<String>) {
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(DatingMetrics.CardShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(18.dp),
    ) {
        academicLine(profile.academic)?.let { line ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(BonchIcons.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Text(line, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        val interests = DatingRules.orderedInterests(profile.interestIds, shared)
        if (interests.isNotEmpty()) DatingInterestFlow(interests, shared)
    }
}

@Composable
private fun PromptBlock(promptId: String, answer: String, actions: DatingCardActions) {
    val question = stringResource(DatingCatalogText.prompt(promptId))
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(DatingMetrics.CardShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(start = 20.dp, top = 22.dp, bottom = 22.dp, end = if (actions.onLike != null) 12.dp else 20.dp),
    ) {
        Text(question, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = answer,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            LikeButton(
                target = DatingLikeTarget.Prompt(promptId),
                label = stringResource(R.string.dating_like_prompt, question),
                actions = actions,
                onPhoto = false,
            )
        }
    }
}

@Composable
private fun About(about: String) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(DatingMetrics.CardShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(20.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(stringResource(R.string.dating_about), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(about, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun LikeButton(
    target: DatingLikeTarget,
    label: String,
    actions: DatingCardActions,
    onPhoto: Boolean,
    modifier: Modifier = Modifier,
) {
    val onLike = actions.onLike ?: return
    val isLiked = actions.likedTarget == target
    val haptics = LocalHaptics.current
    val alpha by animateFloatAsState(if (actions.likesDimmed && !isLiked) 0.55f else 1f, BonchMotion.Effects, label = "heart")
    val sent = stringResource(R.string.dating_like_sent)
    Surface(
        onClick = {
            haptics.tick()
            onLike(target)
        },
        shape = CircleShape,
        color = if (onPhoto) Color.White.copy(alpha = 0.94f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
        contentColor = if (onPhoto) Color(0xFF1C1B1F) else MaterialTheme.colorScheme.primary,
        shadowElevation = if (onPhoto) 4.dp else 0.dp,
        modifier = modifier
            .size(52.dp)
            .alpha(alpha)
            .semantics {
                contentDescription = label
                if (isLiked) stateDescription = sent
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = isLiked,
                transitionSpec = { (scaleIn(initialScale = 0.4f, animationSpec = BonchMotion.Effects) + fadeIn(BonchMotion.Effects)) togetherWith fadeOut(BonchMotion.Effects) },
                label = "heart",
            ) { liked ->
                Icon(
                    imageVector = if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = null,
                    tint = when {
                        onPhoto && liked -> DatingAccentOnLight
                        liked -> MaterialTheme.colorScheme.primary
                        else -> androidx.compose.material3.LocalContentColor.current
                    },
                    modifier = Modifier.size(26.dp),
                )
            }
        }
    }
}
