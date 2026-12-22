package org.bonchhub.community.feature.awards.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import org.bonchhub.community.feature.awards.data.AwardStickersEntryPoint
import org.bonchhub.community.feature.awards.data.CardStickerArtwork
import org.bonchhub.community.feature.awards.domain.AwardCardPlacement
import org.bonchhub.community.feature.awards.domain.AwardSticker
import org.bonchhub.community.feature.awards.domain.AwardTier
import org.bonchhub.community.feature.awards.domain.UserAward
import org.bonchhub.community.feature.awards.domain.cardStickers
import org.bonchhub.community.feature.cardmetal.ui.CardSticker
import org.bonchhub.community.feature.cardmetal.ui.CardStickerMaterial
import org.bonchhub.community.feature.cardmetal.ui.CardStickerPaper
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.launch

@Composable
fun rememberCardStickers(awards: List<UserAward>?): List<CardSticker> {
    val placed = remember(awards) { awards.orEmpty().cardStickers() }
    if (placed.isEmpty()) return emptyList()
    val papers = rememberStickerPapers(placed.map { it.award.sticker }, CardStickerArtwork.Size.CARD)
    return remember(placed, papers) {
        placed.mapNotNull { award ->
            val placement = award.cardSticker ?: return@mapNotNull null
            papers[award.award.sticker.id]?.let { award.toCardSticker(placement, it) }
        }
    }
}

fun UserAward.toCardSticker(placement: AwardCardPlacement, paper: CardStickerPaper, settling: Boolean = false) =
    CardSticker(
        id = id,
        x = placement.x.toFloat(),
        y = placement.y.toFloat(),
        size = placement.size.toFloat(),
        rotation = placement.rotation.toFloat(),
        paper = paper,
        material = award.tier.stickerMaterial,
        settling = settling,
    )

val AwardTier.stickerMaterial: CardStickerMaterial
    get() = when (this) {
        AwardTier.COMMON -> CardStickerMaterial.Paper
        AwardTier.SPECIAL -> CardStickerMaterial.Vinyl
        AwardTier.LEGENDARY -> CardStickerMaterial.Hologram
    }

@Composable
fun rememberStickerPapers(stickers: List<AwardSticker>, size: CardStickerArtwork.Size): Map<String, CardStickerPaper> {
    if (LocalInspectionMode.current) return emptyMap()
    val context = LocalContext.current.applicationContext
    val artwork = remember(context) {
        EntryPointAccessors.fromApplication(context, AwardStickersEntryPoint::class.java).cardStickerArtwork()
    }
    val wanted = remember(stickers) { stickers.distinctBy { it.id } }
    var papers by remember(size) { mutableStateOf(emptyMap<String, CardStickerPaper>()) }
    val ready = wanted.mapNotNull { sticker ->
        (papers[sticker.id] ?: artwork.cached(sticker, size))?.let { sticker.id to it }
    }.toMap()
    LaunchedEffect(wanted, size) {
        wanted.filter { it.id !in ready }.forEach { sticker ->
            launch { artwork.paper(sticker, size)?.let { papers = papers + (sticker.id to it) } }
        }
    }
    return remember(ready) { ready }
}
