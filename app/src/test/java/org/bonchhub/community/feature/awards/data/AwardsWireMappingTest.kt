package org.bonchhub.community.feature.awards.data

import org.bonchhub.community.feature.awards.domain.AwardBackdropStyle
import org.bonchhub.community.feature.awards.domain.AwardCardPlacement
import org.bonchhub.community.feature.awards.domain.AwardReason
import org.bonchhub.community.feature.awards.domain.AwardTier
import org.bonchhub.community.feature.awards.domain.AwardsAudience
import org.bonchhub.community.feature.awards.domain.visibleTo
import org.bonchhub.community.testing.wirePayload
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class AwardsWireMappingTest {
    private val profile = wirePayload(AwardsProfileDto.serializer(), "awards_owner_profile.json").toDomain()

    @Test
    fun `an award of a tier this build does not know is left out whole`() {
        assertEquals(listOf(101, 106, 105, 102, 103), profile.awards.map { it.id })
        assertTrue(profile.awards.none { it.award.id == "future_tier" })
    }

    @Test
    fun `pinned copies come first in the order they were pinned, then tier, then the newest grant`() {
        val (first, second) = profile.awards
        assertEquals(101, first.id)
        assertEquals(106, second.id)
        assertEquals(listOf(105, 102), profile.awards.drop(2).take(2).map { it.id })
        assertEquals(AwardTier.COMMON, profile.awards.last().award.tier)
    }

    @Test
    fun `two copies of one limited award are two tiles with their own serials and backdrops`() {
        val copies = profile.awards.filter { it.award.id == "collector" }
        assertEquals(setOf(12, 40), copies.map { it.serialNumber }.toSet())
        assertEquals(setOf("leaf.fill", "sparkles"), copies.map { it.backdrop?.patternSymbol }.toSet())
        assertEquals(listOf(106), copies.filter { it.isPinned }.map { it.id })
    }

    @Test
    fun `a random backdrop is the holder's own, a common award has none`() {
        val lucky = profile.awards.first { it.id == 102 }
        assertEquals(AwardBackdropStyle.Random, lucky.award.backdropStyle)
        assertEquals(0x6FB6F5, lucky.backdrop?.centerColor)
        assertNull(profile.awards.first { it.id == 103 }.backdrop)
    }

    @Test
    fun `a shared backdrop is the catalogue's`() {
        val legend = profile.awards.first { it.id == 101 }
        assertEquals(AwardBackdropStyle.Shared(legend.backdrop!!), legend.award.backdropStyle)
        assertEquals(10, legend.award.editionSize)
        assertEquals(3, legend.serialNumber)
    }

    @Test
    fun `grants are newest first and an unknown reason kind keeps its sentence`() {
        val idea = profile.awards.first { it.id == 103 }
        assertEquals(2, idea.grantCount)
        assertEquals(Instant.ofEpochSecond(1_757_000_000), idea.lastGrantedAt)
        assertEquals(AwardReason(AwardReason.Kind.EVENT, "Шкала до конца пары"), idea.grants.first().reason)
        assertEquals(AwardReason.Kind.SUGGESTION, idea.grants.last().reason?.kind)
    }

    @Test
    fun `fractional timestamps keep their milliseconds`() {
        val legend = profile.awards.first { it.id == 101 }
        assertEquals(Instant.ofEpochSecond(1_767_225_600, 123_000_000), legend.pinnedAt)
    }

    @Test
    fun `a visitor never sees a hidden copy, the owner does`() {
        assertTrue(profile.awards.first { it.id == 103 }.isHidden)
        assertEquals(5, profile.awards.visibleTo(AwardsAudience.OWNER).size)
        assertFalse(profile.awards.visibleTo(AwardsAudience.VISITOR).any { it.isHidden })
    }

    @Test
    fun `the cached document reads back as what the server sent`() {
        val dto = wirePayload(AwardsProfileDto.serializer(), "awards_owner_profile.json")
        val cacheJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val restored = cacheJson.decodeFromString(AwardsProfileDto.serializer(), cacheJson.encodeToString(AwardsProfileDto.serializer(), dto))
        assertEquals(dto, restored)
    }

    @Test
    fun `a server older than the stickers leaves the card bare and its limit at six`() {
        assertEquals(6, profile.cardStickerLimit)
        assertTrue(profile.awards.all { it.cardSticker == null })
    }

    @Test
    fun `a place on the card is read as sent, its order with it`() {
        val json = Json { ignoreUnknownKeys = true }
        val dto = json.decodeFromString(
            AwardCardPlacementDto.serializer(),
            """{"x": 0.12346, "y": 0.5, "size": 0.2, "rotation": -0.5, "z": 2}""",
        )
        assertEquals(AwardCardPlacement(0.12346, 0.5, 0.2, -0.5, 2), dto.toDomain())
    }

    @Test
    fun `a place out of bounds stands inside them rather than dropping the sticker`() {
        val place = AwardCardPlacementDto(x = 1.4, y = -0.2, size = 0.9, rotation = 7.0).toDomain()!!
        assertEquals(1.0, place.x, 0.0)
        assertEquals(0.0, place.y, 0.0)
        assertEquals(AwardCardPlacement.MAX_SIZE, place.size, 0.0)
        assertEquals(7.0, place.rotation, 0.0)
        assertNull(AwardCardPlacementDto(x = Double.NaN, y = 0.5, size = 0.2).toDomain())
    }

    @Test
    fun `colours parse with or without a hash and nothing else does`() {
        assertEquals(0xF7C85C, parseAwardColor("#F7C85C"))
        assertEquals(0xF7C85C, parseAwardColor(" f7c85c "))
        assertNull(parseAwardColor("#F7C85"))
        assertNull(parseAwardColor("#GGGGGG"))
        assertNull(parseAwardColor("0xF7C85C"))
    }

    @Test
    fun `a backdrop whose colour does not parse makes a neutral tile rather than dropping the award`() {
        val broken = AwardBackdropDto("#nope", "#D9822B", "#A3531A", "star.fill")
        assertNull(broken.toDomain())
        assertEquals(AwardBackdropStyle.Neutral, backdropStyleOf(AwardTier.SPECIAL, broken.toDomain(), isRandom = false))
    }
}
