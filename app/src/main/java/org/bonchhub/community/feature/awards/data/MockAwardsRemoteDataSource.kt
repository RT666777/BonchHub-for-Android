package org.bonchhub.community.feature.awards.data

import android.content.Context
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.mock.seededRandom
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.awards.domain.DEFAULT_AWARD_PIN_LIMIT
import org.bonchhub.community.feature.awards.domain.DEFAULT_CARD_STICKER_LIMIT
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MockAwardsRemoteDataSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val university: MockUniversitySource,
    private val accounts: AccountRepository,
    private val clock: AppClock,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : AwardsRemoteDataSource {
    private val lock = Mutex()
    private var stickers: Map<String, AwardStickerDto>? = null

    private val pinned = HashMap<Int, Double?>()
    private val hidden = HashMap<Int, Boolean>()

    private var card: Map<Int, AwardCardPlacementDto>? = null

    override suspend fun fetchOwn(): AwardsProfileDto {
        university.simulateNetworkLatency()
        val userId = accounts.account.first()?.userId
            ?: throw ApiException(statusCode = 401, code = "not_authenticated")
        return AwardsProfileDto(pinLimit = DEFAULT_AWARD_PIN_LIMIT, awards = holdings(userId))
    }

    override suspend fun fetchUser(userId: String): AwardsProfileDto {
        university.simulateNetworkLatency()
        return AwardsProfileDto(
            pinLimit = DEFAULT_AWARD_PIN_LIMIT,
            awards = holdings(userId).filterNot { it.isHidden == true }
                .map { it.copy(isHidden = null) },
        )
    }

    override suspend fun setPinned(userAwardId: Int, pinned: Boolean): AwardOwnerChangeDto {
        university.simulateNetworkLatency()
        val own = fetchOwnUnthrottled()
        val copy = own.firstOrNull { it.id == userAwardId }
            ?: throw ApiException(statusCode = 404, code = "award_not_owned")
        lock.withLock {
            if (pinned && copy.pinnedAt == null) {
                if (own.count { it.pinnedAt != null } >= DEFAULT_AWARD_PIN_LIMIT) {
                    throw ApiException(statusCode = 409, code = "pin_limit")
                }
                this.pinned[userAwardId] = clock.instant().toWireSeconds()
                hidden[userAwardId] = false
            } else if (!pinned) {
                this.pinned[userAwardId] = null
            }
        }
        return change(userAwardId)
    }

    override suspend fun setHidden(userAwardId: Int, hidden: Boolean): AwardOwnerChangeDto {
        university.simulateNetworkLatency()
        lock.withLock {
            this.hidden[userAwardId] = hidden
            if (hidden) {
                pinned[userAwardId] = null
                card = (card ?: DEMO_CARD) - userAwardId
            }
        }
        return change(userAwardId)
    }

    override suspend fun setCardStickers(request: AwardCardStickersRequest): AwardsProfileDto {
        university.simulateNetworkLatency()
        if (request.stickers.size > DEFAULT_CARD_STICKER_LIMIT) {
            throw ApiException(statusCode = 409, code = "card_sticker_limit")
        }
        val own = fetchOwnUnthrottled().associateBy { it.id }
        request.stickers.forEach { item ->
            val copy = own[item.userAwardId] ?: throw ApiException(statusCode = 404, code = "award_not_owned")
            if (copy.isHidden == true) throw ApiException(statusCode = 409, code = "card_sticker_hidden")
        }
        lock.withLock {
            card = request.stickers.withIndex().associate { (z, item) ->
                item.userAwardId to AwardCardPlacementDto(item.x, item.y, item.size, item.rotation, z)
            }
        }
        return fetchOwn()
    }

    private suspend fun change(userAwardId: Int) = AwardOwnerChangeDto(
        pinLimit = DEFAULT_AWARD_PIN_LIMIT,
        award = fetchOwnUnthrottled().first { it.id == userAwardId },
    )

    private suspend fun fetchOwnUnthrottled(): List<UserAwardDto> {
        val userId = accounts.account.first()?.userId
            ?: throw ApiException(statusCode = 401, code = "not_authenticated")
        return holdings(userId)
    }

    private suspend fun holdings(userId: String): List<UserAwardDto> {
        val catalog = university.catalog()
        val demoId = catalog.studentIdOf(catalog.demoStudent)
        val base = if (userId == demoId) demoCollection() else randomCollection(userId)
        return lock.withLock {
            base.map { copy ->
                copy.copy(
                    pinnedAt = if (copy.id in pinned) pinned[copy.id] else copy.pinnedAt,
                    isHidden = hidden[copy.id] ?: copy.isHidden ?: false,
                    cardSticker = if (userId == demoId) (card ?: DEMO_CARD)[copy.id] else copy.cardSticker,
                )
            }
        }
    }

    private suspend fun demoCollection(): List<UserAwardDto> {
        val catalog = catalog()
        return listOf(
            copy(1001, catalog.getValue("legend"), serial = 3, pinnedDaysAgo = 20, grants = listOf(
                grant(1, 34, "suggestion", "Статус «в сети» у собеседника"),
            )),
            copy(1002, catalog.getValue("season_champion"), grants = listOf(
                grant(2, 12, "season", "Сезон 2025/26 — первое место"),
                grant(3, 380, "season", "Сезон 2024/25 — первое место"),
            )),
            copy(1003, catalog.getValue("collector"), serial = 12, backdrop = POOL[7], grants = listOf(
                grant(4, 9, "event", "Неделя открытых дверей"),
            )),
            copy(1004, catalog.getValue("collector"), serial = 40, backdrop = POOL[2], grants = listOf(
                grant(5, 3, "event", "День первокурсника"),
            )),
            copy(1005, catalog.getValue("pioneer"), serial = 41, grants = listOf(
                grant(6, 290, "event", "Один из первых ста пользователей"),
            )),
            copy(1006, catalog.getValue("idea_author"), grants = listOf(
                grant(7, 5, "suggestion", "Шкала до конца пары"),
                grant(8, 61, "suggestion", "Избранные группы"),
                grant(9, 140, "suggestion", "Виджет с расписанием"),
            )),
            copy(1007, catalog.getValue("sharp_eye"), grants = listOf(
                grant(10, 26, "bugReport", "Пары до десяти утра без отметок"),
            )),
            copy(1008, catalog.getValue("beta_tester"), serial = 7, hidden = true, grants = listOf(
                grant(11, 200, "event", "Бета-тест 1.0"),
            )),
        )
    }

    private suspend fun randomCollection(userId: String): List<UserAwardDto> {
        val random = seededRandom("awards", userId)
        if (random.nextInt(100) >= 45) return emptyList()
        val catalog = catalog().values.toList()
        val base = (userId.hashCode().toLong() and 0xFFFF) * 100
        return catalog.shuffled(random).take(1 + random.nextInt(4)).mapIndexed { index, award ->
            val id = (base + index).toInt()
            val (kind, title) = REASONS.random(random)
            val onCard = index < 2 && random.nextInt(100) < 55
            copy(
                id = id,
                award = award,
                serial = award.editionSize?.let { 1 + random.nextInt(it) },
                backdrop = if (award.randomBackdrop == true) POOL.random(random) else null,
                grants = listOf(grant(id, 1 + random.nextInt(300), kind, title)),
            ).copy(
                cardSticker = if (onCard) {
                    AwardCardPlacementDto(
                        x = 0.62 + 0.22 * index + random.nextDouble(-0.04, 0.04),
                        y = 0.36 + 0.3 * index + random.nextDouble(-0.05, 0.05),
                        size = 0.2 + random.nextDouble(0.0, 0.08),
                        rotation = random.nextDouble(-0.35, 0.35),
                        z = index,
                    )
                } else {
                    null
                },
            )
        }
    }

    private fun copy(
        id: Int,
        award: AwardDto,
        grants: List<AwardGrantDto>,
        serial: Int? = null,
        backdrop: AwardBackdropDto? = null,
        pinnedDaysAgo: Long? = null,
        hidden: Boolean = false,
    ) = UserAwardDto(
        id = id,
        award = award,
        backdrop = backdrop ?: award.backdrop,
        serialNumber = serial,
        pinnedAt = pinnedDaysAgo?.let { clock.instant().minus(Duration.ofDays(it)).toWireSeconds() },
        isHidden = hidden,
        grants = grants,
    )

    private fun grant(id: Int, daysAgo: Int, kind: String, title: String) = AwardGrantDto(
        id = id,
        grantedAt = clock.instant().minus(Duration.ofDays(daysAgo.toLong())).toWireSeconds(),
        reason = AwardReasonDto(kind, title),
    )

    private suspend fun catalog(): Map<String, AwardDto> {
        val stickers = stickers()
        fun sticker(file: String) = stickers.getValue(file)
        return listOf(
            AwardDto("legend", "Легенда Бонча", "Идея, которая стала одной из главных функций приложения",
                "legendary", sticker("medal-wings.tgs"), backdrop("#F7C85C", "#D9822B", "#A3531A", "star.fill"),
                editionSize = 10, holdersCount = 4),
            AwardDto("season_champion", "Чемпион сезона", "Первое место в лидерборде по итогам учебного года",
                "legendary", sticker("medal-champion.tgs"), backdrop("#B197F7", "#6D48D8", "#46289E", "trophy.fill"),
                holdersCount = 2),
            AwardDto("collector", "Коллекционер", "Ограниченная — её можно собрать несколько",
                "special", sticker("medal-bronze.tgs"), randomBackdrop = true, editionSize = 100, holdersCount = 23),
            AwardDto("pioneer", "Первопроходец", "Один из первых ста пользователей приложения",
                "special", sticker("medal-pioneer.tgs"), backdrop("#7FC3F7", "#3B7DDB", "#2558AE", "paperplane.fill"),
                editionSize = 100, holdersCount = 100),
            AwardDto("beta_tester", "Бета-тестер", "Проверял новые версии до выхода",
                "special", sticker("medal-bronze.tgs"), backdrop("#EDB085", "#B5603A", "#80401F", "hammer.fill"),
                editionSize = 50, holdersCount = 31),
            AwardDto("idea_author", "Автор идеи", "Предложение реализовано в приложении",
                "common", sticker("medal-deal.tgs"), holdersCount = 57),
            AwardDto("sharp_eye", "Зоркий глаз", "Нашёл баг, который исправили",
                "common", sticker("medal-sharp-eye.tgs"), holdersCount = 18),
        ).associateBy { it.id }
    }

    private suspend fun stickers(): Map<String, AwardStickerDto> = lock.withLock {
        stickers ?: withContext(ioDispatcher) {
            context.assets.list(MOCK_STICKER_ASSETS).orEmpty().associateWith { name ->
                val bytes = context.assets.open("$MOCK_STICKER_ASSETS/$name").use { it.readBytes() }
                val id = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                AwardStickerDto(id = id, url = "/awards/stickers/$name", byteSize = bytes.size, frameRate = 60, frameCount = 180)
            }
        }.also { stickers = it }
    }

    private fun backdrop(center: String, edge: String, pattern: String, symbol: String) =
        AwardBackdropDto(center, edge, pattern, symbol)
}

private val DEMO_CARD = mapOf(
    1007 to AwardCardPlacementDto(x = 0.83, y = 0.33, size = 0.2, rotation = 0.21, z = 0),
    1005 to AwardCardPlacementDto(x = 0.58, y = 0.6, size = 0.24, rotation = -0.17, z = 1),
    1001 to AwardCardPlacementDto(x = 0.84, y = 0.68, size = 0.26, rotation = 0.12, z = 2),
)

private val POOL = listOf(
    AwardBackdropDto("#F7D774", "#D99A2B", "#A4661A", "crown.fill"),
    AwardBackdropDto("#FF9F85", "#E0574A", "#AE3530", "heart.fill"),
    AwardBackdropDto("#D7A6F5", "#9A5BD9", "#6E37AD", "sparkles"),
    AwardBackdropDto("#6FB6F5", "#2F6FD6", "#1F4FA8", "moon.fill"),
    AwardBackdropDto("#6FE0C8", "#22A89A", "#14776F", "leaf.fill"),
    AwardBackdropDto("#7EDC8C", "#2E9E5B", "#1D7040", "pawprint.fill"),
    AwardBackdropDto("#5C7AB8", "#223A73", "#14254F", "snowflake"),
    AwardBackdropDto("#FF8AB0", "#D63F79", "#A22657", "music.note"),
)

private val REASONS = listOf(
    "suggestion" to "Тёмная тема для виджетов",
    "bugReport" to "Отметка пропадала после обновления",
    "event" to "Бета-тест",
    "suggestion" to "Поиск по преподавателям",
)
