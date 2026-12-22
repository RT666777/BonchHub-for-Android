package org.bonchhub.community.feature.awards.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class AwardsRulesTest {
    @Test
    fun `the order is total, so copies of one award granted together still stand the same way twice`() {
        val a = award(id = 2, awardId = "collector", grantedAt = 100)
        val b = award(id = 1, awardId = "collector", grantedAt = 100)
        assertEquals(listOf(1, 2), listOf(a, b).sortedForDisplay().map { it.id })
        assertEquals(listOf(1, 2), listOf(b, a).sortedForDisplay().map { it.id })
    }

    @Test
    fun `a pinned common award stands before an unpinned legendary one`() {
        val legendary = award(id = 1, tier = AwardTier.LEGENDARY, grantedAt = 500)
        val pinned = award(id = 2, tier = AwardTier.COMMON, grantedAt = 1, pinnedAt = 10)
        assertEquals(listOf(2, 1), listOf(legendary, pinned).sortedForDisplay().map { it.id })
    }

    @Test
    fun `the gallery groups from legendary down and leaves out empty tiers`() {
        val list = listOf(award(1, tier = AwardTier.COMMON), award(2, tier = AwardTier.LEGENDARY))
        assertEquals(listOf(AwardTier.LEGENDARY, AwardTier.COMMON), list.groupedByTier().map { it.first })
    }

    @Test
    fun `stickers stand bottom to top by their order, and a hidden copy is not on the card`() {
        fun at(z: Int) = AwardCardPlacement(x = 0.5, y = 0.5, size = 0.2, rotation = 0.0, z = z)
        val list = listOf(
            award(1, card = at(2)),
            award(2, card = at(0)),
            award(3),
            award(4, card = at(1), hidden = true),
            award(5, card = at(2)),
        )
        assertEquals(listOf(2, 1, 5), list.cardStickers().map { it.id })
    }

    @Test
    fun `a place is the same spot to the precision the server keeps`() {
        val place = AwardCardPlacement(x = 0.5, y = 0.4, size = 0.24, rotation = 0.1)
        assertEquals(true, place.isSameSpot(place.copy(x = 0.500004, z = 3)))
        assertEquals(false, place.isSameSpot(place.copy(rotation = 0.11)))
    }

    @Test
    fun `copies are counted by the award, not by the tile`() {
        val list = listOf(award(1, awardId = "collector"), award(2, awardId = "collector"), award(3, awardId = "legend"))
        assertEquals(2, list.copyCount("collector"))
    }

    @Test
    fun `a single grant says when, a repeat says how many times and when last`() {
        val once = awardFacts(award(1, grants = 1), copyCount = 1, audience = AwardsAudience.OWNER)
        assertEquals(listOf(AwardFact.ReceivedOn::class), once.filterReceived())

        val thrice = awardFacts(award(1, grants = 3), copyCount = 1, audience = AwardsAudience.OWNER)
        assertEquals(listOf(AwardFact.ReceivedTimes::class, AwardFact.LastReceivedOn::class), thrice.filterReceived())
        assertEquals(AwardFact.ReceivedTimes(3), thrice.first { it is AwardFact.ReceivedTimes })
    }

    @Test
    fun `serial and copies appear only where they mean something`() {
        val plain = awardFacts(award(1), copyCount = 1, audience = AwardsAudience.VISITOR)
        assertEquals(
            listOf(AwardFact.Rarity::class, AwardFact.ReceivedOn::class, AwardFact.Holders::class),
            plain.map { it::class },
        )

        val limited = awardFacts(award(1, serial = 41, edition = 100), copyCount = 2, audience = AwardsAudience.VISITOR)
        assertEquals(AwardFact.Serial(41, 100), limited[1])
        assertEquals(AwardFact.Copies(2, AwardsAudience.VISITOR), limited[2])
    }

    @Test
    fun `a common award's rarity is not coloured even if a backdrop leaked through`() {
        val facts = awardFacts(award(1, tier = AwardTier.COMMON, edge = 0x123456), 1, AwardsAudience.OWNER)
        assertEquals(AwardFact.Rarity(AwardTier.COMMON, null), facts.first())
        val special = awardFacts(award(1, tier = AwardTier.SPECIAL, edge = 0x123456), 1, AwardsAudience.OWNER)
        assertEquals(AwardFact.Rarity(AwardTier.SPECIAL, 0x123456), special.first())
    }

    private fun List<AwardFact>.filterReceived() =
        map { it::class }.filter { it in setOf(AwardFact.ReceivedOn::class, AwardFact.ReceivedTimes::class, AwardFact.LastReceivedOn::class) }
}

internal fun award(
    id: Int,
    awardId: String = "award$id",
    tier: AwardTier = AwardTier.SPECIAL,
    grantedAt: Long = 1_000,
    grants: Int = 1,
    pinnedAt: Long? = null,
    serial: Int? = null,
    edition: Int? = null,
    edge: Int? = null,
    hidden: Boolean = false,
    card: AwardCardPlacement? = null,
) = UserAward(
    id = id,
    award = Award(
        id = awardId,
        title = awardId,
        summary = "",
        tier = tier,
        sticker = AwardSticker("0".repeat(64), "/awards/stickers/x.tgs", 0, 60, 180),
        backdropStyle = AwardBackdropStyle.Neutral,
        editionSize = edition,
        holdersCount = 3,
    ),
    backdrop = edge?.let { AwardBackdrop(it, it, it, "star.fill") },
    grants = (0 until grants).map { AwardGrant(it, Instant.ofEpochSecond(grantedAt - it), null) },
    serialNumber = serial,
    pinnedAt = pinnedAt?.let(Instant::ofEpochSecond),
    isHidden = hidden,
    cardSticker = card,
)
