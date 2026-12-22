package org.bonchhub.community.feature.dating.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.layout.SubcomposeLayout
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.easedScrim
import org.bonchhub.community.feature.dating.domain.DatingCatalog
import org.bonchhub.community.feature.dating.domain.DatingLikeTarget
import org.bonchhub.community.feature.dating.domain.DatingMode
import org.bonchhub.community.feature.dating.domain.DatingProfile
import org.bonchhub.community.feature.dating.domain.DatingRules

object DatingMetrics {
    val CardShape = RoundedCornerShape(24.dp)

    val InnerShape = RoundedCornerShape(16.dp)

    val ThumbShape = RoundedCornerShape(12.dp)
    val BlockSpacing = 12.dp

    val PageMargin = 16.dp

    val BarFade = 48.dp

    val ControlHeight = 56.dp
}

val DatingAccentOnLight = Color(0xFFB4007F)

@Composable
fun datingVerifiedTint(): Color = LocalAccentPalette.current.blue.accent

@Composable
fun DatingBottomBar(
    modifier: Modifier = Modifier,
    imeAware: Boolean = false,
    light: Boolean = false,
    content: @Composable () -> Unit,
) {
    val surface = MaterialTheme.colorScheme.surface
    val scrim = if (light) {
        easedScrim(surface, startFraction = 0f, endFraction = 0.85f, endAlpha = 0.86f)
    } else {
        easedScrim(surface, startFraction = 0f, endFraction = 0.55f, endAlpha = 1f)
    }
    Box(
        modifier
            .fillMaxWidth()
            .background(scrim)
            .navigationBarsPadding()
            .then(if (imeAware) Modifier.imePadding() else Modifier)
            .padding(start = 20.dp, end = 20.dp, top = DatingMetrics.BarFade, bottom = 12.dp),
    ) { content() }
}

@Composable
fun DatingBottomBarLayout(
    bar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) {
    SubcomposeLayout(modifier.fillMaxSize()) { constraints ->
        val loose = constraints.copy(minWidth = constraints.maxWidth, minHeight = 0)
        val barPlaceables = subcompose("bar", bar).map { it.measure(loose) }
        val barHeight = barPlaceables.maxOfOrNull { it.height } ?: 0
        val padding = PaddingValues(bottom = barHeight.toDp())
        val contentPlaceables = subcompose("content") { content(padding) }.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            contentPlaceables.forEach { it.place(0, 0) }
            barPlaceables.forEach { it.place(0, constraints.maxHeight - barHeight) }
        }
    }
}

@Composable
fun DatingMessage(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    scrollable: Boolean = false,
    action: @Composable (() -> Unit)? = null,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val pageHeight = maxHeight
        Box(
            Modifier
                .fillMaxSize()
                .then(if (scrollable) Modifier.collapsingAppBarScroll().verticalScroll(rememberScrollState()) else Modifier),
        ) {
            Box(Modifier.fillMaxWidth().heightIn(min = pageHeight), contentAlignment = Alignment.Center) {
                MessageState(
                    icon = icon,
                    title = title,
                    body = body,
                    action = action,
                    modifier = Modifier.padding(vertical = 32.dp),
                )
            }
        }
    }
}

@Composable
fun DatingTheme(content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val isDark = base.surface.luminance() < 0.5f
    val scheme = remember(base, isDark) {
        if (isDark) {
            base.copy(
                primary = Color(0xFFFFAFD6),
                onPrimary = Color(0xFF620043),
                primaryContainer = Color(0xFF8A0060),
                onPrimaryContainer = Color(0xFFFFD8E8),
                surfaceTint = Color(0xFFFFAFD6),
            )
        } else {
            base.copy(
                primary = Color(0xFFB4007F),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFFFD8E8),
                onPrimaryContainer = Color(0xFF3C0028),
                surfaceTint = Color(0xFFB4007F),
            )
        }
    }
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes, content = content)
}

@Composable
fun DatingInterestChip(id: String, modifier: Modifier = Modifier, isShared: Boolean = false) {
    val interest = DatingCatalog.interest(id) ?: return
    val title = stringResource(DatingCatalogText.interest(id))
    val description = if (isShared) stringResource(R.string.dating_shared_interest, title) else title
    Text(
        text = "${interest.emoji} $title",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (isShared) FontWeight.SemiBold else FontWeight.Normal,
        color = if (isShared) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (isShared) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .clearAndSetSemantics { contentDescription = description },
    )
}

@Composable
fun DatingVerifiedBadge(modifier: Modifier = Modifier, compact: Boolean = false, tint: Color = Color.Unspecified) {
    val description = stringResource(R.string.dating_verified_description)
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(BonchIcons.Verified, contentDescription = null, tint = if (tint == Color.Unspecified) LocalContentColor.current else tint, modifier = Modifier.size(16.dp))
        if (!compact) {
            Text(stringResource(R.string.dating_verified), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun DatingModeLabel(mode: DatingMode, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(20.dp), contentAlignment = Alignment.CenterStart) {
            Icon(mode.icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        }
        Text(stringResource(mode.titleRes), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
fun DatingCommentBubble(text: String, modifier: Modifier = Modifier, isOwn: Boolean = false) {
    val description = if (isOwn) stringResource(R.string.dating_your_comment, text) else stringResource(R.string.dating_comment, text)
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (isOwn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .clip(
                RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = if (isOwn) 18.dp else 6.dp,
                    bottomEnd = if (isOwn) 6.dp else 18.dp,
                ),
            )
            .background(if (isOwn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics { contentDescription = description },
    )
}

@Composable
fun DatingTargetPreview(profile: DatingProfile, target: DatingLikeTarget, large: Boolean, modifier: Modifier = Modifier) {
    when (target) {
        is DatingLikeTarget.Photo -> {
            val photo = profile.photos.firstOrNull { it.id == target.id } ?: profile.mainPhoto
            Box(modifier = if (large) modifier.fillMaxWidth() else modifier, contentAlignment = Alignment.Center) {
                DatingPhotoView(
                    photo = photo,
                    modifier = Modifier
                        .width(if (large) 116.dp else 52.dp)
                        .aspectRatio(DatingRules.PHOTO_ASPECT)
                        .clip(if (large) DatingMetrics.InnerShape else RoundedCornerShape(10.dp)),
                )
            }
        }
        is DatingLikeTarget.Prompt -> {
            val answer = profile.answers.firstOrNull { it.promptId == target.id }
            Column(
                verticalArrangement = Arrangement.spacedBy(if (large) 8.dp else 4.dp),
                modifier = modifier
                    .fillMaxWidth()
                    .clip(if (large) DatingMetrics.InnerShape else DatingMetrics.ThumbShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(if (large) 18.dp else 12.dp),
            ) {
                Text(
                    text = stringResource(DatingCatalogText.prompt(target.id)),
                    style = if (large) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = answer?.answer ?: stringResource(R.string.dating_answer_changed),
                    style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                    fontWeight = if (large) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = if (large) 4 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun DatingLikeContext(
    caption: String,
    profile: DatingProfile?,
    target: DatingLikeTarget,
    comment: String?,
    modifier: Modifier = Modifier,
    isOwnComment: Boolean = false,
    hidesPhoto: Boolean = false,
) {
    val captionText: @Composable () -> Unit = {
        Text(caption, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (target is DatingLikeTarget.Photo) {
        Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (profile != null && !hidesPhoto) DatingTargetPreview(profile, target, large = false)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                captionText()
                comment?.let { DatingCommentBubble(it, isOwn = isOwnComment) }
            }
        }
    } else {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            captionText()
            if (profile != null) DatingTargetPreview(profile, target, large = false)
            comment?.let { DatingCommentBubble(it, isOwn = isOwnComment) }
        }
    }
}

@Composable
fun DatingNotice(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(DatingMetrics.InnerShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(14.dp)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DatingInterestFlow(ids: List<String>, shared: Set<String>, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ids.forEach { DatingInterestChip(it, isShared = it in shared) }
    }
}

@Composable
fun DatingFieldTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = modifier)
}
