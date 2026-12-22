package org.bonchhub.community.feature.awards.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.BonchSheetHandle
import org.bonchhub.community.core.designsystem.component.rememberBonchSheetHandle
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.formatFullDate
import org.bonchhub.community.feature.awards.domain.AwardFact
import org.bonchhub.community.feature.awards.domain.AwardReason
import org.bonchhub.community.feature.awards.domain.AwardTier
import org.bonchhub.community.feature.awards.domain.AwardsAudience
import org.bonchhub.community.feature.awards.domain.UserAward
import org.bonchhub.community.feature.awards.domain.awardFacts
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.time.Instant

@Composable
fun AwardDetailSheet(
    request: AwardDetailRequest,
    awards: List<UserAward>,
    audience: AwardsAudience,
    pinLimit: Int,
    canPin: Boolean,
    snackbar: SnackbarHostState,
    onPageSettled: (Int) -> Unit,
    onSetPinned: (Int, Boolean) -> Unit,
    onSetHidden: (Int, Boolean) -> Unit,
    onDismiss: () -> Unit,
    handle: BonchSheetHandle = rememberBonchSheetHandle(),
    onEditCard: ((Int) -> Unit)? = null,
) {
    val pages = remember(request.order) {
        mutableStateMapOf<Int, UserAward>().apply {
            awards.filter { it.id in request.order }.forEach { put(it.id, it) }
        }
    }
    LaunchedEffect(awards) {
        awards.forEach { award -> if (award.id in request.order) pages[award.id] = award }
    }
    val ordered = request.order.mapNotNull { pages[it] }
    if (ordered.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val copies = remember(ordered) { ordered.groupingBy { it.award.id }.eachCount() }

    val pagerState = rememberPagerState(
        initialPage = ordered.indexOfFirst { it.id == request.selected }.coerceAtLeast(0),
    ) { ordered.size }
    val haptics = LocalHaptics.current

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.distinctUntilChanged().drop(1).collect { haptics.tick() }
    }
    LaunchedEffect(pagerState, ordered) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            ordered.getOrNull(page)?.let { onPageSettled(it.id) }
        }
    }

    BonchModalSheet(onDismissRequest = onDismiss, handle = handle, handleOverContent = true) {
        Box {
            Column {
                TallestPagePager(
                    pagerState = pagerState,
                    pageCount = ordered.size,
                    pageKey = { ordered[it].id },
                    modifier = Modifier.weight(1f, fill = false),
                ) { index, measuring ->
                    val award = ordered[index]
                    AwardDetailPage(
                        award = award,
                        copyCount = copies[award.award.id] ?: 1,
                        audience = audience,
                        pinLimit = pinLimit,
                        canPin = canPin,
                        active = !measuring && pagerState.settledPage == index,
                        measuring = measuring,
                        onSetPinned = { onSetPinned(award.id, it) },
                        onSetHidden = { onSetHidden(award.id, it) },
                        onEditCard = onEditCard?.let { edit -> { edit(award.id) } },
                    )
                }
                if (ordered.size > 1) {
                    PageDots(pagerState = pagerState, pageCount = ordered.size)
                } else {
                    Spacer(Modifier.height(12.dp))
                }
            }
            SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun TallestPagePager(
    pagerState: PagerState,
    pageCount: Int,
    pageKey: (Int) -> Any,
    modifier: Modifier = Modifier,
    page: @Composable (index: Int, measuring: Boolean) -> Unit,
) {
    SubcomposeLayout(modifier) { constraints ->
        val width = constraints.maxWidth
        val unbounded = Constraints(minWidth = width, maxWidth = width)
        val tallest = (0 until pageCount).maxOfOrNull { index ->
            subcompose("measure-${pageKey(index)}") { page(index, true) }
                .maxOfOrNull { it.measure(unbounded).height } ?: 0
        } ?: 0
        val height = tallest.coerceAtMost(constraints.maxHeight)
        val pager = subcompose("pager") {
            HorizontalPager(
                state = pagerState,
                key = pageKey,
                verticalAlignment = Alignment.Top,
            ) { index ->
                Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    page(index, false)
                }
            }
        }.map { it.measure(Constraints.fixed(width, height)) }
        layout(width, height) { pager.forEach { it.place(0, 0) } }
    }
}

@Composable
private fun AwardDetailPage(
    award: UserAward,
    copyCount: Int,
    audience: AwardsAudience,
    pinLimit: Int,
    canPin: Boolean,
    active: Boolean,
    measuring: Boolean,
    onSetPinned: (Boolean) -> Unit,
    onSetHidden: (Boolean) -> Unit,
    onEditCard: (() -> Unit)?,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth().height(HeaderHeight)) {
            if (!measuring) {
                AwardBackdrop(
                    tier = award.award.tier,
                    backdrop = award.backdrop,
                    placement = AwardBackdropPlacement.HEADER,
                    effectsActive = active,
                    modifier = Modifier.fillMaxSize(),
                )
                AwardMedal(
                    sticker = award.award.sticker,
                    playback = AwardMedalPlayback.LOOP,
                    active = active,
                    modifier = Modifier.align(Alignment.Center).offset(y = 10.dp).size(MedalSize),
                )
            }
        }

        Column(modifier = Modifier.padding(horizontal = 12.dp).padding(top = 20.dp, bottom = 16.dp)) {
            Text(
                text = award.award.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            )
            if (award.award.summary.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = award.award.summary,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                )
            }

            Spacer(Modifier.height(20.dp))
            BonchListSection(items = awardFacts(award, copyCount, audience)) { fact, shape ->
                FactRow(fact = fact, shape = shape)
            }

            val reasons = award.grants.mapNotNull { grant -> grant.reason?.let { it to grant.grantedAt } }
            if (reasons.isNotEmpty()) {
                BonchListSection(
                    items = reasons,
                    header = stringResource(R.string.awards_reasons_header),
                ) { (reason, at), shape ->
                    ReasonRow(reason = reason, at = at, shape = shape)
                }
            }

            if (audience == AwardsAudience.OWNER) {
                OwnerActions(
                    award = award,
                    pinLimit = pinLimit,
                    canPin = canPin,
                    onSetPinned = onSetPinned,
                    onSetHidden = onSetHidden,
                    onEditCard = onEditCard,
                )
            }
        }
    }
}

@Composable
private fun FactRow(fact: AwardFact, shape: Shape) {
    val (title, value, colour) = factText(fact)
    BonchListRow(shape = shape) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = colour ?: MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun factText(fact: AwardFact): Triple<String, String, Color?> = when (fact) {
    is AwardFact.Rarity -> Triple(
        stringResource(R.string.awards_fact_rarity),
        stringResource(
            when (fact.tier) {
                AwardTier.COMMON -> R.string.awards_tier_common
                AwardTier.SPECIAL -> R.string.awards_tier_special
                AwardTier.LEGENDARY -> R.string.awards_tier_legendary
            },
        ),
        fact.colour?.let { rarityColour(it) },
    )
    is AwardFact.Serial -> Triple(
        stringResource(R.string.awards_fact_serial),
        fact.editionSize?.let { stringResource(R.string.awards_fact_serial_of, fact.number, it) }
            ?: fact.number.toString(),
        null,
    )
    is AwardFact.Copies -> Triple(
        stringResource(R.string.awards_fact_copies),
        stringResource(
            if (fact.audience == AwardsAudience.OWNER) R.string.awards_fact_copies_owner else R.string.awards_fact_copies_visitor,
            fact.count,
        ),
        null,
    )
    is AwardFact.ReceivedOn -> Triple(stringResource(R.string.awards_fact_received), formatAwardDate(fact.at), null)
    is AwardFact.ReceivedTimes -> Triple(
        stringResource(R.string.awards_fact_received),
        pluralStringResource(R.plurals.awards_times, fact.count, fact.count),
        null,
    )
    is AwardFact.LastReceivedOn -> Triple(stringResource(R.string.awards_fact_last_received), formatAwardDate(fact.at), null)
    is AwardFact.Holders -> Triple(
        stringResource(R.string.awards_fact_holders),
        if (fact.count <= 1) {
            stringResource(
                if (fact.audience == AwardsAudience.OWNER) R.string.awards_holders_only_owner else R.string.awards_holders_only_visitor,
            )
        } else {
            pluralStringResource(R.plurals.awards_holders, fact.count, fact.count)
        },
        null,
    )
}

@Composable
private fun rarityColour(edge: Int): Color {
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh.toArgb() and 0xFFFFFF
    return Color(awardRarityColour(edge, surface) or (0xFF shl 24))
}

@Composable
private fun ReasonRow(reason: AwardReason, at: Instant, shape: Shape) {
    val style = reasonStyle(reason.kind)
    BonchListRow(shape = shape) {
        BonchRowIcon(icon = style.icon, container = style.colours.container, tint = style.colours.onContainer)
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = reason.title,
            subtitle = stringResource(R.string.awards_reason_caption, stringResource(style.caption), formatAwardDate(at)),
            titleMaxLines = 3,
        )
    }
}

private data class ReasonStyle(val icon: ImageVector, val colours: AccentColors, val caption: Int)

@Composable
private fun reasonStyle(kind: AwardReason.Kind): ReasonStyle {
    val palette = LocalAccentPalette.current
    return when (kind) {
        AwardReason.Kind.SUGGESTION -> ReasonStyle(BonchIcons.Lightbulb, palette.orange, R.string.awards_reason_suggestion)
        AwardReason.Kind.BUG_REPORT -> ReasonStyle(
            ImageVector.vectorResource(R.drawable.ic_bug_report),
            palette.green,
            R.string.awards_reason_bug_report,
        )
        AwardReason.Kind.SEASON -> ReasonStyle(BonchIcons.Trophy, palette.purple, R.string.awards_reason_season)
        AwardReason.Kind.EVENT -> ReasonStyle(BonchIcons.Grade, palette.blue, R.string.awards_reason_event)
    }
}

@Composable
private fun OwnerActions(
    award: UserAward,
    pinLimit: Int,
    canPin: Boolean,
    onSetPinned: (Boolean) -> Unit,
    onSetHidden: (Boolean) -> Unit,
    onEditCard: (() -> Unit)?,
) {
    val haptics = LocalHaptics.current
    Spacer(Modifier.height(24.dp))
    if (onEditCard != null) {
        FilledTonalButton(
            onClick = {
                haptics.tick()
                onEditCard()
            },
            enabled = !award.isHidden,
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Icon(imageVector = BonchIcons.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(if (award.cardSticker != null) R.string.awards_card_edit else R.string.awards_card_stick),
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(10.dp))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val pinLabel = stringResource(if (award.isPinned) R.string.awards_unpin else R.string.awards_pin)
        FilledTonalButton(
            onClick = {
                haptics.toggle(!award.isPinned)
                onSetPinned(!award.isPinned)
            },
            enabled = award.isPinned || canPin,
            modifier = Modifier.weight(1f).height(48.dp),
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(if (award.isPinned) R.drawable.ic_keep_off else R.drawable.ic_push_pin),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(pinLabel, maxLines = 1)
        }
        val hideLabel = stringResource(if (award.isHidden) R.string.awards_show else R.string.awards_hide)
        FilledTonalButton(
            onClick = {
                haptics.toggle(!award.isHidden)
                onSetHidden(!award.isHidden)
            },
            modifier = Modifier.weight(1f).height(48.dp),
        ) {
            Icon(
                imageVector = if (award.isHidden) BonchIcons.Visibility else BonchIcons.VisibilityOff,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(hideLabel, maxLines = 1)
        }
    }
    when {
        award.isHidden -> BonchSectionFooter(stringResource(R.string.awards_hidden_footer))
        !award.isPinned && !canPin -> BonchSectionFooter(stringResource(R.string.awards_pin_limit_footer, pinLimit))
    }
}

@Composable
private fun PageDots(pagerState: PagerState, pageCount: Int) {
    val scope = rememberCoroutineScope()
    val description = stringResource(R.string.awards_page_indicator, pagerState.currentPage + 1, pageCount)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(DotsAreaHeight)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (pageCount > MAX_DOTS) {
            Text(
                text = "${pagerState.currentPage + 1} / $pageCount",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Box
        }
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(pageCount) { index ->
                val selected = index == pagerState.currentPage
                Box(
                    modifier = Modifier
                        .size(width = 16.dp, height = 24.dp)
                        .clickable(indication = null, interactionSource = null) {
                            scope.launch { pagerState.animateScrollToPage(index) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                },
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun formatAwardDate(at: Instant): String =
    remember(at) { formatFullDate(at.atZone(UniversityZone).toLocalDate()) }

private val HeaderHeight = 250.dp
private val MedalSize = 164.dp
private val DotsAreaHeight = 44.dp
private const val MAX_DOTS = 12
