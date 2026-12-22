package org.bonchhub.community.feature.awards.domain

import androidx.compose.runtime.Immutable
import java.time.Instant
import kotlin.math.abs

enum class AwardTier(val wireValue: String) {
    COMMON("common"),
    SPECIAL("special"),
    LEGENDARY("legendary"),
    ;

    companion object {
        fun fromWire(value: String): AwardTier? = entries.firstOrNull { it.wireValue == value }
    }
}

@Immutable
data class AwardBackdrop(
    val centerColor: Int,
    val edgeColor: Int,
    val patternColor: Int,
    val patternSymbol: String,
)

sealed interface AwardBackdropStyle {
    data object Neutral : AwardBackdropStyle

    data class Shared(val backdrop: AwardBackdrop) : AwardBackdropStyle

    data object Random : AwardBackdropStyle
}

@Immutable
data class AwardSticker(
    val id: String,
    val path: String,
    val byteSize: Int,
    val frameRate: Int,
    val frameCount: Int,
)

@Immutable
data class Award(
    val id: String,
    val title: String,
    val summary: String,
    val tier: AwardTier,
    val sticker: AwardSticker,
    val backdropStyle: AwardBackdropStyle,
    val editionSize: Int?,
    val holdersCount: Int,
)

@Immutable
data class AwardReason(val kind: Kind, val title: String) {
    enum class Kind(val wireValue: String) {
        SUGGESTION("suggestion"),

        BUG_REPORT("bugReport"),

        SEASON("season"),

        EVENT("event"),
        ;

        companion object {
            fun fromWire(value: String): Kind = entries.firstOrNull { it.wireValue == value } ?: EVENT
        }
    }
}

@Immutable
data class AwardGrant(
    val id: Int,
    val grantedAt: Instant,
    val reason: AwardReason?,
)

@Immutable
data class UserAward(
    val id: Int,
    val award: Award,
    val backdrop: AwardBackdrop?,
    val grants: List<AwardGrant>,
    val serialNumber: Int?,
    val pinnedAt: Instant?,
    val isHidden: Boolean,
    val cardSticker: AwardCardPlacement? = null,
) {
    val isPinned: Boolean get() = pinnedAt != null
    val grantCount: Int get() = grants.size
    val lastGrantedAt: Instant get() = grants.first().grantedAt
}

@Immutable
data class AwardCardPlacement(
    val x: Double,
    val y: Double,
    val size: Double,
    val rotation: Double,
    val z: Int = 0,
) {
    fun isSameSpot(other: AwardCardPlacement): Boolean =
        abs(x - other.x) < SPOT_TOLERANCE && abs(y - other.y) < SPOT_TOLERANCE &&
            abs(size - other.size) < SPOT_TOLERANCE && abs(rotation - other.rotation) < SPOT_TOLERANCE

    companion object {
        const val MIN_SIZE = 0.08
        const val MAX_SIZE = 0.5
        private const val SPOT_TOLERANCE = 1e-4
    }
}

const val DEFAULT_CARD_STICKER_LIMIT = 6

@Immutable
data class AwardsProfile(
    val awards: List<UserAward>,
    val pinLimit: Int,
    val cardStickerLimit: Int = DEFAULT_CARD_STICKER_LIMIT,
)

enum class AwardsAudience { OWNER, VISITOR }

const val DEFAULT_AWARD_PIN_LIMIT = 6

fun List<UserAward>.sortedForDisplay(): List<UserAward> = sortedWith(
    compareBy<UserAward> { it.pinnedAt == null }
        .thenBy { it.pinnedAt }
        .thenByDescending { it.award.tier }
        .thenByDescending { it.lastGrantedAt }
        .thenBy { it.award.id }
        .thenBy { it.id },
)

fun List<UserAward>.cardStickers(): List<UserAward> =
    filter { it.cardSticker != null && !it.isHidden }
        .sortedWith(compareBy<UserAward> { it.cardSticker?.z ?: 0 }.thenBy { it.id })

fun List<UserAward>.copyCount(awardId: String): Int = count { it.award.id == awardId }

fun List<UserAward>.visibleTo(audience: AwardsAudience): List<UserAward> = when (audience) {
    AwardsAudience.OWNER -> this
    AwardsAudience.VISITOR -> filterNot { it.isHidden }
}

fun List<UserAward>.groupedByTier(): List<Pair<AwardTier, List<UserAward>>> =
    AwardTier.entries.reversed().mapNotNull { tier ->
        filter { it.award.tier == tier }.takeIf { it.isNotEmpty() }?.let { tier to it }
    }
