package org.bonchhub.community.feature.users.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.StatusEmojiIcon
import org.bonchhub.community.core.designsystem.component.initialsOf
import org.bonchhub.community.core.media.StatusEmoji
import org.bonchhub.community.core.media.UserBadge
import org.bonchhub.community.feature.cardmetal.domain.CardTilt
import org.bonchhub.community.feature.cardmetal.ui.CardFinishClass
import org.bonchhub.community.feature.cardmetal.ui.CardFinishPass
import org.bonchhub.community.feature.cardmetal.ui.CardFinishZones
import org.bonchhub.community.feature.cardmetal.ui.CardSticker
import org.bonchhub.community.feature.cardmetal.ui.MetalCardMode
import org.bonchhub.community.feature.cardmetal.ui.MetalCard
import org.bonchhub.community.feature.feed.ui.countText
import org.bonchhub.community.feature.presence.domain.PresenceLabel
import org.bonchhub.community.feature.social.domain.FriendsBandLabel
import org.bonchhub.community.feature.social.domain.friendsBandLabel
import com.google.zxing.oned.Code128Writer

@Composable
fun UniversityCard(
    name: String,
    role: String,
    group: String?,
    cardNumber: String?,
    avatarUrl: String?,
    emoji: StatusEmoji?,
    badges: List<UserBadge>,
    onEmojiClick: () -> Unit,
    onBadgeClick: (UserBadge) -> Unit,
    onPhotoClick: (() -> Unit)?,
    photoClickLabel: String,
    modifier: Modifier = Modifier,
    isPhotoBusy: Boolean = false,
    presence: PresenceLabel? = null,
    presenceText: String? = null,
    friendsBand: CardFriendsBand? = null,
    metal: Boolean = false,
    stickers: List<CardSticker> = emptyList(),
    metalMode: MetalCardMode = MetalCardMode.Profile,
    onStickersShown: ((List<CardSticker>) -> Unit)? = null,
) {
    val colors = rememberCardColors()
    val face: @Composable (Modifier) -> Unit = { faceModifier ->
        CardFace(
            name = name,
            role = role,
            group = group,
            cardNumber = cardNumber,
            avatarUrl = avatarUrl,
            emoji = emoji,
            badges = badges,
            onEmojiClick = onEmojiClick,
            onBadgeClick = onBadgeClick,
            onPhotoClick = onPhotoClick,
            photoClickLabel = photoClickLabel,
            isPhotoBusy = isPhotoBusy,
            presence = presence,
            presenceText = presenceText,
            friendsBand = friendsBand,
            colors = colors,
            modifier = faceModifier,
        )
    }

    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val place = Modifier
            .widthIn(max = MaxWidth)
            .fillMaxWidth()
            .aspectRatio(AspectRatio)
        if (metal) {
            val seed = remember(cardNumber) { CardTilt.seed(cardNumber) }
            MetalCard(
                seed = seed,
                dark = colors.dark,
                zones = ::universityCardZones,
                modifier = place,
                stickers = stickers,
                mode = metalMode,
                onStickersShown = onStickersShown,
            ) { pass ->
                CompositionLocalProvider(LocalFinishPass provides pass) {
                    face(Modifier.fillMaxSize())
                }
            }
        } else {
            face(place)
        }
    }
}

@Composable
private fun CardFace(
    name: String,
    role: String,
    group: String?,
    cardNumber: String?,
    avatarUrl: String?,
    emoji: StatusEmoji?,
    badges: List<UserBadge>,
    onEmojiClick: () -> Unit,
    onBadgeClick: (UserBadge) -> Unit,
    onPhotoClick: (() -> Unit)?,
    photoClickLabel: String,
    isPhotoBusy: Boolean,
    presence: PresenceLabel?,
    presenceText: String?,
    friendsBand: CardFriendsBand?,
    colors: CardColors,
    modifier: Modifier,
) {
    val isMask = LocalFinishPass.current != CardFinishPass.Face
    BoxWithConstraints(
        modifier = if (isMask) {
            modifier
        } else {
            modifier
                .clip(CardShape)
                .background(colors.surface)
                .border(0.5.dp, colors.border, CardShape)
        },
    ) {
        val metrics = CardMetrics(scale = (maxWidth / ReferenceWidth).coerceAtMost(1f))

        Column(Modifier.fillMaxSize()) {
            HeaderBand(metrics, colors)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = metrics.dp(14), vertical = metrics.dp(11)),
                horizontalArrangement = Arrangement.spacedBy(metrics.dp(14)),
            ) {
                CardPhoto(
                    name = name,
                    avatarUrl = avatarUrl,
                    isBusy = isPhotoBusy,
                    onClick = onPhotoClick,
                    clickLabel = photoClickLabel,
                    metrics = metrics,
                    colors = colors,
                )
                CardDetails(
                    name = name,
                    role = role,
                    group = group,
                    cardNumber = cardNumber,
                    emoji = emoji,
                    badges = badges,
                    onEmojiClick = onEmojiClick,
                    onBadgeClick = onBadgeClick,
                    presence = presence,
                    presenceText = presenceText,
                    metrics = metrics,
                    colors = colors,
                    modifier = Modifier.weight(1f),
                )
            }
            FooterBand(role, friendsBand, metrics, colors)
        }
    }
}

private val LocalFinishPass = staticCompositionLocalOf { CardFinishPass.Face }

@Composable
@ReadOnlyComposable
private fun ink(color: Color, finishClass: CardFinishClass): Color =
    if (LocalFinishPass.current == CardFinishPass.Classes) {
        Color(finishClass.red, finishClass.green, finishClass.blue)
    } else {
        color
    }

@Composable
@ReadOnlyComposable
private fun ground(color: Color): Color =
    if (LocalFinishPass.current == CardFinishPass.Face) color else Color.Transparent

internal fun universityCardZones(width: Dp, height: Dp): CardFinishZones {
    val scale = (width / ReferenceWidth).coerceAtMost(1f)
    val photoHeight = minOf(120f * scale, height.value - (52f + 36f + 22f) * scale)
    return CardFinishZones(
        headerBottom = 52f * scale,
        footerTop = height.value - 36f * scale,
        photoX = 14f * scale,
        photoY = (52f + 11f) * scale,
        photoWidth = photoHeight * PhotoAspectRatio,
        photoHeight = photoHeight,
        photoCorner = 11f * scale,
        corner = CardCornerRadius.value,
    )
}

@Composable
private fun HeaderBand(metrics: CardMetrics, colors: CardColors) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(metrics.dp(52))
            .background(ground(SutOrange))
            .padding(horizontal = metrics.dp(14)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(metrics.dp(12)),
    ) {
        SutWordmark(onOrange = true, size = metrics.dp(21), metrics = metrics, colors = colors)
        Box(
            Modifier
                .width(1.dp)
                .height(metrics.dp(34))
                .background(ink(Color.White.copy(alpha = 0.45f), CardFinishClass.Divider)),
        )
        BasicText(
            text = stringResource(R.string.card_university_name).uppercase(),
            style = TextStyle(
                color = ink(BandInk, CardFinishClass.Text),
                fontWeight = FontWeight.Bold,
                lineHeight = metrics.sp(10),
            ),
            maxLines = 3,
            autoSize = TextAutoSize.StepBased(
                minFontSize = metrics.sp(5.6f),
                maxFontSize = metrics.sp(8),
                stepSize = metrics.sp(0.4f),
            ),
            modifier = Modifier.weight(1f),
        )
    }
}

@Immutable
data class CardFriendsBand(
    val friends: Int,
    val followers: Int,
    val unseenRequests: Int = 0,
    val isOwn: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
private fun FooterBand(role: String, friendsBand: CardFriendsBand?, metrics: CardMetrics, colors: CardColors) {
    val label = friendsBand?.let { friendsBandLabel(it.friends, it.followers, it.isOwn) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(metrics.dp(36))
            .background(ground(SutOrange))
            .padding(start = metrics.dp(14), end = if (label == null) metrics.dp(14) else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = role.uppercase(),
            style = TextStyle(
                color = ink(colors.ink, CardFinishClass.Emblem),
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Black,
            ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(
                minFontSize = metrics.sp(12),
                maxFontSize = metrics.sp(15),
                stepSize = metrics.sp(0.5f),
            ),
            modifier = Modifier.weight(1f),
        )
        if (friendsBand != null && label != null) {
            FriendsBandButton(friendsBand, label, metrics, colors)
        }
    }
}

@Composable
private fun FriendsBandButton(band: CardFriendsBand, label: FriendsBandLabel, metrics: CardMetrics, colors: CardColors) {
    val isMask = LocalFinishPass.current != CardFinishPass.Face
    val number = SpanStyle(fontWeight = FontWeight.Black, fontSize = metrics.sp(14))
    val text: AnnotatedString
    val spoken: String
    when (label) {
        FriendsBandLabel.FindFriends -> {
            spoken = stringResource(R.string.card_find_friends)
            text = AnnotatedString(spoken)
        }
        is FriendsBandLabel.Followers -> {
            val count = countText(label.count)
            spoken = pluralStringResource(R.plurals.profile_followers, label.count, count)
            text = buildAnnotatedString {
                append(spoken)
                if (spoken.startsWith(count)) addStyle(number, 0, count.length)
            }
        }
        is FriendsBandLabel.Friends -> {
            val friends = countText(label.friends)
            val followers = countText(label.followers)
            val word = pluralStringResource(R.plurals.card_friends_word, label.friends)
            text = buildAnnotatedString {
                withStyle(number) { append(friends) }
                append(" $word · ")
                withStyle(number) { append(followers) }
            }
            spoken = stringResource(
                R.string.card_friends_description,
                pluralStringResource(R.plurals.card_friends_spoken, label.friends, friends),
                pluralStringResource(R.plurals.profile_followers, label.followers, followers),
            )
        }
    }
    val unseen = stringResource(R.string.card_friends_unseen)
    val open = stringResource(R.string.card_friends_open)

    Row(
        modifier = Modifier
            .fillMaxHeight()
            .then(
                if (isMask) {
                    Modifier
                } else {
                    Modifier
                        .clickable(role = Role.Button, onClickLabel = open, onClick = band.onClick)
                        .clearAndSetSemantics {
                            contentDescription = if (band.unseenRequests > 0) "$spoken. $unseen" else spoken
                        }
                },
            )
            .padding(start = metrics.dp(12), end = metrics.dp(14)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = ink(colors.ink, CardFinishClass.Text),
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Medium,
                fontSize = metrics.sp(13),
            ),
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
        if (band.unseenRequests > 0) {
            Box(
                modifier = Modifier
                    .padding(start = metrics.dp(6))
                    .defaultMinSize(minWidth = metrics.dp(18), minHeight = metrics.dp(18))
                    .then(if (isMask) Modifier.alpha(0f) else Modifier.background(BadgeRed, CircleShape))
                    .padding(horizontal = metrics.dp(5)),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = countText(band.unseenRequests),
                    style = TextStyle(color = Color.White, fontWeight = FontWeight.Bold, fontSize = metrics.sp(11)),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CardPhoto(
    name: String,
    avatarUrl: String?,
    isBusy: Boolean,
    onClick: (() -> Unit)?,
    clickLabel: String,
    metrics: CardMetrics,
    colors: CardColors,
) {
    val shape = RoundedCornerShape(metrics.dp(11))
    val place = Modifier
        .heightIn(max = metrics.dp(120))
        .fillMaxHeight()
        .aspectRatio(PhotoAspectRatio)
    if (LocalFinishPass.current != CardFinishPass.Face) {
        Spacer(place)
        return
    }
    Box(
        modifier = place
            .clip(shape)
            .background(colors.photoPlaceholder)
            .border(0.5.dp, Color.Black.copy(alpha = 0.08f), shape)
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    Modifier.clickable(
                        enabled = !isBusy,
                        onClickLabel = clickLabel,
                        role = Role.Button,
                        onClick = onClick,
                    )
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initialsOf(name),
            color = SutOrange,
            fontSize = metrics.sp(36),
            fontWeight = FontWeight.Bold,
        )
        if (avatarUrl != null) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
        if (isBusy) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(metrics.dp(28)),
                )
            }
        }
    }
}

@Composable
private fun CardDetails(
    name: String,
    role: String,
    group: String?,
    cardNumber: String?,
    emoji: StatusEmoji?,
    badges: List<UserBadge>,
    onEmojiClick: () -> Unit,
    onBadgeClick: (UserBadge) -> Unit,
    presence: PresenceLabel?,
    presenceText: String?,
    metrics: CardMetrics,
    colors: CardColors,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(metrics.dp(2))) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(metrics.dp(6)),
        ) {
            BasicText(
                text = name,
                style = TextStyle(
                    color = ink(colors.ink, CardFinishClass.Text),
                    fontWeight = FontWeight.Bold,
                    lineHeight = metrics.sp(22),
                ),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = metrics.sp(12.6f),
                    maxFontSize = metrics.sp(18),
                    stepSize = metrics.sp(0.5f),
                ),
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            val isMask = LocalFinishPass.current != CardFinishPass.Face
            if (emoji != null && isMask) {
                StatusEmojiIcon(emoji = emoji, size = metrics.dp(20), modifier = Modifier.alpha(0f))
            } else if (emoji != null) {
                val spoken = stringResource(R.string.card_status_badge)
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onEmojiClick)
                        .semantics { contentDescription = spoken },
                ) {
                    StatusEmojiIcon(emoji = emoji, size = metrics.dp(20))
                }
            }
            if (isMask) {
                badges.forEach { badge ->
                    StatusEmojiIcon(emoji = badge.emoji, size = metrics.dp(20), modifier = Modifier.alpha(0f))
                }
            } else badges.forEach { badge ->
                val spoken = stringResource(R.string.badge_content_description, badge.title)
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { onBadgeClick(badge) }
                        .semantics { contentDescription = spoken },
                ) {
                    StatusEmojiIcon(emoji = badge.emoji, size = metrics.dp(20))
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = role,
                color = ink(colors.ink.copy(alpha = 0.85f), CardFinishClass.Text),
                fontSize = metrics.sp(14),
                lineHeight = metrics.sp(17),
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (presence != null && presenceText != null) {
                Spacer(Modifier.width(metrics.dp(8)))
                PresenceText(
                    text = presenceText,
                    online = presence == PresenceLabel.Online,
                    metrics = metrics,
                    colors = colors,
                    modifier = if (LocalFinishPass.current == CardFinishPass.Face) Modifier else Modifier.alpha(0f),
                )
            }
        }

        if (!group.isNullOrBlank()) {
            Text(
                text = group,
                color = ink(colors.secondaryInk, CardFinishClass.Text),
                fontSize = metrics.sp(12),
                lineHeight = metrics.sp(15),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.weight(1f).heightIn(min = metrics.dp(4)))

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            SutWordmark(onOrange = false, size = metrics.dp(12), metrics = metrics, colors = colors)
        }
        Code128Barcode(
            value = cardNumber ?: name,
            color = ink(colors.ink, CardFinishClass.Barcode),
            modifier = Modifier
                .fillMaxWidth()
                .height(metrics.dp(30)),
        )
    }
}

@Composable
private fun PresenceText(
    text: String,
    online: Boolean,
    metrics: CardMetrics,
    colors: CardColors,
    modifier: Modifier = Modifier,
) {
    val color = if (online) PresenceGreen else colors.secondaryInk
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(metrics.dp(7))
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(metrics.dp(5)))
        Text(
            text = text,
            color = color,
            fontSize = metrics.sp(12),
            lineHeight = metrics.sp(15),
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SutWordmark(onOrange: Boolean, size: Dp, metrics: CardMetrics, colors: CardColors) {
    val spbColor = ink(if (onOrange) BandInk else colors.ink, CardFinishClass.Emblem)
    val gutColor = ink(if (onOrange) Color.White else SutOrange, CardFinishClass.Emblem)
    val fontSize = with(LocalDensity.current) { size.toSp() }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(size * 0.12f),
        modifier = Modifier.clearAndSetSemantics { },
    ) {
        Text(
            text = stringResource(R.string.card_wordmark_spb),
            color = spbColor,
            fontSize = fontSize,
            lineHeight = fontSize * 1.15f,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Text(
            text = stringResource(R.string.card_wordmark_gut),
            color = gutColor,
            fontSize = fontSize,
            lineHeight = fontSize * 1.15f,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Black,
            maxLines = 1,
        )
        SutWaves(
            color = gutColor,
            modifier = Modifier
                .padding(start = size * 0.05f)
                .size(width = size * 0.92f, height = size * 1.18f),
        )
    }
}

@Composable
private fun SutWaves(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val h = size.height
        val centerY = h / 2
        val step = 0.15f * h
        val leftPadding = 0.04f * h
        WaveHeights.forEachIndexed { index, fraction ->
            val waveHeight = h * fraction
            val tipX = leftPadding + index * step
            val top = centerY - waveHeight / 2
            val bottom = centerY + waveHeight / 2
            val path = Path().apply {
                moveTo(tipX, top)
                quadraticTo(tipX + 0.46f * waveHeight, centerY, tipX, bottom)
                quadraticTo(tipX + 0.27f * waveHeight, centerY, tipX, top)
                close()
            }
            drawPath(path, color)
        }
    }
}

@Composable
private fun Code128Barcode(value: String, color: Color, modifier: Modifier = Modifier) {
    val modules = remember(value) { code128Modules(value) }
    Canvas(modifier.clearAndSetSemantics { }) {
        if (modules == null || modules.isEmpty()) return@Canvas
        val moduleWidth = size.width / modules.size
        var start = -1
        for (index in 0..modules.size) {
            val dark = index < modules.size && modules[index]
            if (dark && start < 0) start = index
            if (!dark && start >= 0) {
                drawRect(
                    color = color,
                    topLeft = Offset(start * moduleWidth, 0f),
                    size = Size((index - start) * moduleWidth, size.height),
                )
                start = -1
            }
        }
    }
}

internal fun code128Modules(value: String): BooleanArray? {
    val symbol = runCatching { Code128Writer().encode(value.ifEmpty { " " }) }.getOrNull() ?: return null
    return BooleanArray(symbol.size + 2) { index -> index in 1..symbol.size && symbol[index - 1] }
}

@Immutable
private class CardMetrics(val scale: Float) {
    fun dp(value: Int): Dp = (value * scale).dp

    @Composable
    fun sp(value: Number): TextUnit = with(LocalDensity.current) { (value.toFloat() * scale).dp.toSp() }
}

@Immutable
private class CardColors(
    val dark: Boolean,
    val surface: Color,
    val ink: Color,
    val secondaryInk: Color,
    val photoPlaceholder: Color,
    val border: Color,
)

@Composable
private fun rememberCardColors(): CardColors {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return remember(dark) {
        if (dark) {
            CardColors(
                dark = true,
                surface = Color(0xFF262629),
                ink = Color(0xFFF5F5F5),
                secondaryInk = Color(0xFF9E9E9E),
                photoPlaceholder = Color(0xFF3D3D3D),
                border = Color.White.copy(alpha = 0.10f),
            )
        } else {
            CardColors(
                dark = false,
                surface = Color.White,
                ink = BandInk,
                secondaryInk = Color(0xFF737378),
                photoPlaceholder = Color(0xFFF2F2F5),
                border = Color.Black.copy(alpha = 0.06f),
            )
        }
    }
}

private val SutOrange = Color(0xFFEF8733)

private val BandInk = Color(0xFF1C1C1F)

private val BadgeRed = Color(0xFFE5342B)

private val PresenceGreen = Color(0xFF4DCC5E)

private val CardCornerRadius = 18.dp

private val CardShape = RoundedCornerShape(CardCornerRadius)

private const val AspectRatio = 1.65f

private val MaxWidth = 420.dp

private val ReferenceWidth = 380.dp

val UniversityCardCorner: Dp get() = CardCornerRadius
val UniversityCardMaxWidth: Dp get() = MaxWidth
const val UniversityCardAspectRatio: Float = AspectRatio

private const val PhotoAspectRatio = 100f / 120f

private val WaveHeights = floatArrayOf(0.56f, 0.78f, 1.0f)
