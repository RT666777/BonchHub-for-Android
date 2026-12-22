package org.bonchhub.community.feature.awards.domain

import java.time.Instant

sealed interface AwardFact {
    data class Rarity(val tier: AwardTier, val colour: Int?) : AwardFact

    data class Serial(val number: Int, val editionSize: Int?) : AwardFact

    data class Copies(val count: Int, val audience: AwardsAudience) : AwardFact

    data class ReceivedOn(val at: Instant) : AwardFact

    data class ReceivedTimes(val count: Int) : AwardFact

    data class LastReceivedOn(val at: Instant) : AwardFact

    data class Holders(val count: Int, val audience: AwardsAudience) : AwardFact
}

fun awardFacts(award: UserAward, copyCount: Int, audience: AwardsAudience): List<AwardFact> = buildList {
    add(
        AwardFact.Rarity(
            tier = award.award.tier,
            colour = award.backdrop?.edgeColor?.takeIf { award.award.tier != AwardTier.COMMON },
        ),
    )
    award.serialNumber?.let { add(AwardFact.Serial(it, award.award.editionSize)) }
    if (copyCount > 1) add(AwardFact.Copies(copyCount, audience))
    if (award.grantCount > 1) {
        add(AwardFact.ReceivedTimes(award.grantCount))
        add(AwardFact.LastReceivedOn(award.lastGrantedAt))
    } else {
        add(AwardFact.ReceivedOn(award.lastGrantedAt))
    }
    add(AwardFact.Holders(award.award.holdersCount, audience))
}
