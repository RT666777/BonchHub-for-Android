package org.bonchhub.community.feature.awards.data

import org.bonchhub.community.feature.awards.domain.Award
import org.bonchhub.community.feature.awards.domain.AwardBackdrop
import org.bonchhub.community.feature.awards.domain.AwardBackdropStyle
import org.bonchhub.community.feature.awards.domain.AwardCardPlacement
import org.bonchhub.community.feature.awards.domain.AwardGrant
import org.bonchhub.community.feature.awards.domain.AwardReason
import org.bonchhub.community.feature.awards.domain.AwardSticker
import org.bonchhub.community.feature.awards.domain.AwardTier
import org.bonchhub.community.feature.awards.domain.AwardsProfile
import org.bonchhub.community.feature.awards.domain.DEFAULT_AWARD_PIN_LIMIT
import org.bonchhub.community.feature.awards.domain.DEFAULT_CARD_STICKER_LIMIT
import org.bonchhub.community.feature.awards.domain.UserAward
import org.bonchhub.community.feature.awards.domain.sortedForDisplay
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
data class AwardsProfileDto(
    val pinLimit: Int = DEFAULT_AWARD_PIN_LIMIT,
    val cardStickerLimit: Int = DEFAULT_CARD_STICKER_LIMIT,
    val awards: List<UserAwardDto> = emptyList(),
)

@Serializable
data class AwardOwnerChangeDto(
    val pinLimit: Int = DEFAULT_AWARD_PIN_LIMIT,
    val award: UserAwardDto,
)

@Serializable
data class UserAwardDto(
    val id: Int,
    val award: AwardDto,
    val backdrop: AwardBackdropDto? = null,
    val serialNumber: Int? = null,
    val pinnedAt: Double? = null,
    val isHidden: Boolean? = null,
    val grants: List<AwardGrantDto> = emptyList(),
    val cardSticker: AwardCardPlacementDto? = null,
)

@Serializable
data class AwardCardPlacementDto(
    val x: Double,
    val y: Double,
    val size: Double,
    val rotation: Double = 0.0,
    val z: Int = 0,
)

@Serializable
data class AwardCardStickersRequest(val stickers: List<Item>) {
    @Serializable
    data class Item(
        val userAwardId: Int,
        val x: Double,
        val y: Double,
        val size: Double,
        val rotation: Double,
    )
}

@Serializable
data class AwardDto(
    val id: String,
    val title: String,
    val summary: String = "",
    val tier: String,
    val sticker: AwardStickerDto,
    val backdrop: AwardBackdropDto? = null,
    val randomBackdrop: Boolean? = null,
    val editionSize: Int? = null,
    val holdersCount: Int = 0,
)

@Serializable
data class AwardStickerDto(
    val id: String,
    val url: String,
    val byteSize: Int = 0,
    val frameRate: Int = 0,
    val frameCount: Int = 0,
)

@Serializable
data class AwardBackdropDto(
    val centerColor: String,
    val edgeColor: String,
    val patternColor: String,
    val patternSymbol: String,
)

@Serializable
data class AwardGrantDto(
    val id: Int,
    val grantedAt: Double,
    val reason: AwardReasonDto? = null,
)

@Serializable
data class AwardReasonDto(
    val kind: String,
    val title: String,
)

@Serializable
data class AwardPinnedRequest(val pinned: Boolean)

@Serializable
data class AwardHiddenRequest(val hidden: Boolean)

fun AwardsProfileDto.toDomain() = AwardsProfile(
    awards = awards.mapNotNull { it.toDomain() }.sortedForDisplay(),
    pinLimit = pinLimit,
    cardStickerLimit = cardStickerLimit,
)

fun AwardCardPlacementDto.toDomain(): AwardCardPlacement? {
    if (!x.isFinite() || !y.isFinite() || !size.isFinite() || !rotation.isFinite()) return null
    return AwardCardPlacement(
        x = x.coerceIn(0.0, 1.0),
        y = y.coerceIn(0.0, 1.0),
        size = size.coerceIn(AwardCardPlacement.MIN_SIZE, AwardCardPlacement.MAX_SIZE),
        rotation = rotation,
        z = z,
    )
}

internal fun AwardCardPlacement.toDto() = AwardCardPlacementDto(x = x, y = y, size = size, rotation = rotation, z = z)

fun UserAwardDto.toDomain(): UserAward? {
    val award = award.toDomain() ?: return null
    val grants = grants.map { it.toDomain() }.sortedByDescending { it.grantedAt }
    if (grants.isEmpty()) return null
    return UserAward(
        id = id,
        award = award,
        backdrop = if (award.tier == AwardTier.COMMON) {
            null
        } else {
            backdrop?.toDomain() ?: (award.backdropStyle as? AwardBackdropStyle.Shared)?.backdrop
        },
        grants = grants,
        serialNumber = serialNumber,
        pinnedAt = pinnedAt?.let(::instantOfSeconds),
        isHidden = isHidden ?: false,
        cardSticker = cardSticker?.toDomain(),
    )
}

fun AwardDto.toDomain(): Award? {
    val tier = AwardTier.fromWire(tier) ?: return null
    return Award(
        id = id,
        title = title,
        summary = summary,
        tier = tier,
        sticker = sticker.toDomain(),
        backdropStyle = backdropStyleOf(tier, backdrop?.toDomain(), randomBackdrop ?: false),
        editionSize = editionSize,
        holdersCount = holdersCount,
    )
}

fun AwardStickerDto.toDomain() = AwardSticker(
    id = id,
    path = url,
    byteSize = byteSize,
    frameRate = frameRate,
    frameCount = frameCount,
)

internal fun backdropStyleOf(tier: AwardTier, backdrop: AwardBackdrop?, isRandom: Boolean) = when {
    tier == AwardTier.COMMON -> AwardBackdropStyle.Neutral
    isRandom -> AwardBackdropStyle.Random
    backdrop != null -> AwardBackdropStyle.Shared(backdrop)
    else -> AwardBackdropStyle.Neutral
}

fun AwardBackdropDto.toDomain(): AwardBackdrop? {
    val center = parseAwardColor(centerColor) ?: return null
    val edge = parseAwardColor(edgeColor) ?: return null
    val pattern = parseAwardColor(patternColor) ?: return null
    return AwardBackdrop(center, edge, pattern, patternSymbol)
}

fun AwardGrantDto.toDomain() = AwardGrant(
    id = id,
    grantedAt = instantOfSeconds(grantedAt),
    reason = reason?.let { AwardReason(AwardReason.Kind.fromWire(it.kind), it.title) },
)

fun parseAwardColor(text: String): Int? {
    val hex = text.trim().removePrefix("#")
    if (hex.length != 6 || !hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
    return hex.toInt(radix = 16)
}

private fun instantOfSeconds(seconds: Double): Instant {
    val micros = Math.round(seconds * 1_000_000)
    return Instant.ofEpochSecond(Math.floorDiv(micros, 1_000_000L), Math.floorMod(micros, 1_000_000L) * 1_000)
}

internal fun Instant.toWireSeconds(): Double = epochSecond + nano / 1_000_000_000.0
