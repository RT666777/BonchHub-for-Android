package org.bonchhub.community.feature.awards.data

import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.awards.domain.AwardCardPlacement
import org.bonchhub.community.feature.awards.domain.AwardsError
import org.bonchhub.community.feature.awards.domain.AwardsProfile
import org.bonchhub.community.feature.awards.domain.DEFAULT_AWARD_PIN_LIMIT
import org.bonchhub.community.feature.awards.domain.DEFAULT_CARD_STICKER_LIMIT
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

@Singleton
class AwardsRepository @Inject constructor(
    private val remote: AwardsRemoteDataSource,
    cache: DocumentCache,
    private val stickers: AwardStickerPrefetcher,
    private val clock: AppClock,
) {
    private val own = DocumentSection(
        cache = cache,
        serializer = AwardsProfileDto.serializer(),
        keyPrefix = OWN_KEY_PREFIX,
        freshness = OWN_FRESHNESS,
        fetch = { remote.fetchOwn().also { prefetchStickers(it) } },
        toDomain = { it.toDomain() },
    )

    private val visitors = MutableStateFlow<Map<String, AwardsProfile>>(emptyMap())

    fun observeOwn(userId: String): Flow<AwardsProfile?> = own.observe(userId)

    suspend fun refreshOwn(userId: String, force: Boolean = false) {
        if (!force && own.isFresh(userId)) return
        own.refresh(userId)
    }

    fun observeVisitor(userId: String): Flow<AwardsProfile?> =
        visitors.map { it[userId] }.distinctUntilChanged()

    suspend fun refreshVisitor(userId: String) {
        val answer = remote.fetchUser(userId)
        answer?.let(::prefetchStickers)
        val profile = answer?.toDomain() ?: AwardsProfile(awards = emptyList(), pinLimit = 0)
        visitors.update { current ->
            LinkedHashMap(current).apply {
                remove(userId)
                put(userId, profile)
                while (size > MAX_VISITORS) remove(keys.first())
            }
        }
    }

    suspend fun setPinned(ownerId: String, userAwardId: Int, pinned: Boolean) {
        val current = own.peek(ownerId) ?: throw AwardsError.NotFound
        val copy = current.awards.firstOrNull { it.id == userAwardId } ?: throw AwardsError.NotFound
        if (copy.isPinned == pinned) return
        if (pinned && current.awards.count { it.isPinned } >= current.pinLimit) {
            throw AwardsError.PinLimitReached(current.pinLimit)
        }
        val now = clock.instant().toWireSeconds()
        write(ownerId, userAwardId, change = { dto ->
            dto.copy(
                pinnedAt = if (pinned) now else null,
                isHidden = if (pinned) false else dto.isHidden,
            )
        }) { remote.setPinned(userAwardId, pinned) }
    }

    suspend fun setHidden(ownerId: String, userAwardId: Int, hidden: Boolean) {
        val current = own.peek(ownerId) ?: throw AwardsError.NotFound
        val copy = current.awards.firstOrNull { it.id == userAwardId } ?: throw AwardsError.NotFound
        if (copy.isHidden == hidden) return
        write(ownerId, userAwardId, change = { dto ->
            dto.copy(
                isHidden = hidden,
                pinnedAt = if (hidden) null else dto.pinnedAt,
                cardSticker = if (hidden) null else dto.cardSticker,
            )
        }) { remote.setHidden(userAwardId, hidden) }
    }

    suspend fun setCardStickers(ownerId: String, layout: List<Pair<Int, AwardCardPlacement>>) {
        val current = own.peek(ownerId) ?: throw AwardsError.NotFound
        if (layout.size > current.cardStickerLimit) {
            throw AwardsError.CardStickerLimitReached(current.cardStickerLimit)
        }
        val placements = layout.withIndex().associate { (z, item) -> item.first to item.second.copy(z = z) }
        val request = AwardCardStickersRequest(
            layout.map { (id, placement) ->
                AwardCardStickersRequest.Item(id, placement.x, placement.y, placement.size, placement.rotation)
            },
        )
        guarded(ownerId) {
            own.editConfirmed(
                userId = ownerId,
                empty = AwardsProfileDto(),
                change = { document ->
                    document.copy(awards = document.awards.map { it.copy(cardSticker = placements[it.id]?.toDto()) })
                },
                confirm = { remote.setCardStickers(request) },
            )
        }
    }

    private suspend fun write(
        ownerId: String,
        userAwardId: Int,
        change: (UserAwardDto) -> UserAwardDto,
        request: suspend () -> AwardOwnerChangeDto,
    ) = guarded(ownerId) {
        own.editConfirmed(
            userId = ownerId,
            empty = AwardsProfileDto(),
            change = { document -> document.replacing(userAwardId, change) },
            confirm = { document ->
                val answer = request()
                document.copy(pinLimit = answer.pinLimit).replacing(userAwardId) { answer.award }
            },
        )
    }

    private suspend fun guarded(ownerId: String, write: suspend () -> Unit) {
        try {
            write()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            if (error.isShownAsRateLimitAlert) throw error
            val translated = translate(error, ownerId)
            if (translated == AwardsError.NotFound) {
                try {
                    own.refresh(ownerId)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                }
            }
            throw translated
        }
    }

    private suspend fun translate(error: Exception, ownerId: String): AwardsError = when {
        error is AwardsError -> error
        error !is ApiException -> AwardsError.Unavailable
        error.code == "pin_limit" ->
            AwardsError.PinLimitReached(own.peek(ownerId)?.pinLimit ?: DEFAULT_AWARD_PIN_LIMIT)
        error.code == "card_sticker_limit" ->
            AwardsError.CardStickerLimitReached(own.peek(ownerId)?.cardStickerLimit ?: DEFAULT_CARD_STICKER_LIMIT)
        error.code in NOT_FOUND_CODES -> AwardsError.NotFound
        !error.isUnauthorized && error.statusCode < 500 && error.serverMessage != null ->
            AwardsError.Refused(error.serverMessage)
        else -> AwardsError.Unavailable
    }

    private fun prefetchStickers(document: AwardsProfileDto) {
        stickers.prefetch(document.awards.map { it.award.sticker.toDomain() })
    }

    private companion object {
        const val OWN_KEY_PREFIX = "awards"
        val OWN_FRESHNESS = 5.minutes

        const val MAX_VISITORS = 50

        val NOT_FOUND_CODES = setOf("award_not_owned", "award_not_found")
    }
}

private fun AwardsProfileDto.replacing(userAwardId: Int, change: (UserAwardDto) -> UserAwardDto) =
    copy(awards = awards.map { if (it.id == userAwardId) change(it) else it })
