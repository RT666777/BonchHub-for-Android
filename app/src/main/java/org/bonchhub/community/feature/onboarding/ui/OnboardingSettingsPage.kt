package org.bonchhub.community.feature.onboarding.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.BonchSwitchRow
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.rememberLastNonNull
import org.bonchhub.community.feature.onboarding.domain.OnboardingSettingsRows
import org.bonchhub.community.feature.onboarding.domain.showsFeedTab
import org.bonchhub.community.feature.onboarding.domain.showsPublicProfile
import org.bonchhub.community.feature.users.ui.components.ProfileInfoRow
import org.bonchhub.community.feature.users.ui.components.UniversityCard

@Composable
internal fun OnboardingSettingsForm(
    state: OnboardingSettingsState,
    onOpensProfileChanged: (Boolean) -> Unit,
    onAddsFeedTabChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = state.rows ?: return
    val haptics = LocalHaptics.current
    val saving = state.phase == OnboardingSavePhase.SAVING
    val count = listOf(rows.offersPublicProfile, rows.offersFeedTab).count { it }
    val neutral = AccentColors(
        accent = MaterialTheme.colorScheme.onSurfaceVariant,
        container = MaterialTheme.colorScheme.surfaceContainerHighest,
        onContainer = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Column(modifier.widthIn(max = PanelContentWidth)) {
        Column(verticalArrangement = Arrangement.spacedBy(BonchListDefaults.RowSpacing)) {
            var index = 0
            if (rows.offersPublicProfile) {
                val on = state.choice.opensProfile
                SettingRow(
                    shape = BonchListDefaults.rowShape(index++, count),
                    checked = on,
                    icon = if (on) BonchIcons.Language else BonchIcons.Lock,
                    accent = if (on) LocalAccentPalette.current.blue else neutral,
                    title = stringResource(R.string.onboarding_settings_public_profile),
                    onCheckedChange = {
                        if (!saving) {
                            haptics.toggle(it)
                            onOpensProfileChanged(it)
                        }
                    },
                )
            }
            if (rows.offersFeedTab) {
                val on = state.choice.addsFeedTab
                SettingRow(
                    shape = BonchListDefaults.rowShape(index, count),
                    checked = on,
                    icon = BonchIcons.Newspaper,
                    accent = if (on) LocalAccentPalette.current.orange else neutral,
                    title = stringResource(R.string.onboarding_settings_feed_tab),
                    onCheckedChange = {
                        if (!saving) {
                            haptics.toggle(it)
                            onAddsFeedTabChanged(it)
                        }
                    },
                )
            }
        }

        val failure = when (state.phase) {
            OnboardingSavePhase.FAILED_NETWORK -> R.string.onboarding_settings_failed_network
            OnboardingSavePhase.FAILED_UNKNOWN -> R.string.onboarding_settings_failed_unknown
            else -> null
        }
        AnimatedVisibility(visible = failure != null) {
            val message = rememberLastNonNull(failure)
            Text(
                text = message?.let { stringResource(it) }.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                maxLines = 2,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
        }
    }
}

@Composable
private fun SettingRow(
    shape: Shape,
    checked: Boolean,
    icon: ImageVector,
    accent: AccentColors,
    title: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    BonchSwitchRow(shape = shape, checked = checked, onCheckedChange = onCheckedChange) {
        AnimatedContent(
            targetState = icon to accent,
            transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
            label = "setting-icon",
        ) { (glyph, colors) ->
            BonchRowIcon(icon = glyph, container = colors.container, tint = colors.onContainer)
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun OnboardingSettingsPreview(
    state: OnboardingSettingsState,
    tabs: List<OnboardingTab>,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val rows = state.rows ?: OnboardingSettingsRows(offersPublicProfile = false, offersFeedTab = false)
    val choice = state.choice
    val isPublic = showsPublicProfile(rows, choice, state.profilePublicNow)
    val hasFeed = showsFeedTab(rows, choice, state.feedTabEnabledNow)

    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
        Box(
            modifier
                .designedAt(PhoneMetrics.SCREEN_WIDTH.dp, PhoneMetrics.SCREEN_HEIGHT.dp)
                .background(MaterialTheme.colorScheme.surface)
                .clearAndSetSemantics {},
        ) {
            PreviewStatusBar(Modifier.align(Alignment.TopStart))

            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = PreviewBarHeight + 20.dp),
            ) {
                state.profile?.let { profile ->
                    UniversityCard(
                        name = profile.name.ifBlank { stringResource(R.string.profile_no_name) },
                        role = profile.role ?: stringResource(R.string.card_role_student),
                        group = profile.group,
                        cardNumber = profile.cardNumber,
                        avatarUrl = profile.avatarUrl,
                        emoji = profile.emoji,
                        badges = profile.badges,
                        onEmojiClick = {},
                        onBadgeClick = {},
                        onPhotoClick = null,
                        photoClickLabel = "",
                    )
                }
                Spacer(Modifier.height(16.dp))
                VisibilityRow(isPublic = isPublic, username = state.profile?.username)
                Spacer(Modifier.height(20.dp))
                BonchSectionHeader(text = stringResource(R.string.profile_section_settings))
                PreviewSettingsRows()
            }

            PreviewNavigationBar(
                tabs = tabs,
                hasFeed = hasFeed,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun VisibilityRow(isPublic: Boolean, username: String?) {
    val palette = LocalAccentPalette.current
    val neutral = AccentColors(
        accent = MaterialTheme.colorScheme.onSurfaceVariant,
        container = MaterialTheme.colorScheme.surfaceContainerHighest,
        onContainer = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    AnimatedContent(
        targetState = isPublic,
        transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
        label = "preview-visibility",
    ) { public ->
        if (public) {
            ProfileInfoRow(
                label = stringResource(R.string.privacy_public),
                icon = BonchIcons.Language,
                accent = palette.blue,
                shape = BonchListDefaults.RowShape,
                onClick = null,
            ) {
                Text(
                    text = username?.let { "@$it" } ?: stringResource(R.string.onboarding_preview_public_found),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (username != null) palette.blue.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        } else {
            ProfileInfoRow(
                label = stringResource(R.string.onboarding_preview_private_title),
                icon = BonchIcons.Lock,
                accent = neutral,
                shape = BonchListDefaults.RowShape,
                onClick = null,
            ) {
                Text(
                    text = stringResource(R.string.onboarding_preview_private_value),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PreviewSettingsRows() {
    val palette = LocalAccentPalette.current
    val rows = listOf(
        Triple(Icons.Default.Notifications, palette.red, R.string.profile_notifications to R.string.profile_notifications_subtitle),
        Triple(Icons.Default.Lock, palette.green, R.string.profile_privacy to R.string.profile_privacy_subtitle),
        Triple(Icons.Default.Settings, palette.teal, R.string.profile_app to R.string.profile_app_subtitle),
    )
    Column(verticalArrangement = Arrangement.spacedBy(BonchListDefaults.RowSpacing)) {
        rows.forEachIndexed { index, (icon, accent, text) ->
            BonchListRow(shape = BonchListDefaults.rowShape(index, rows.size)) {
                BonchRowIcon(icon = icon, container = accent.container, tint = accent.onContainer)
                Spacer(Modifier.width(14.dp))
                BonchRowText(
                    title = stringResource(text.first),
                    subtitle = stringResource(text.second),
                    titleMaxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PreviewNavigationBar(tabs: List<OnboardingTab>, hasFeed: Boolean, modifier: Modifier = Modifier) {
    val feedShare by animateFloatAsState(if (hasFeed) 1f else 0f, BonchMotion.SlideScroll, label = "feed-tab")
    Row(
        modifier
            .fillMaxWidth()
            .height(PreviewBarHeight)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(top = 12.dp, bottom = PreviewGestureInset),
    ) {
        tabs.forEach { tab ->
            val share = if (tab.isFeed) feedShare else 1f
            if (share <= 0f) return@forEach
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(share.coerceAtLeast(MinWeight))
                    .graphicsLayer {
                        alpha = share.coerceIn(0f, 1f)
                        val scale = 0.4f + 0.6f * share.coerceIn(0f, 1f)
                        scaleX = scale
                        scaleY = scale
                    },
            ) {
                val selected = tab.isProfile
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = 56.dp, height = 32.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
                ) {
                    Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.icon,
                        contentDescription = null,
                        tint = if (selected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun PreviewStatusBar(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .padding(horizontal = 24.dp),
    ) {
        Text(text = PreviewClock, style = MaterialTheme.typography.labelLarge, color = color)
        Spacer(Modifier.weight(1f))
        Canvas(Modifier.size(width = 40.dp, height = 14.dp)) {
            val signal = Path().apply {
                moveTo(0f, size.height)
                lineTo(size.height, size.height)
                lineTo(size.height, 0f)
                close()
            }
            drawPath(signal, color)
            val batteryLeft = size.height + 8.dp.toPx()
            drawRoundRect(
                color = color,
                topLeft = Offset(batteryLeft, size.height * 0.1f),
                size = Size(size.width - batteryLeft, size.height * 0.8f),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )
        }
    }
}

private fun Modifier.designedAt(width: Dp, height: Dp): Modifier = layout { measurable, constraints ->
    val designWidth = width.roundToPx()
    val designHeight = height.roundToPx()
    val placeable = measurable.measure(Constraints.fixed(designWidth, designHeight))
    val scale = constraints.maxWidth / designWidth.toFloat()
    layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.placeWithLayer(0, 0) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

private val PreviewGestureInset = 24.dp
private val PreviewBarHeight = 80.dp + PreviewGestureInset

private const val PreviewClock = "12:00"

private const val MinWeight = 0.0001f

internal val PanelContentWidth = 440.dp
